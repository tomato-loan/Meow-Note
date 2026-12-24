"""喵记云端服务：账号、邮箱验证、资料与笔记同步。"""

import base64
import binascii
import hashlib
import hmac
import json
import os
import re
import secrets
import smtplib
import sqlite3
import ssl
import threading
import time
from email.header import Header
from email.mime.text import MIMEText
from email.utils import formataddr
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qsl

import admin
import feed
import share

HOST = os.environ.get("MJ_HOST", "127.0.0.1")
PORT = int(os.environ.get("MJ_PORT", "18820"))
DATA = os.environ.get("MJ_DATA", "/www/miaoji-data")
LOG_DIR = os.environ.get("MJ_LOGS", "/www/wwwroot/note.tomato.loan/logs")
SMTP_HOST = os.environ.get("MJ_SMTP_HOST", "smtp.qq.com")
SMTP_PORT = int(os.environ.get("MJ_SMTP_PORT", "465"))
SMTP_USER = os.environ.get("MJ_SMTP_USER", "")
SMTP_PASS = os.environ.get("MJ_SMTP_PASS", "")
# 分享被举报时的提醒收件地址；未设置时发给发信账号自己
REPORT_TO = os.environ.get("MJ_REPORT_TO", "")

CODE_TTL = 600
CODE_GAP = 60
TOKEN_TTL = 90 * 86400
MAX_BODY = 6 * 1024 * 1024
EMAIL_RE = re.compile(r"^[^@\s]{1,64}@[^@\s]{1,190}\.[A-Za-z]{2,24}$")

os.makedirs(os.path.join(DATA, "avatars"), exist_ok=True)
os.makedirs(os.path.join(DATA, "files"), exist_ok=True)
os.makedirs(LOG_DIR, exist_ok=True)
_local = threading.local()
_log_hits = {}
_mail_lock = threading.Lock()
_login_fails = {}
_fail_lock = threading.Lock()
LOGIN_WINDOW = 15 * 60
LOGIN_MAX_FAILS = 10


def db():
    conn = getattr(_local, "conn", None)
    if conn is None:
        conn = sqlite3.connect(os.path.join(DATA, "miaoji.db"), timeout=15)
        conn.row_factory = sqlite3.Row
        conn.execute("PRAGMA journal_mode=WAL")
        conn.execute("PRAGMA foreign_keys=ON")
        _local.conn = conn
    return conn


def init_db():
    c = db()
    c.executescript("""
        CREATE TABLE IF NOT EXISTS users(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            email TEXT UNIQUE NOT NULL,
            pw TEXT NOT NULL,
            nickname TEXT NOT NULL,
            bio TEXT NOT NULL DEFAULT '',
            avatar_ver INTEGER NOT NULL DEFAULT 0,
            created INTEGER NOT NULL);
        CREATE TABLE IF NOT EXISTS codes(
            email TEXT NOT NULL,
            purpose TEXT NOT NULL,
            hash TEXT NOT NULL,
            sent INTEGER NOT NULL,
            tries INTEGER NOT NULL DEFAULT 0,
            PRIMARY KEY(email, purpose));
        CREATE TABLE IF NOT EXISTS tokens(
            hash TEXT PRIMARY KEY,
            uid INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            device TEXT NOT NULL DEFAULT '',
            expires INTEGER NOT NULL);
        CREATE TABLE IF NOT EXISTS items(
            uid INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            kind TEXT NOT NULL,
            id TEXT NOT NULL,
            data TEXT NOT NULL,
            updated INTEGER NOT NULL,
            deleted INTEGER NOT NULL DEFAULT 0,
            seq INTEGER NOT NULL,
            PRIMARY KEY(uid, kind, id));
        CREATE INDEX IF NOT EXISTS items_seq ON items(uid, seq);
        CREATE TABLE IF NOT EXISTS counters(uid INTEGER PRIMARY KEY, seq INTEGER NOT NULL);
        """)
    share.init(c)
    admin.init(c)
    feed.init(c)
    c.commit()


def now():
    return int(time.time())


def sha(s):
    return hashlib.sha256(s.encode()).hexdigest()


def hash_pw(pw):
    salt = secrets.token_bytes(16)
    dk = hashlib.scrypt(pw.encode(), salt=salt, n=2**14, r=8, p=1, dklen=32)
    return "s1$" + base64.b64encode(salt).decode() + "$" + base64.b64encode(dk).decode()


def check_pw(pw, stored):
    try:
        _, s, d = stored.split("$")
        dk = hashlib.scrypt(
            pw.encode(), salt=base64.b64decode(s), n=2**14, r=8, p=1, dklen=32
        )
        return hmac.compare_digest(dk, base64.b64decode(d))
    except Exception:
        return False


class ApiError(Exception):
    def __init__(self, status, code, msg):
        super().__init__(msg)
        self.status, self.code, self.msg = status, code, msg


def mask(email):
    name, _, domain = email.partition("@")
    return name[:3] + "***@" + domain


def mail_log(to, subject, result):
    # 只记录时间、打码后的收件人、主题和结果，不记录验证码与授权码
    try:
        with open(os.path.join(DATA, "mail.log"), "a", encoding="utf-8") as f:
            f.write(
                f"{time.strftime('%Y-%m-%d %H:%M:%S')}\t{mask(to)}\t{subject}\t{result}\n"
            )
    except OSError:
        pass


def send_mail(to, subject, html):
    if not SMTP_USER or not SMTP_PASS:
        mail_log(to, subject, "未配置发信账号")
        raise ApiError(503, "mail_unavailable", "邮件服务暂时不可用，请稍后再试")
    msg = MIMEText(html, "html", "utf-8")
    msg["From"] = formataddr((str(Header("喵记", "utf-8")), SMTP_USER))
    msg["To"] = to
    msg["Subject"] = Header(subject, "utf-8")
    try:
        with _mail_lock:
            with smtplib.SMTP_SSL(
                SMTP_HOST, SMTP_PORT, context=ssl.create_default_context(), timeout=20
            ) as s:
                s.login(SMTP_USER, SMTP_PASS)
                s.sendmail(SMTP_USER, [to], msg.as_string())
    except smtplib.SMTPRecipientsRefused:
        mail_log(to, subject, "收件地址被拒收")
        raise ApiError(400, "bad_recipient", "这个邮箱无法接收邮件，请检查是否输错")
    except smtplib.SMTPAuthenticationError:
        mail_log(to, subject, "发信账号登录失败")
        raise ApiError(502, "mail_failed", "邮件发送失败，请稍后再试")
    except (smtplib.SMTPException, OSError) as e:
        mail_log(to, subject, f"发送失败 {type(e).__name__}")
        raise ApiError(502, "mail_failed", "邮件发送失败，请稍后再试")
    mail_log(to, subject, "已发送")


def code_mail(code, purpose):
    title = {
        "register": "注册验证码",
        "reset": "重置密码验证码",
        "delete": "注销账号验证码",
    }[purpose]
    return (
        title,
        f"""
<div style="font-family:-apple-system,'PingFang SC','Microsoft YaHei',sans-serif;max-width:440px;margin:24px auto;padding:32px;border-radius:24px;background:#F3F7FC;color:#1B2430">
  <div style="font-size:20px;font-weight:700;color:#3A6EA5">喵记</div>
  <div style="margin-top:20px;font-size:15px">你的{title}：</div>
  <div style="margin:16px 0;font-size:36px;letter-spacing:10px;font-weight:700;color:#1F4E80">{code}</div>
  <div style="font-size:14px;color:#56606C">10 分钟内有效。如非本人操作，请忽略本邮件。</div>
</div>""",
    )


def norm_email(v):
    v = (v or "").strip().lower()
    if not EMAIL_RE.match(v):
        raise ApiError(400, "bad_email", "邮箱格式不正确")
    return v


def need_pw(v):
    v = v or ""
    if len(v) < 8 or len(v) > 64:
        raise ApiError(400, "bad_password", "密码长度需为 8 到 64 位")
    if not (re.search(r"[A-Za-z]", v) and re.search(r"\d", v)):
        raise ApiError(400, "bad_password", "密码需同时包含字母和数字")
    return v


def take_code(email, purpose, code):
    c = db()
    row = c.execute(
        "SELECT * FROM codes WHERE email=? AND purpose=?", (email, purpose)
    ).fetchone()
    if not row or now() - row["sent"] > CODE_TTL:
        raise ApiError(400, "code_expired", "验证码已过期，请重新获取")
    if row["tries"] >= 5:
        raise ApiError(429, "code_locked", "尝试次数过多，请重新获取验证码")
    if not hmac.compare_digest(
        row["hash"], sha(email + purpose + (code or "").strip())
    ):
        c.execute(
            "UPDATE codes SET tries=tries+1 WHERE email=? AND purpose=?",
            (email, purpose),
        )
        c.commit()
        raise ApiError(400, "code_wrong", "验证码不正确")
    c.execute("DELETE FROM codes WHERE email=? AND purpose=?", (email, purpose))


def issue_token(uid, device):
    raw = secrets.token_urlsafe(32)
    c = db()
    c.execute("DELETE FROM tokens WHERE expires<?", (now(),))
    c.execute(
        "INSERT INTO tokens VALUES(?,?,?,?)",
        (sha(raw), uid, device[:80], now() + TOKEN_TTL),
    )
    return raw


def user_json(u):
    return {
        "id": u["id"],
        "email": u["email"],
        "nickname": u["nickname"],
        "bio": u["bio"],
        "avatarVer": u["avatar_ver"],
        "coverVer": feed.cover_ver(db(), u["id"]),
        "created": u["created"],
    }


def next_seq(uid):
    c = db()
    c.execute(
        "INSERT INTO counters VALUES(?,1) ON CONFLICT(uid) DO UPDATE SET seq=seq+1",
        (uid,),
    )
    return c.execute("SELECT seq FROM counters WHERE uid=?", (uid,)).fetchone()[0]


def delete_user(uid):
    """删除账号及其数据（令牌、同步数据、分享随外键一并删除），并移除头像文件；调用方负责提交。"""
    c = db()
    c.execute("DELETE FROM users WHERE id=?", (uid,))
    c.execute("DELETE FROM counters WHERE uid=?", (uid,))
    p = os.path.join(DATA, "avatars", f"{uid}.img")
    if os.path.exists(p):
        os.remove(p)
    feed.delete_user_files(DATA, uid)


def sealed_json(raw, limit):
    """App 发来的请求体是 {"_mj": "<UTF-8 JSON 逐字节异或 0x5A 后的 Base64>"} 时还原出里面的 JSON 文本，否则返回 None。

    站点前面的宝塔防火墙会扫描请求体（Base64 也会先解开再扫），日记里的命令行片段（find … -exec、/etc/passwd 等）
    会被当成攻击拦下，所以 App 统一换一层皮；异或只为让防火墙认不出原文，不是加密。旧版 App 的明文请求不受影响。
    """
    s = raw.lstrip()
    if not s.startswith('{"_mj"'):
        return None
    try:
        obj = json.loads(s)
    except ValueError:
        return None
    if not isinstance(obj, dict) or set(obj) != {"_mj"} or not isinstance(obj["_mj"], str):
        return None
    try:
        inner = base64.b64decode(obj["_mj"], validate=True)
    except (ValueError, binascii.Error):
        raise ValueError("bad sealed body")
    if len(inner) > limit:
        raise ApiError(413, "too_large", "内容过大")
    return bytes(c ^ SEAL_MASK for c in inner).decode("utf-8")


SEAL_MASK = 0x5A


def unique_fields(pairs):
    fields = dict(pairs)
    if len(fields) != len(pairs):
        raise ValueError("duplicate field")
    return fields


class Handler(BaseHTTPRequestHandler):
    server_version = "Miaoji/1"
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        pass

    def reply(
        self,
        status,
        obj=None,
        raw=None,
        ctype="application/json; charset=utf-8",
        cache="public, max-age=300",
        headers=None,
    ):
        body = raw if raw is not None else json.dumps(obj, ensure_ascii=False).encode()
        self.send_response(status)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store" if raw is None else cache)
        for k, v in (headers or {}).items():
            self.send_header(k, v)
        self.end_headers()
        self.wfile.write(body)

    def body(self, strict=False, limit=MAX_BODY):
        length = self.headers.get("Content-Length") or "0"
        if strict and (
            "Transfer-Encoding" in self.headers
            or len(self.headers.get_all("Content-Length", [])) > 1
            or not re.fullmatch(r"[0-9]{1,19}", length)
        ):
            self.close_connection = True
            raise ApiError(400, "bad_json", "请求长度不正确")
        n = int(length)
        # App 把请求体封成 {"_mj": "..."}（见 sealed_json），Base64 比原文大三分之一，上限按封装后的长度放宽
        if n > limit * 4 // 3 + 1024:
            self.close_connection = True
            raise ApiError(413, "too_large", "内容过大")
        if n == 0:
            return {}
        try:
            raw = self.rfile.read(n).decode()
            text = sealed_json(raw, limit)
            if text is None:
                if n > limit:
                    raise ApiError(413, "too_large", "内容过大")
                text = raw
            obj = json.loads(
                text,
                object_pairs_hook=unique_fields if strict else None,
            )
            if strict and not isinstance(obj, dict):
                raise ValueError()
            return obj
        except (ValueError, RecursionError, UnicodeDecodeError):
            raise ApiError(400, "bad_json", "请求格式不正确")

    def auth(self):
        h = self.headers.get("Authorization", "")
        if not h.startswith("Bearer "):
            raise ApiError(401, "unauthorized", "请先登录")
        row = (
            db()
            .execute(
                "SELECT u.* FROM tokens t JOIN users u ON u.id=t.uid WHERE t.hash=? AND t.expires>?",
                (sha(h[7:].strip()), now()),
            )
            .fetchone()
        )
        if not row:
            raise ApiError(401, "unauthorized", "登录已失效，请重新登录")
        ban = admin.ban_of(db(), row["id"])
        if ban:
            raise ApiError(403, "banned", admin.ban_message(ban))
        return row

    def viewer(self):
        """读取接口的可选登录：带有效令牌时返回用户，否则返回 None（不报错）。"""
        try:
            return self.auth() if self.headers.get("Authorization") else None
        except ApiError:
            return None

    def route(self, method):
        path = self.path.split("?")[0].rstrip("/")
        if path.startswith(("/s/", "/r/")):
            return share.public(self, method, path, db, DATA, self.report_mail)
        for prefix in ("/miaoji/api", "/api"):
            if path.startswith(prefix):
                path = path[len(prefix) :]
                break
        if path == "/admin" or path.startswith("/admin/"):
            return admin.handle(self, method, path[6:], ADMIN_CTX)
        if path.startswith("/feed/"):
            return feed.handle(self, method, path[5:], FEED_CTX)
        fn = ROUTES.get((method, path))
        if fn is None and method == "GET" and path.startswith("/avatar/"):
            return self.avatar(path[8:])
        if fn is None and method == "GET" and path.startswith("/file/"):
            return self.file(path[6:])
        if fn is None:
            raise ApiError(404, "not_found", "接口不存在")
        return fn(self)

    def handle_any(self, method):
        try:
            self.route(method)
        except (ApiError, share.ShareError, admin.AdminError, feed.FeedError) as e:
            self.reply(e.status, {"ok": False, "code": e.code, "message": e.msg})
        except smtplib.SMTPException:
            self.reply(
                502,
                {
                    "ok": False,
                    "code": "mail_failed",
                    "message": "邮件发送失败，请稍后再试",
                },
            )
        except Exception:
            self.reply(
                500, {"ok": False, "code": "server_error", "message": "服务暂时不可用"}
            )

    def do_GET(self):
        self.handle_any("GET")

    def do_POST(self):
        self.handle_any("POST")

    def do_DELETE(self):
        self.handle_any("DELETE")

    def ping(self):
        self.reply(
            200,
            {
                "ok": True,
                "time": now(),
                "version": 1,
                "mail": bool(SMTP_USER and SMTP_PASS),
            },
        )

    def send_code(self):
        b = self.body()
        email = norm_email(b.get("email"))
        purpose = b.get("purpose") or "register"
        if purpose not in ("register", "reset"):
            raise ApiError(400, "bad_purpose", "参数不正确")
        c = db()
        exists = c.execute("SELECT 1 FROM users WHERE email=?", (email,)).fetchone()
        if purpose == "register" and exists:
            raise ApiError(409, "email_taken", "该邮箱已注册，请直接登录")
        if purpose == "reset" and not exists:
            raise ApiError(404, "no_user", "该邮箱尚未注册")
        row = c.execute(
            "SELECT sent FROM codes WHERE email=? AND purpose=?", (email, purpose)
        ).fetchone()
        if row and now() - row["sent"] < CODE_GAP:
            raise ApiError(
                429, "too_fast", f"请在 {CODE_GAP - (now() - row['sent'])} 秒后重试"
            )
        code = f"{secrets.randbelow(1000000):06d}"
        subject, html = code_mail(code, purpose)
        send_mail(email, f"喵记{subject}", html)
        c.execute(
            "INSERT OR REPLACE INTO codes VALUES(?,?,?,?,0)",
            (email, purpose, sha(email + purpose + code), now()),
        )
        c.commit()
        self.reply(200, {"ok": True, "cooldown": CODE_GAP})

    def register(self):
        b = self.body()
        email = norm_email(b.get("email"))
        pw = need_pw(b.get("password"))
        nick = (b.get("nickname") or "").strip()[:20] or email.split("@")[0][:20]
        c = db()
        if c.execute("SELECT 1 FROM users WHERE email=?", (email,)).fetchone():
            raise ApiError(409, "email_taken", "该邮箱已注册，请直接登录")
        take_code(email, "register", b.get("code"))
        cur = c.execute(
            "INSERT INTO users(email,pw,nickname,created) VALUES(?,?,?,?)",
            (email, hash_pw(pw), nick, now()),
        )
        uid = cur.lastrowid
        tok = issue_token(uid, b.get("device") or "")
        c.commit()
        u = c.execute("SELECT * FROM users WHERE id=?", (uid,)).fetchone()
        self.reply(200, {"ok": True, "token": tok, "user": user_json(u)})

    def login(self):
        b = self.body()
        email = norm_email(b.get("email"))
        c = db()
        pw = b.get("password") or ""
        cutoff = now() - LOGIN_WINDOW
        with _fail_lock:
            recent = [t for t in _login_fails.get(email, []) if t > cutoff]
            _login_fails[email] = recent
        if len(recent) >= LOGIN_MAX_FAILS:
            raise ApiError(
                429,
                "too_many_attempts",
                "密码错误次数过多，请 15 分钟后再试，或找回密码",
            )
        u = c.execute("SELECT * FROM users WHERE email=?", (email,)).fetchone()
        if not u:
            time.sleep(0.4)
            raise ApiError(404, "no_user", "这个邮箱还没有注册，请检查是否输错")
        # 首尾多打的空格不算错：先按原样校验，不通过再去掉首尾空格校验一次
        if not (
            check_pw(pw, u["pw"])
            or (pw != pw.strip() and check_pw(pw.strip(), u["pw"]))
        ):
            with _fail_lock:
                _login_fails.setdefault(email, []).append(now())
            time.sleep(0.4)
            raise ApiError(401, "wrong_password", "密码不正确")
        with _fail_lock:
            _login_fails.pop(email, None)
        ban = admin.ban_of(c, u["id"])
        if ban:
            raise ApiError(403, "banned", admin.ban_message(ban))
        tok = issue_token(u["id"], b.get("device") or "")
        c.commit()
        self.reply(200, {"ok": True, "token": tok, "user": user_json(u)})

    def reset(self):
        b = self.body()
        email = norm_email(b.get("email"))
        pw = need_pw(b.get("password"))
        c = db()
        u = c.execute("SELECT id FROM users WHERE email=?", (email,)).fetchone()
        if not u:
            raise ApiError(404, "no_user", "该邮箱尚未注册")
        take_code(email, "reset", b.get("code"))
        c.execute("UPDATE users SET pw=? WHERE id=?", (hash_pw(pw), u["id"]))
        c.execute("DELETE FROM tokens WHERE uid=?", (u["id"],))
        c.commit()
        self.reply(200, {"ok": True})

    def me(self):
        self.reply(200, {"ok": True, "user": user_json(self.auth())})

    def logout(self):
        h = self.headers.get("Authorization", "")
        if h.startswith("Bearer "):
            db().execute("DELETE FROM tokens WHERE hash=?", (sha(h[7:].strip()),))
            db().commit()
        self.reply(200, {"ok": True})

    def profile(self):
        u = self.auth()
        b = self.body()
        nick = (b.get("nickname") if "nickname" in b else u["nickname"]) or ""
        nick = nick.strip()
        if not 1 <= len(nick) <= 20:
            raise ApiError(400, "bad_nickname", "昵称长度需为 1 到 20 个字符")
        bio = ((b.get("bio") if "bio" in b else u["bio"]) or "").strip()[:60]
        c = db()
        c.execute("UPDATE users SET nickname=?, bio=? WHERE id=?", (nick, bio, u["id"]))
        c.commit()
        self.reply(
            200,
            {
                "ok": True,
                "user": user_json(
                    c.execute("SELECT * FROM users WHERE id=?", (u["id"],)).fetchone()
                ),
            },
        )

    def password(self):
        u = self.auth()
        b = self.body()
        if not check_pw(b.get("old") or "", u["pw"]):
            raise ApiError(400, "bad_old", "原密码不正确")
        pw = need_pw(b.get("password"))
        c = db()
        c.execute("UPDATE users SET pw=? WHERE id=?", (hash_pw(pw), u["id"]))
        c.commit()
        self.reply(200, {"ok": True})

    def upload_avatar(self):
        u = self.auth()
        b = self.body()
        try:
            raw = base64.b64decode(b.get("image") or "", validate=True)
        except Exception:
            raise ApiError(400, "bad_image", "图片格式不正确")
        if not (
            raw[:3] == b"\xff\xd8\xff"
            or raw[:8] == b"\x89PNG\r\n\x1a\n"
            or raw[8:12] == b"WEBP"
        ):
            raise ApiError(400, "bad_image", "仅支持 JPG、PNG、WebP 图片")
        if len(raw) > 2 * 1024 * 1024:
            raise ApiError(413, "too_large", "头像不能超过 2 MB")
        with open(os.path.join(DATA, "avatars", f"{u['id']}.img"), "wb") as f:
            f.write(raw)
        c = db()
        c.execute("UPDATE users SET avatar_ver=avatar_ver+1 WHERE id=?", (u["id"],))
        c.commit()
        self.reply(
            200,
            {
                "ok": True,
                "user": user_json(
                    c.execute("SELECT * FROM users WHERE id=?", (u["id"],)).fetchone()
                ),
            },
        )

    def avatar(self, uid):
        if not uid.isdigit():
            raise ApiError(404, "not_found", "头像不存在")
        p = os.path.join(DATA, "avatars", f"{uid}.img")
        if not os.path.exists(p):
            raise ApiError(404, "not_found", "头像不存在")
        with open(p, "rb") as f:
            raw = f.read()
        ctype = (
            "image/png"
            if raw[:4] == b"\x89PNG"
            else "image/webp" if raw[8:12] == b"WEBP" else "image/jpeg"
        )
        self.reply(200, raw=raw, ctype=ctype)

    def upload_file(self):
        u = self.auth()
        b = self.body()
        name = b.get("name") or ""
        if not re.fullmatch(r"[A-Za-z0-9_\-]{8,64}\.(jpg|png|webp|m4a)", name):
            raise ApiError(400, "bad_name", "文件名不正确")
        try:
            raw = base64.b64decode(b.get("data") or "", validate=True)
        except Exception:
            raise ApiError(400, "bad_file", "文件格式不正确")
        d = os.path.join(DATA, "files", str(u["id"]))
        os.makedirs(d, exist_ok=True)
        with open(os.path.join(d, name), "wb") as f:
            f.write(raw)
        self.reply(200, {"ok": True})

    def file(self, rest):
        u = self.auth()
        if not re.fullmatch(r"[A-Za-z0-9_\-]{8,64}\.(jpg|png|webp|m4a)", rest):
            raise ApiError(404, "not_found", "文件不存在")
        p = os.path.join(DATA, "files", str(u["id"]), rest)
        if not os.path.exists(p):
            raise ApiError(404, "not_found", "文件不存在")
        with open(p, "rb") as f:
            self.reply(
                200,
                raw=f.read(),
                ctype="application/octet-stream",
                cache="private, max-age=300",
            )

    def sync(self):
        u = self.auth()
        b = self.body()
        since = int(b.get("since") or 0)
        c = db()
        applied = 0
        changes = b.get("changes") or []
        with c:
            if changes:
                c.execute("BEGIN IMMEDIATE")
            for ch in changes:
                kind = ch.get("kind")
                iid = str(ch.get("id") or "")[:64]
                if kind not in ("note", "folder", "todo") or not iid:
                    continue
                upd = int(ch.get("updated") or 0)
                row = c.execute(
                    "SELECT updated FROM items WHERE uid=? AND kind=? AND id=?",
                    (u["id"], kind, iid),
                ).fetchone()
                if row and row["updated"] >= upd:
                    continue
                data = ch.get("data") or {}
                deleted = bool(ch.get("deleted"))
                c.execute(
                    "INSERT OR REPLACE INTO items VALUES(?,?,?,?,?,?,?)",
                    (
                        u["id"],
                        kind,
                        iid,
                        json.dumps(data, ensure_ascii=False),
                        upd,
                        int(deleted),
                        next_seq(u["id"]),
                    ),
                )
                applied += 1
        if b.get("pushOnly") is True:
            return self.reply(200, {"ok": True, "applied": applied})
        rows = c.execute(
            "SELECT * FROM items WHERE uid=? AND seq>? ORDER BY seq LIMIT 2000",
            (u["id"], since),
        ).fetchall()
        out = [
            {
                "kind": r["kind"],
                "id": r["id"],
                "updated": r["updated"],
                "deleted": bool(r["deleted"]),
                "data": json.loads(r["data"]),
            }
            for r in rows
        ]
        cursor = rows[-1]["seq"] if rows else since
        total = c.execute("SELECT seq FROM counters WHERE uid=?", (u["id"],)).fetchone()
        more = bool(total and total[0] > cursor)
        self.reply(
            200,
            {
                "ok": True,
                "applied": applied,
                "changes": out,
                "cursor": cursor,
                "more": more,
            },
        )

    def delete_account(self):
        u = self.auth()
        b = self.body()
        if not check_pw(b.get("password") or "", u["pw"]):
            raise ApiError(400, "bad_password", "密码不正确")
        delete_user(u["id"])
        db().commit()
        self.reply(200, {"ok": True})

    # 客户端上传崩溃记录或运行日志，按日期分目录保存；同一来源每分钟最多 6 次
    def upload_log(self):
        ip = self.headers.get("X-Real-IP") or self.client_address[0]
        t = now()
        hits = [x for x in _log_hits.get(ip, []) if t - x < 60]
        if len(hits) >= 6:
            raise ApiError(429, "too_fast", "上传过于频繁，请稍后再试")
        if len(_log_hits) > 2000:
            _log_hits.clear()
        _log_hits[ip] = hits + [t]
        b = self.body()
        kind = b.get("kind") if b.get("kind") in ("crash", "run") else "run"
        text = str(b.get("text") or "")
        if not text.strip():
            raise ApiError(400, "empty", "日志为空")
        if len(text) > 500_000:
            text = text[-500_000:]
        device = re.sub(r"[^A-Za-z0-9_\-]+", "_", str(b.get("device") or "unknown"))[
            :40
        ]
        day = time.strftime("%Y-%m-%d", time.localtime(t))
        d = os.path.join(LOG_DIR, day)
        os.makedirs(d, exist_ok=True)
        name = f"{time.strftime('%H%M%S', time.localtime(t))}-{'崩溃记录' if kind == 'crash' else '运行日志'}-{device}-{secrets.token_hex(2)}.txt"
        head = (
            f"类型：{'崩溃记录' if kind == 'crash' else '运行日志'}\n"
            f"时间：{time.strftime('%Y-%m-%d %H:%M:%S', time.localtime(t))}\n"
            f"版本：{str(b.get('version') or '')[:40]}\n"
            f"设备：{str(b.get('device') or '')[:60]}\n"
            f"系统：Android {str(b.get('android') or '')[:40]}\n"
            f"账号：{str(b.get('user') or '未登录')[:120]}\n"
            f"来源：{ip}\n" + "-" * 40 + "\n"
        )
        with open(os.path.join(d, name), "w", encoding="utf-8") as f:
            f.write(head + text)
        self.reply(200, {"ok": True, "file": f"{day}/{name}"})

    @staticmethod
    def report_mail(subject, html):
        send_mail(REPORT_TO or SMTP_USER, subject, html)

    def share_create(self):
        u = self.auth()
        self.reply(200, {"ok": True, "share": share.create(db(), u["id"], self.body())})

    def share_content(self):
        u = self.auth()
        n = share.push_content(db(), u["id"], self.body())
        self.reply(200, {"ok": True, "updated": n})

    def share_list(self):
        u = self.auth()
        self.reply(200, {"ok": True, "shares": share.list_mine(db(), u["id"])})

    def share_settings(self):
        u = self.auth()
        self.reply(
            200, {"ok": True, "shares": share.settings(db(), u["id"], self.body())}
        )

    def share_revoke(self):
        u = self.auth()
        self.reply(
            200, {"ok": True, "revoked": share.revoke(db(), u["id"], self.body())}
        )

    def stats(self):
        u = self.auth()
        c = db()
        n = c.execute(
            "SELECT COUNT(*) FROM items WHERE uid=? AND kind='note' AND deleted=0",
            (u["id"],),
        ).fetchone()[0]
        self.reply(200, {"ok": True, "notes": n})


ROUTES = {
    ("GET", "/ping"): Handler.ping,
    ("POST", "/code"): Handler.send_code,
    ("POST", "/register"): Handler.register,
    ("POST", "/login"): Handler.login,
    ("POST", "/reset"): Handler.reset,
    ("GET", "/me"): Handler.me,
    ("POST", "/logout"): Handler.logout,
    ("POST", "/profile"): Handler.profile,
    ("POST", "/password"): Handler.password,
    ("POST", "/avatar"): Handler.upload_avatar,
    ("POST", "/upload"): Handler.upload_file,
    ("POST", "/sync"): Handler.sync,
    ("POST", "/delete"): Handler.delete_account,
    ("GET", "/stats"): Handler.stats,
    ("POST", "/log"): Handler.upload_log,
    ("POST", "/share"): Handler.share_create,
    ("POST", "/share/content"): Handler.share_content,
    ("GET", "/shares"): Handler.share_list,
    ("POST", "/share/settings"): Handler.share_settings,
    ("POST", "/share/revoke"): Handler.share_revoke,
}

ADMIN_CTX = {
    "db": db,
    "data": DATA,
    "check_pw": check_pw,
    "delete_user": delete_user,
}

FEED_CTX = {
    "db": db,
    "data": DATA,
    "auth": Handler.auth,
    "viewer": Handler.viewer,
}

if __name__ == "__main__":
    init_db()
    ThreadingHTTPServer.daemon_threads = True
    ThreadingHTTPServer((HOST, PORT), Handler).serve_forever()
