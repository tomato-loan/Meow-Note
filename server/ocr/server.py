"""喵记拍照识字服务（经网站 nginx 的 /api/ocr 转发过来）。

- 只在内存里处理照片，识别完即丢弃，不落盘。
- 引擎：RapidOCR（PP-OCRv4 中文模型，英文为主的行再用 PP-OCRv5 补空格；ONNX Runtime CPU）。
- 版面：按文字框的几何位置重排成行、段落、列表和标题，输出 Markdown 友好的纯文本。
- 性能：WORKERS 个引擎实例并行，每个实例 THREADS 个计算线程；排队超过 QUEUE_WAIT 秒直接回 503，
  客户端收到后改用手机本地识别，不让用户干等。
"""

import hmac
import io
import json
import os
import queue
import re
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

import numpy as np
from PIL import Image, ImageOps
import cv2
from rapidocr import ModelType, OCRVersion, RapidOCR as RapidOCRv5
from rapidocr_onnxruntime import RapidOCR

HOST = os.environ.get("OCR_HOST", "127.0.0.1")
PORT = int(os.environ.get("OCR_PORT", "30011"))
KEY = os.environ.get("OCR_KEY", "")
WORKERS = int(os.environ.get("OCR_WORKERS", "3"))
THREADS = int(os.environ.get("OCR_THREADS", "4"))
QUEUE_WAIT = float(os.environ.get("OCR_QUEUE_WAIT", "20"))
MAX_BODY = 4 * 1024 * 1024
MAX_SIDE = 2000
RATE_LIMIT = 15  # 每个 IP 每分钟

# 每个工位一对引擎：PP-OCRv4（中文准）+ PP-OCRv5 识别模型（英文空格准，只用来补英文行）
engines = queue.Queue()
for _ in range(WORKERS):
    engines.put(
        (
            RapidOCR(intra_op_num_threads=THREADS, inter_op_num_threads=1),
            RapidOCRv5(
                params={
                    "Rec.ocr_version": OCRVersion.PPOCRV5,
                    "Rec.model_type": ModelType.MOBILE,
                    "EngineConfig.onnxruntime.intra_op_num_threads": 2,
                    "Global.log_level": "error",
                }
            ),
        )
    )

hits = {}
hits_lock = threading.Lock()
stats = {"ok": 0, "busy": 0, "fail": 0, "cost": 0.0}


class OcrError(Exception):
    def __init__(self, status, code, message):
        super().__init__(message)
        self.status, self.code, self.message = status, code, message


def allow(ip):
    now = time.time()
    with hits_lock:
        if len(hits) > 5000:
            hits.clear()
        recent = [t for t in hits.get(ip, ()) if now - t < 60]
        ok = len(recent) < RATE_LIMIT
        if ok:
            recent.append(now)
        hits[ip] = recent
        return ok


def load_image(data):
    img = Image.open(io.BytesIO(data))
    img = ImageOps.exif_transpose(img).convert("RGB")
    w, h = img.size
    if max(w, h) > MAX_SIDE:
        s = MAX_SIDE / max(w, h)
        img = img.resize((max(1, int(w * s)), max(1, int(h * s))), Image.LANCZOS)
    return np.asarray(img)[:, :, ::-1].copy()  # RGB -> BGR


# ---------------- 版面重排 ----------------

CJK_RE = re.compile(
    r"[\u3000-\u303f\u3400-\u9fff\uf900-\ufaff\uff00-\uffef\u2e80-\u2fdf]"
)
LIST_RE = re.compile(
    r"^(\d{1,3}[.、)）]|[（(]\d{1,3}[)）]|[•·●○◦▪■\-*]|[□☐☑✓√✔]|[（(]?[一二三四五六七八九十]{1,3}[、.）)])\s*"
)
END_PUNCT = '。！？!?；;」』”"…'


def is_cjk(ch):
    return bool(ch) and bool(CJK_RE.match(ch))


def weighted_len(t):
    n = 0.0
    for ch in t:
        n += 1.0 if is_cjk(ch) else (0.3 if ch == " " else 0.55)
    return max(n, 0.5)


def joiner(a, b):
    """同一段里两行接起来：中文直接相连，英文补空格，英文断词的连字符去掉"""
    if not a:
        return b
    if not b:
        return a
    if a.endswith("-") and a[-2:-1].isalpha() and b[:1].isalpha():
        return a[:-1] + b
    if is_cjk(a[-1]) or is_cjk(b[0]):
        return a + b
    return a + " " + b


def pct(vals, p):
    v = sorted(vals)
    return v[min(len(v) - 1, max(0, int(round((len(v) - 1) * p))))] if v else 0.0


def to_rows(items):
    """把识别出的文字框按纵向重叠程度合成视觉上的一行；同一行里按横向位置排，隔得远的留两个空格"""
    items = sorted(items, key=lambda it: (it["y0"] + it["y1"]) / 2)
    rows = []
    for it in items:
        h = it["y1"] - it["y0"]
        for row in rows[-3:]:
            overlap = min(row["y1"], it["y1"]) - max(row["y0"], it["y0"])
            if overlap > 0.6 * min(h, row["y1"] - row["y0"]):
                row["items"].append(it)
                row["y0"] = min(row["y0"], it["y0"])
                row["y1"] = max(row["y1"], it["y1"])
                break
        else:
            rows.append({"items": [it], "y0": it["y0"], "y1": it["y1"]})
    out = []
    for row in rows:
        parts = sorted(row["items"], key=lambda it: it["x0"])
        text = parts[0]["text"]
        cs = (parts[0]["x1"] - parts[0]["x0"]) / weighted_len(parts[0]["text"])
        for prev, cur in zip(parts, parts[1:]):
            gap = cur["x0"] - prev["x1"]
            if gap > 2.5 * cs:
                sep = "  "
            elif is_cjk(text[-1:]) and is_cjk(cur["text"][:1]):
                sep = ""
            else:
                sep = " "
            text = text + sep + cur["text"]
        width = sum(p["x1"] - p["x0"] for p in parts)
        out.append(
            {
                "text": text.strip(),
                "x0": parts[0]["x0"],
                "x1": parts[-1]["x1"],
                "y0": row["y0"],
                "y1": row["y1"],
                "cy": (row["y0"] + row["y1"]) / 2,
                "cs": width / weighted_len("".join(p["text"] for p in parts)),
                "first": parts[0]["text"],
            }
        )
    out.sort(key=lambda r: r["cy"])
    return out


def checkbox(rows, i, left, right, cs):
    """“□”常被认成“口”：行首是口、行很短、上下有同样左对齐的短行时，当作复选框"""
    r = rows[i]
    t = r["text"]
    if t[:1] in "□☐":
        return True
    if t[:1] != "口" or len(t) > 24 or len(t) < 3 or r["x1"] > right - 3 * cs:
        return False
    if r["first"] == "口":
        return True
    for j in (i - 1, i + 1):
        if 0 <= j < len(rows):
            o = rows[j]
            if abs(o["x0"] - r["x0"]) < 0.8 * cs and o["x1"] < right - 3 * cs:
                return True
    return False


def layout(rows):
    """行 → 段落：看行距、缩进、行尾有没有写到右边界、序号与标题字号"""
    if not rows:
        return ""
    sizes = [r["cs"] for r in rows if weighted_len(r["text"]) >= 4] or [
        r["cs"] for r in rows
    ]
    cs = pct(sizes, 0.5) or 1.0
    left = pct([r["x0"] for r in rows], 0.1)
    right = pct([r["x1"] for r in rows], 0.9)
    pitches = [
        b["cy"] - a["cy"] for a, b in zip(rows, rows[1:]) if b["cy"] - a["cy"] > 0
    ]
    pitch = pct(pitches, 0.25) if pitches else cs * 1.6

    blocks = []
    cur = None
    for i, r in enumerate(rows):
        t = r["text"]
        prev = rows[i - 1] if i else None
        far = prev is not None and (r["cy"] - prev["cy"]) > 1.38 * pitch
        heading = (
            r["cs"] > 1.3 * cs
            and weighted_len(t) <= 30
            and t[-1:] not in END_PUNCT
            and len(rows) > 2
        )
        box = checkbox(rows, i, left, right, cs)
        m = None if box else LIST_RE.match(t)
        indent = r["x0"] - left > 1.2 * cs
        prev_short = prev is not None and prev["x1"] < right - 2.5 * cs
        if box:
            item = "- [ ] " + t[1:].strip()
        elif m is not None:
            item = normalize_list(t, m)
        else:
            item = None

        if (
            cur is None
            or heading
            or cur["kind"] == "heading"
            or item is not None
            or far
        ):
            new = True
        elif cur["kind"] == "list":
            # 列表项折行：下一行缩进到序号后面、又不是新的一项，就接在这一项后面
            new = not (r["x0"] > cur["x0"] + 0.8 * cs and not prev_short)
        elif indent:
            new = True
        elif prev_short:
            # 上一行没写到头：标点收尾就是段落结束；否则是一行行的短句，保留换行
            if (cur["text"][-1:] in END_PUNCT) or far:
                new = True
            else:
                cur["text"] += "\n" + t
                continue
        else:
            new = False

        if new:
            if heading and item is None:
                cur = {"kind": "heading", "text": t, "x0": r["x0"]}
            elif item is not None:
                cur = {"kind": "list", "text": item, "x0": r["x0"]}
            else:
                cur = {"kind": "para", "text": t, "x0": r["x0"]}
            blocks.append(cur)
        else:
            cur["text"] = joiner(cur["text"], t)

    out = []
    for i, b in enumerate(blocks):
        if i:
            out.append(
                "\n"
                if blocks[i - 1]["kind"] == "list" and b["kind"] == "list"
                else "\n\n"
            )
        out.append("## " + b["text"] if b["kind"] == "heading" else b["text"])
    return "".join(out).strip()


def normalize_list(t, m):
    mark = m.group(1).strip()
    rest = t[m.end() :].strip()
    if mark in "□☐":
        return "- [ ] " + rest
    if mark in "☑✓√✔":
        return "- [x] " + rest
    if mark in "•·●○◦▪■-*":
        return "- " + rest
    return mark + " " + rest


def warp(img, box):
    """按文字框的四个角把这一行摆正裁出来，四周留一点边"""
    pts = np.array(box, dtype=np.float32)
    w = int(max(np.linalg.norm(pts[0] - pts[1]), np.linalg.norm(pts[2] - pts[3])))
    h = int(max(np.linalg.norm(pts[0] - pts[3]), np.linalg.norm(pts[1] - pts[2])))
    pad = max(2, int(h * 0.15))
    dst = np.array(
        [[pad, pad], [w + pad, pad], [w + pad, h + pad], [pad, h + pad]],
        dtype=np.float32,
    )
    m = cv2.getPerspectiveTransform(pts, dst)
    return cv2.warpPerspective(
        img,
        m,
        (w + 2 * pad, h + 2 * pad),
        borderMode=cv2.BORDER_REPLICATE,
        flags=cv2.INTER_CUBIC,
    )


LATIN_RE = re.compile(r"[A-Za-z]")


def recognize(img):
    try:
        eng = engines.get(timeout=QUEUE_WAIT)
    except queue.Empty:
        stats["busy"] += 1
        raise OcrError(503, "busy", "识别服务繁忙")
    try:
        main, latin = eng
        result, _ = main(img, use_cls=True)
        items = []
        for box, text, score in result or []:
            text = (text or "").strip()
            if (
                not text
                or float(score) < 0.5
                or (len(text) == 1 and float(score) < 0.8)
            ):
                continue
            # 中文模型会吞掉英文单词之间的空格：英文为主的行再用 PP-OCRv5 识别一遍
            letters = len(LATIN_RE.findall(text))
            if letters >= 8 and letters / len(text) > 0.6:
                try:
                    r = latin(
                        warp(img, box), use_det=False, use_cls=False, use_rec=True
                    )
                    if (
                        r.txts
                        and r.scores[0] > 0.8
                        and abs(
                            len(r.txts[0].replace(" ", "")) - len(text.replace(" ", ""))
                        )
                        <= 3
                    ):
                        text = r.txts[0].strip()
                except Exception:
                    pass
            xs = [p[0] for p in box]
            ys = [p[1] for p in box]
            items.append(
                {
                    "text": text,
                    "x0": min(xs),
                    "y0": min(ys),
                    "x1": max(xs),
                    "y1": max(ys),
                }
            )
    finally:
        engines.put(eng)
    rows = to_rows(items)
    return layout(rows), len(rows)


class Handler(BaseHTTPRequestHandler):
    server_version = "MiaojiOCR/1"
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        pass

    def send_json(self, status, obj):
        body = json.dumps(obj, ensure_ascii=False).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        if self.path.split("?")[0].rstrip("/").endswith("/ocr/ping"):
            free = engines.qsize()
            return self.send_json(
                200,
                {
                    "ok": True,
                    "engine": "PP-OCR",
                    "free": free,
                    "workers": WORKERS,
                    "done": stats["ok"],
                    "busy": stats["busy"],
                    "fail": stats["fail"],
                    "avg": round(stats["cost"] / max(1, stats["ok"]), 2),
                },
            )
        self.send_json(404, {"ok": False, "code": "not_found", "message": "接口不存在"})

    def do_POST(self):
        try:
            self.send_json(200, self.handle_ocr())
        except OcrError as e:
            self.send_json(
                e.status, {"ok": False, "code": e.code, "message": e.message}
            )

    def handle_ocr(self):
        size = int(self.headers.get("Content-Length") or 0)
        if size <= 0 or size > MAX_BODY:
            self.close_connection = True
            raise OcrError(413, "too_large", "照片太大")
        body = self.rfile.read(size)
        if KEY and not hmac.compare_digest(self.headers.get("X-Ocr-Key", ""), KEY):
            raise OcrError(403, "forbidden", "无权访问")
        if not allow(self.headers.get("X-Real-IP") or self.client_address[0]):
            raise OcrError(429, "too_fast", "识别太频繁，请稍后再试")
        try:
            img = load_image(body)
        except Exception:
            raise OcrError(400, "bad_image", "照片格式无法识别")
        start = time.time()
        try:
            text, lines = recognize(img)
        except OcrError:
            raise
        except Exception:
            stats["fail"] += 1
            raise OcrError(500, "ocr_failed", "识别失败")
        cost = time.time() - start
        stats["ok"] += 1
        stats["cost"] += cost
        return {
            "ok": True,
            "text": text,
            "lines": lines,
            "cost": round(cost, 2),
            "engine": "cloud",
        }


def main():
    ThreadingHTTPServer.daemon_threads = True
    ThreadingHTTPServer.request_queue_size = 32
    ThreadingHTTPServer((HOST, PORT), Handler).serve_forever()


if __name__ == "__main__":
    main()
