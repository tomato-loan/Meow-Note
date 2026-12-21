"""笔记分享：登录用户为笔记生成分享页（/s/{id}）或纯文本直链（/r/{id}），任何人只读访问。

分享保存笔记内容的副本，客户端在笔记改动后推送新内容，访客页面定时拉取，做到改完即更新。
"""

import hashlib
import hmac
import json
import os
import re
import secrets
import threading
import time
from urllib.parse import parse_qsl

import admin
import share_md

SHARE_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "share")
SITE = os.environ.get("MJ_SITE", "https://note.tomato.loan").rstrip("/")

KINDS = ("page", "raw")
TTL_DAYS = (1, 7, 30, 0)  # 0 表示永久
ID_ALPHABET = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789"
ID_RE = re.compile(r"^[A-Za-z0-9]{10}$")
FILE_RE = re.compile(r"^[A-Za-z0-9_\-]{8,64}\.(jpg|png|webp)$")
MAX_TITLE = 200
MAX_TEXT = 300_000
MAX_SHARES = 500
UNLOCK_MAX_FAILS = 8
UNLOCK_WINDOW = 10 * 60
REPORT_MAX = 5
REPORT_WINDOW = 3600
REPORT_REASONS = ("违法违规", "色情低俗", "广告引流", "侵犯权益", "其他")

_lock = threading.Lock()
_unlock_fails = {}
_report_hits = {}
_assets = {}
_secret = None


class ShareError(Exception):
    def __init__(self, status, code, msg):
        super().__init__(msg)
        self.status, self.code, self.msg = status, code, msg


def init(c):
    c.executescript("""
        CREATE TABLE IF NOT EXISTS shares(
            id TEXT PRIMARY KEY,
            uid INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            note_id TEXT NOT NULL,
            kind TEXT NOT NULL,
            title TEXT NOT NULL DEFAULT '',
            body TEXT NOT NULL DEFAULT '',
            note_created INTEGER NOT NULL DEFAULT 0,
            note_updated INTEGER NOT NULL DEFAULT 0,
            gone INTEGER NOT NULL DEFAULT 0,
            theme TEXT NOT NULL DEFAULT 'md3', -- 已停用，保留以兼容已建的表
            pw TEXT NOT NULL DEFAULT '',
            expires INTEGER NOT NULL DEFAULT 0,
            created INTEGER NOT NULL,
            updated INTEGER NOT NULL,
            views INTEGER NOT NULL DEFAULT 0,
            UNIQUE(uid, note_id, kind));
        CREATE INDEX IF NOT EXISTS shares_uid ON shares(uid, updated);
        CREATE TABLE IF NOT EXISTS share_reports(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            share_id TEXT NOT NULL,
            reason TEXT NOT NULL,
            detail TEXT NOT NULL DEFAULT '',
            created INTEGER NOT NULL);
        """)


def now():
    return int(time.time())


def secret(data_dir):
    """签发访客解锁凭证用的密钥：首次生成后保存在数据目录，仅属主可读。"""
    global _secret
    if _secret is None:
        p = os.path.join(data_dir, "share.key")
        if not os.path.exists(p):
            fd = os.open(p, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
            with os.fdopen(fd, "wb") as f:
                f.write(secrets.token_bytes(32))
        with open(p, "rb") as f:
            _secret = f.read()
    return _secret


def asset(name):
    if name not in _assets:
        with open(os.path.join(SHARE_DIR, name), encoding="utf-8") as f:
            _assets[name] = f.read()
    return _assets[name]


def new_id():
    return "".join(secrets.choice(ID_ALPHABET) for _ in range(10))


def share_url(sid, kind):
    return f"{SITE}/{'s' if kind == 'page' else 'r'}/{sid}"


def share_json(r):
    return {
        "id": r["id"],
        "noteId": r["note_id"],
        "kind": r["kind"],
        "title": r["title"],
        "locked": bool(r["pw"]),
        "expires": r["expires"],
        "created": r["created"],
        "updated": r["updated"],
        "views": r["views"],
        "gone": bool(r["gone"]),
        "url": share_url(r["id"], r["kind"]),
    }


def expires_at(ttl):
    try:
        ttl = int(ttl)
    except (TypeError, ValueError):
        raise ShareError(400, "bad_ttl", "有效期不正确")
    if ttl not in TTL_DAYS:
        raise ShareError(400, "bad_ttl", "有效期不正确")
    return 0 if ttl == 0 else now() + ttl * 86400


def clean_text(v, limit, field):
    if not isinstance(v, str):
        raise ShareError(400, "bad_" + field, "内容格式不正确")
    if len(v) > limit:
        raise ShareError(413, "too_large", "笔记内容过长，无法分享")
    return v


def clean_ms(v):
    try:
        return max(0, int(v))
    except (TypeError, ValueError):
        return 0


def clean_ids(v):
    if not isinstance(v, list) or not v or len(v) > 200:
        raise ShareError(400, "bad_ids", "请选择要操作的分享")
    ids = [str(x) for x in v]
    if not all(ID_RE.match(x) for x in ids):
        raise ShareError(400, "bad_ids", "请选择要操作的分享")
    return ids


def pw_hash(pw):
    salt = secrets.token_bytes(16)
    dk = hashlib.scrypt(pw.encode(), salt=salt, n=2**14, r=8, p=1, dklen=32)
    return salt.hex() + "$" + dk.hex()


def pw_ok(pw, stored):
    try:
        salt, dk = stored.split("$")
        got = hashlib.scrypt(
            pw.encode(), salt=bytes.fromhex(salt), n=2**14, r=8, p=1, dklen=32
        )
        return hmac.compare_digest(got, bytes.fromhex(dk))
    except (ValueError, TypeError):
        return False


def clean_pw(v):
    v = v if isinstance(v, str) else ""
    if v and not 4 <= len(v) <= 32:
        raise ShareError(400, "bad_password", "访问密码需为 4 到 32 位")
    return v


# ---------- 登录后的管理接口 ----------


def create(c, uid, b):
    """为一条笔记创建分享；同一条笔记同一种分享已存在时更新它的设置与内容，链接不变。"""
    kind = b.get("kind")
    if kind not in KINDS:
        raise ShareError(400, "bad_kind", "分享方式不正确")
    note_id = str(b.get("noteId") or "")[:64]
    if not re.fullmatch(r"[A-Za-z0-9_\-]{1,64}", note_id):
        raise ShareError(400, "bad_note", "笔记不存在")
    title = clean_text(b.get("title", ""), MAX_TITLE, "title")
    body = clean_text(b.get("body", ""), MAX_TEXT, "body")
    if not title.strip() and not body.strip():
        raise ShareError(400, "empty", "空白笔记无法分享")
    if kind == "raw" and share_md.plain_problem(body):
        raise ShareError(422, "not_plain", "这篇笔记含有图片或格式，直链只支持纯文本")
    expires = expires_at(b.get("ttl", 1))
    pw = clean_pw(b.get("password")) if kind == "page" else ""
    t = now()
    row = c.execute(
        "SELECT * FROM shares WHERE uid=? AND note_id=? AND kind=?",
        (uid, note_id, kind),
    ).fetchone()
    values = (
        title,
        body,
        clean_ms(b.get("created")),
        clean_ms(b.get("updated")),
        expires,
    )
    if row:
        keep_pw = "password" not in b
        c.execute(
            "UPDATE shares SET title=?, body=?, note_created=?, note_updated=?, gone=0,"
            " expires=?, pw=?, updated=? WHERE id=?",
            values
            + (row["pw"] if keep_pw else (pw_hash(pw) if pw else ""), t, row["id"]),
        )
        sid = row["id"]
    else:
        count = c.execute("SELECT COUNT(*) FROM shares WHERE uid=?", (uid,)).fetchone()[
            0
        ]
        if count >= MAX_SHARES:
            raise ShareError(429, "too_many", "分享数量已达上限，请先撤销不用的分享")
        sid = new_id()
        while c.execute("SELECT 1 FROM shares WHERE id=?", (sid,)).fetchone():
            sid = new_id()
        c.execute(
            "INSERT INTO shares(id, uid, note_id, kind, title, body, note_created, note_updated,"
            " expires, pw, created, updated) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",
            (sid, uid, note_id, kind) + values + (pw_hash(pw) if pw else "", t, t),
        )
    c.commit()
    return share_json(c.execute("SELECT * FROM shares WHERE id=?", (sid,)).fetchone())


def push_content(c, uid, b):
    """笔记改动后推送新内容，更新这条笔记的所有分享；笔记删除时标记分享内容已删除。"""
    note_id = str(b.get("noteId") or "")[:64]
    gone = bool(b.get("deleted"))
    title = "" if gone else clean_text(b.get("title", ""), MAX_TITLE, "title")
    body = "" if gone else clean_text(b.get("body", ""), MAX_TEXT, "body")
    rows = c.execute(
        "SELECT id, kind FROM shares WHERE uid=? AND note_id=?", (uid, note_id)
    ).fetchall()
    for r in rows:
        c.execute(
            "UPDATE shares SET title=?, body=?, note_created=?, note_updated=?, gone=?, updated=?"
            " WHERE id=?",
            (
                title,
                body,
                clean_ms(b.get("created")),
                clean_ms(b.get("updated")),
                int(gone),
                now(),
                r["id"],
            ),
        )
    c.commit()
    return len(rows)


def list_mine(c, uid):
    rows = c.execute(
        "SELECT * FROM shares WHERE uid=? ORDER BY updated DESC", (uid,)
    ).fetchall()
    return [share_json(r) for r in rows]


def settings(c, uid, b):
    """批量修改有效期或访问密码；只改请求里出现的字段。"""
    ids = clean_ids(b.get("ids"))
    sets, args = [], []
    if "ttl" in b:
        sets.append("expires=?")
        args.append(expires_at(b.get("ttl")))
    if "password" in b:
        pw = clean_pw(b.get("password"))
        sets.append("pw=CASE WHEN kind='page' THEN ? ELSE '' END")
        args.append(pw_hash(pw) if pw else "")
    if not sets:
        # 旧版 App 仍可能只提交主题：主题已停用，原样返回列表
        if "theme" in b:
            return list_mine(c, uid)
        raise ShareError(400, "nothing", "没有要修改的设置")
    marks = ",".join("?" * len(ids))
    c.execute(
        f"UPDATE shares SET {', '.join(sets)}, updated=? WHERE uid=? AND id IN ({marks})",
        args + [now(), uid] + ids,
    )
    c.commit()
    return list_mine(c, uid)


def revoke(c, uid, b):
    ids = clean_ids(b.get("ids"))
    marks = ",".join("?" * len(ids))
    n = c.execute(
        f"DELETE FROM shares WHERE uid=? AND id IN ({marks})", [uid] + ids
    ).rowcount
    c.commit()
    return n


# ---------- 访客页面 ----------


def client_ip(h):
    return h.headers.get("X-Real-IP") or h.client_address[0]


def hit_limited(table, key, limit, window):
    t = now()
    with _lock:
        hits = [x for x in table.get(key, []) if t - x < window]
        if len(table) > 5000:
            table.clear()
        table[key] = hits
        return len(hits) >= limit


def add_hit(table, key):
    with _lock:
        table.setdefault(key, []).append(now())


def cookie_name(sid):
    return "mjs_" + sid


def unlock_token(data_dir, row):
    return hmac.new(
        secret(data_dir), (row["id"] + row["pw"]).encode(), hashlib.sha256
    ).hexdigest()


def unlocked(h, data_dir, row):
    if not row["pw"]:
        return True
    raw = h.headers.get("Cookie", "")
    for part in raw.split(";"):
        k, _, v = part.strip().partition("=")
        if k == cookie_name(row["id"]):
            return hmac.compare_digest(v, unlock_token(data_dir, row))
    return False


def send(h, status, body, ctype, headers=None, nonce=None):
    data = body.encode() if isinstance(body, str) else body
    h.send_response(status)
    h.send_header("Content-Type", ctype)
    h.send_header("Content-Length", str(len(data)))
    h.send_header("Cache-Control", "no-store")
    h.send_header("X-Content-Type-Options", "nosniff")
    h.send_header("X-Robots-Tag", "noindex, nofollow")
    h.send_header("Referrer-Policy", "no-referrer")
    if nonce:
        h.send_header(
            "Content-Security-Policy",
            "default-src 'none'; img-src 'self' data:; connect-src 'self';"
            f" style-src 'nonce-{nonce}'; script-src 'nonce-{nonce}';"
            " form-action 'self'; frame-ancestors 'none'; base-uri 'none'",
        )
    for k, v in (headers or {}).items():
        h.send_header(k, v)
    h.end_headers()
    h.wfile.write(data)


def fill(template, values):
    return re.sub(r"\{\{(\w+)}}", lambda m: values.get(m.group(1), ""), template)


def esc(s):
    return share_md.esc(s)


def page_shell(h, status, title, main, nonce=None, extra_head=""):
    nonce = nonce or secrets.token_urlsafe(16)
    send(
        h,
        status,
        fill(
            asset("page.html"),
            {
                "title": esc(title),
                "nonce": nonce,
                "css": asset("page.css"),
                "js": asset("page.js"),
                "head": extra_head,
                "main": main,
                "site": esc(SITE),
            },
        ),
        "text/html; charset=utf-8",
        nonce=nonce,
    )


# 状态页图标取自 Google Material Symbols Rounded（Apache 2.0），路径原样引用，不做改动
MS_PATHS = {
    "link_off": "m625-449-71-71h46q17 0 28.5 11.5T640-480q0 10-4 18t-11 13ZM820-84q-11 11-28 11t-28-11L84-764q-11-11-11-28t11-28q11-11 28-11t28 11l680 680q11 11 11 28t-11 28ZM280-280q-83 0-141.5-58.5T80-480q0-69 42-123t108-71l74 74h-24q-50 0-85 35t-35 85q0 50 35 85t85 35h120q17 0 28.5 11.5T440-320q0 17-11.5 28.5T400-280H280Zm80-160q-17 0-28.5-11.5T320-480q0-17 11.5-28.5T360-520h25l79 80H360Zm380 112q-9-14-6.5-30t16.5-25q23-17 36.5-42t13.5-55q0-50-35-85t-85-35H560q-17 0-28.5-11.5T520-640q0-17 11.5-28.5T560-680h120q83 0 141.5 58.5T880-480q0 49-22.5 91.5T795-318q-14 9-30 6.5T740-328Z",
    "timer_off": "M480-800q60 0 117.5 20T706-722l28-28q11-11 28-11t28 11q11 11 11 28t-11 28l-28 28q38 51 58 108.5T840-440q0 26-4 51.5T824-337q-7 22-22.5 29t-29.5 2q-14-5-23.5-18t-3.5-30q8-22 11.5-43.5T760-440q0-116-82-198t-198-82q-20 0-43 3.5T391-705q-17 5-29-4t-17-23q-5-14 1.5-29.5T373-784q26-8 53-12t54-4Zm40 248v-48q0-17-11.5-28.5T480-640q-10 0-18.5 4T448-624l72 72ZM480-80q-74 0-139.5-28.5T226-186q-49-49-77.5-114.5T120-440q0-60 18.5-115.5T192-656L84-764q-11-11-11-28t11-28q11-11 28-11t28 11l680 680q11 11 11 28t-11 28q-11 11-28 11t-28-11l-68-68q-48 35-103.5 53.5T480-80Zm0-80q42 0 82-13t75-37L248-599q-24 35-36 75t-12 84q0 116 82 198t198 82Zm-80-680q-17 0-28.5-11.5T360-880q0-17 11.5-28.5T400-920h160q17 0 28.5 11.5T600-880q0 17-11.5 28.5T560-840H400Zm43 435Zm113-112Z",
    "block": "M480-80q-83 0-156-31.5T197-197q-54-54-85.5-127T80-480q0-83 31.5-156T197-763q54-54 127-85.5T480-880q83 0 156 31.5T763-763q54 54 85.5 127T880-480q0 83-31.5 156T763-197q-54 54-127 85.5T480-80Zm0-80q54 0 104-17.5t92-50.5L228-676q-33 42-50.5 92T160-480q0 134 93 227t227 93Zm252-124q33-42 50.5-92T800-480q0-134-93-227t-227-93q-54 0-104 17.5T284-732l448 448Z",
    "delete": "M280-120q-33 0-56.5-23.5T200-200v-520q-17 0-28.5-11.5T160-760q0-17 11.5-28.5T200-800h160q0-17 11.5-28.5T400-840h160q17 0 28.5 11.5T600-800h160q17 0 28.5 11.5T800-760q0 17-11.5 28.5T760-720v520q0 33-23.5 56.5T680-120H280Zm400-600H280v520h400v-520ZM400-280q17 0 28.5-11.5T440-320v-280q0-17-11.5-28.5T400-640q-17 0-28.5 11.5T360-600v280q0 17 11.5 28.5T400-280Zm160 0q17 0 28.5-11.5T600-320v-280q0-17-11.5-28.5T560-640q-17 0-28.5 11.5T520-600v280q0 17 11.5 28.5T560-280ZM280-720v520-520Z",
}

NOTICES = {
    "missing": (
        404,
        "分享不存在或已撤销",
        "链接可能不完整，或者分享者已经撤销了这条分享。",
        "",
        "link_off",
    ),
    "expired": (
        410,
        "分享已过期",
        "这条分享的有效期已经结束，可以请分享者重新分享。",
        " is-warn",
        "timer_off",
    ),
    "blocked": (
        403,
        "分享暂不可访问",
        "分享者的账号目前处于封禁状态，这条分享暂时无法查看。",
        " is-muted",
        "block",
    ),
    "gone": (
        404,
        "内容已被删除",
        "分享者已经删除了这篇笔记，分享随之下线。",
        " is-muted",
        "delete",
    ),
}


def notice(h, state):
    status, title, text, tone, icon = NOTICES[state]
    page_shell(
        h,
        status,
        title,
        '<main class="stage"><section class="stage-card" aria-labelledby="notice-title">'
        f'<div class="stage-badge{tone}" aria-hidden="true"><svg class="ms" viewBox="0 -960 960 960">'
        f'<path d="{MS_PATHS[icon]}"/></svg></div>'
        f'<h1 class="stage-title" id="notice-title">{esc(title)}</h1>'
        f'<p class="stage-body">{esc(text)}</p>'
        f'<a class="btn btn-tonal" href="{esc(SITE)}/">了解喵记</a>'
        "</section></main>",
    )


def find(c, sid):
    if not ID_RE.match(sid):
        return None, "missing"
    row = c.execute(
        "SELECT s.*, u.nickname, u.avatar_ver FROM shares s JOIN users u ON u.id=s.uid"
        " WHERE s.id=?",
        (sid,),
    ).fetchone()
    if not row:
        return None, "missing"
    if row["expires"] and row["expires"] < now():
        return row, "expired"
    if row["gone"]:
        return row, "gone"
    if admin.ban_of(c, row["uid"]):
        return row, "blocked"
    return row, "ok"


def article(row):
    sid = row["id"]
    body, _ = share_md.render(row["body"], lambda name: f"/s/{sid}/f/{name}")
    return body


def meta(row):
    return {
        "title": row["title"],
        "created": row["note_created"],
        "updated": row["note_updated"],
        "words": share_md.word_count(row["title"], row["body"]),
        "version": row["updated"],
    }


def render_page(h, row, data_dir):
    m = meta(row)
    nick = (row["nickname"] or "").strip()
    has_avatar = row["avatar_ver"] > 0 and os.path.exists(
        os.path.join(data_dir, "avatars", f"{row['uid']}.img")
    )
    avatar = (
        f'<img class="avatar" src="/s/{row["id"]}/avatar?v={row["avatar_ver"]}"'
        ' width="44" height="44" alt="">'
        if has_avatar
        else '<span class="avatar" aria-hidden="true">喵</span>'
    )
    created = time.strftime(
        "%Y-%m-%d %H:%M", time.localtime((m["created"] or row["created"] * 1000) / 1000)
    )
    updated = time.strftime(
        "%Y-%m-%d %H:%M", time.localtime((m["updated"] or row["updated"] * 1000) / 1000)
    )
    main = fill(
        asset("article.html"),
        {
            "id": row["id"],
            "title": esc(row["title"] or "无标题"),
            "avatar": avatar,
            "nickname": esc(nick or "这个人木有设置昵称"),
            "created_ms": str(m["created"]),
            "updated_ms": str(m["updated"]),
            "created": created,
            "updated": updated,
            "words": str(m["words"]),
            "version": str(m["version"]),
            "body": article(row),
            "site": esc(SITE),
            "expires_item": (
                '<div class="fact"><dt>有效期至</dt><dd>'
                f'<time data-ms="{row["expires"] * 1000}">'
                f'{time.strftime("%Y-%m-%d %H:%M", time.localtime(row["expires"]))}</time></dd></div>'
                if row["expires"]
                else ""
            ),
        },
    )
    head = (
        f'<meta property="og:title" content="{esc(row["title"] or "无标题")}">'
        f'<meta property="og:description" content="{esc(share_md.summary(row["body"]))}">'
        f'<meta name="description" content="{esc(share_md.summary(row["body"]))}">'
    )
    page_shell(h, 200, row["title"] or "无标题", main, extra_head=head)


def render_gate(h, row, status=200, error=""):
    """密码页；error 非空时把输入框标为错误并在下方提示。"""
    main = fill(
        asset("gate.html"),
        {
            "id": row["id"],
            "title": esc(row["title"] or "无标题"),
            "invalid": " is-invalid" if error else "",
            "aria_invalid": ' aria-invalid="true"' if error else "",
            "help_role": 'role="alert"' if error else "",
            "help": esc(error),
        },
    )
    page_shell(h, status, "输入访问密码", main)


def read_form(h, limit=4096):
    length = h.headers.get("Content-Length") or "0"
    if not re.fullmatch(r"[0-9]{1,6}", length) or int(length) > limit:
        raise ShareError(413, "too_large", "内容过大")
    return h.rfile.read(int(length)).decode("utf-8", "replace")


def public(h, method, path, db, data_dir, send_mail):
    """处理 /s/ 与 /r/ 下的访客请求。"""
    parts = path.strip("/").split("/")
    prefix, sid, rest = parts[0], parts[1] if len(parts) > 1 else "", parts[2:]
    c = db()
    row, state = find(c, sid)

    if prefix == "r":
        if method != "GET" or rest:
            return send(h, 404, "未找到", "text/plain; charset=utf-8")
        cors = {"Access-Control-Allow-Origin": "*"}
        if state == "ok" and row["kind"] != "raw":
            state = "missing"
        if state != "ok":
            text = {
                "missing": "分享不存在或已撤销",
                "expired": "分享已过期",
                "gone": "内容已被删除",
                "blocked": "分享暂不可访问",
            }
            code = {"missing": 404, "expired": 410, "gone": 404, "blocked": 403}[state]
            return send(h, code, text[state], "text/plain; charset=utf-8", cors)
        if share_md.plain_problem(row["body"]):
            return send(h, 409, "内容已不是纯文本", "text/plain; charset=utf-8", cors)
        c.execute("UPDATE shares SET views=views+1 WHERE id=?", (sid,))
        c.commit()
        return send(h, 200, row["body"], "text/plain; charset=utf-8", cors)

    if state == "ok" and row["kind"] != "page":
        state = "missing"
    if state != "ok":
        if rest:
            return send(h, 404, "{}", "application/json; charset=utf-8")
        return notice(h, state)

    if rest == ["report"] and method == "POST":
        return report(h, row, c, send_mail)
    if rest == ["unlock"] and method == "POST":
        return unlock(h, row, data_dir)
    if method != "GET":
        return send(h, 405, "", "text/plain; charset=utf-8")
    open_ = unlocked(h, data_dir, row)
    if not rest:
        if not open_:
            return render_gate(h, row)
        c.execute("UPDATE shares SET views=views+1 WHERE id=?", (sid,))
        c.commit()
        return render_page(h, row, data_dir)
    if not open_:
        return send(h, 401, "{}", "application/json; charset=utf-8")
    if rest == ["data"]:
        payload = dict(meta(row), html=article(row))
        return send(
            h,
            200,
            json.dumps(payload, ensure_ascii=False),
            "application/json; charset=utf-8",
        )
    if rest == ["avatar"]:
        p = os.path.join(data_dir, "avatars", f"{row['uid']}.img")
        if not os.path.exists(p):
            return send(h, 404, "", "text/plain; charset=utf-8")
        with open(p, "rb") as f:
            raw = f.read()
        return send(
            h, 200, raw, image_type(raw), {"Cache-Control": "public, max-age=86400"}
        )
    if len(rest) == 2 and rest[0] == "f" and FILE_RE.match(rest[1]):
        _, files = share_md.render(row["body"], lambda n: n)
        p = os.path.join(data_dir, "files", str(row["uid"]), rest[1])
        if rest[1] not in files or not os.path.exists(p):
            return send(h, 404, "", "text/plain; charset=utf-8")
        with open(p, "rb") as f:
            raw = f.read()
        return send(h, 200, raw, image_type(raw))
    return send(h, 404, "", "text/plain; charset=utf-8")


def image_type(raw):
    if raw[:4] == b"\x89PNG":
        return "image/png"
    if raw[8:12] == b"WEBP":
        return "image/webp"
    return "image/jpeg"


def unlock(h, row, data_dir):
    key = row["id"] + "|" + client_ip(h)
    if hit_limited(_unlock_fails, key, UNLOCK_MAX_FAILS, UNLOCK_WINDOW):
        return render_gate(h, row, 429, "尝试次数过多，请 10 分钟后再试")
    form = dict(parse_qsl(read_form(h)))
    if not row["pw"] or pw_ok(form.get("password", ""), row["pw"]):
        cookie = (
            f"{cookie_name(row['id'])}={unlock_token(data_dir, row)}; Path=/s/{row['id']};"
            " Max-Age=2592000; HttpOnly; Secure; SameSite=Lax"
        )
        return send(
            h,
            303,
            "",
            "text/plain; charset=utf-8",
            {"Location": f"/s/{row['id']}", "Set-Cookie": cookie},
        )
    add_hit(_unlock_fails, key)
    return render_gate(h, row, 401, "密码不正确，请重新输入")


def report(h, row, c, send_mail):
    ip = client_ip(h)
    if hit_limited(_report_hits, ip, REPORT_MAX, REPORT_WINDOW):
        return send(
            h,
            429,
            json.dumps(
                {"ok": False, "message": "举报过于频繁，请稍后再试"}, ensure_ascii=False
            ),
            "application/json; charset=utf-8",
        )
    try:
        b = json.loads(read_form(h))
    except (ValueError, ShareError):
        b = {}
    reason = b.get("reason") if b.get("reason") in REPORT_REASONS else None
    if not reason:
        return send(
            h,
            400,
            json.dumps({"ok": False, "message": "请选择举报原因"}, ensure_ascii=False),
            "application/json; charset=utf-8",
        )
    detail = str(b.get("detail") or "").strip()[:500]
    add_hit(_report_hits, ip)
    c.execute(
        "INSERT INTO share_reports(share_id, reason, detail, created) VALUES(?,?,?,?)",
        (row["id"], reason, detail, now()),
    )
    c.commit()
    url = share_url(row["id"], row["kind"])
    body = f"""
<div style="font-family:-apple-system,'PingFang SC','Microsoft YaHei',sans-serif;max-width:520px;margin:24px auto;padding:28px;border-radius:24px;background:#F3F7FC;color:#1B2430">
  <div style="font-size:20px;font-weight:700;color:#3A6EA5">喵记分享被举报</div>
  <p style="font-size:15px">原因：{esc(reason)}</p>
  <p style="font-size:15px;white-space:pre-wrap">补充：{esc(detail) or "无"}</p>
  <p style="font-size:15px">分享：<a href="{esc(url)}">{esc(url)}</a></p>
  <p style="font-size:15px">标题：{esc(row["title"] or "无标题")}</p>
  <p style="font-size:15px">分享者编号：{row["uid"]}</p>
  <p style="font-size:14px;color:#56606C">{time.strftime("%Y-%m-%d %H:%M:%S")}</p>
</div>"""
    try:
        send_mail(f"喵记分享举报：{reason}", body)
    except Exception:
        # 邮件发不出去时举报仍已入库，不让访客重复提交
        pass
    return send(
        h,
        200,
        json.dumps({"ok": True}, ensure_ascii=False),
        "application/json; charset=utf-8",
    )
