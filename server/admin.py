"""喵记管理后台接口（/api/admin/*）：管理员登录、用户、封禁、分享、举报、同步数据与操作记录。

管理员账号来自环境变量 MJ_ADMIN_USER 与 MJ_ADMIN_PW_HASH（与用户密码相同的 scrypt 格式），不写进仓库。
会话是带签名的 HttpOnly Cookie，仅在 /api/admin 路径下发送；写操作另需 X-Admin 请求头，挡住跨站提交。
"""

import base64
import hashlib
import hmac
import json
import os
import re
import secrets
import threading
import time
from urllib.parse import parse_qs, urlsplit

import feed

ADMIN_USER = os.environ.get("MJ_ADMIN_USER", "")
ADMIN_PW_HASH = os.environ.get("MJ_ADMIN_PW_HASH", "")
SESSION_TTL = 12 * 3600
COOKIE = "mja"
LOGIN_WINDOW = 15 * 60
LOGIN_MAX_FAILS = 5
PAGE_SIZE = 30
BAN_DAYS = (1, 7, 30, 0)  # 0 表示永久
ITEM_KINDS = ("note", "folder", "todo")
REPORT_ACTIONS = ("dismiss", "revoke", "revoke_ban")
FEED_REPORT_ACTIONS = ("dismiss", "remove")
FEED_KIND_LABEL = {"post": "日记", "comment": "评论", "user": "用户"}

_fails = {}
_fail_lock = threading.Lock()
_secret = None


class AdminError(Exception):
    def __init__(self, status, code, msg):
        super().__init__(msg)
        self.status, self.code, self.msg = status, code, msg


def init(c):
    c.executescript("""
        CREATE TABLE IF NOT EXISTS bans(
            uid INTEGER PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
            until INTEGER NOT NULL,
            reason TEXT NOT NULL DEFAULT '',
            created INTEGER NOT NULL);
        CREATE TABLE IF NOT EXISTS report_actions(
            report_id INTEGER PRIMARY KEY,
            action TEXT NOT NULL,
            handled INTEGER NOT NULL);
        CREATE TABLE IF NOT EXISTS admin_log(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            created INTEGER NOT NULL,
            action TEXT NOT NULL,
            target TEXT NOT NULL DEFAULT '',
            detail TEXT NOT NULL DEFAULT '',
            ip TEXT NOT NULL DEFAULT '');
        CREATE INDEX IF NOT EXISTS admin_log_created ON admin_log(created);
        """)


def now():
    return int(time.time())


# ---------- 封禁：其他模块据此拒绝登录、接口与分享访问 ----------


def ban_of(c, uid):
    """返回仍在生效的封禁行，过期的封禁视为无。"""
    row = c.execute("SELECT * FROM bans WHERE uid=?", (uid,)).fetchone()
    if row and (row["until"] == 0 or row["until"] > now()):
        return row
    return None


def ban_message(row):
    if row["until"] == 0:
        text = "账号已被永久封禁"
    else:
        text = "账号已被封禁至 " + time.strftime(
            "%Y-%m-%d %H:%M", time.localtime(row["until"])
        )
    return text + (f"，原因：{row['reason']}" if row["reason"] else "")


# ---------- 会话 ----------


def key(data_dir):
    global _secret
    if _secret is None:
        p = os.path.join(data_dir, "admin.key")
        if not os.path.exists(p):
            fd = os.open(p, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
            with os.fdopen(fd, "wb") as f:
                f.write(secrets.token_bytes(32))
        with open(p, "rb") as f:
            _secret = f.read()
    return _secret


def sign(data_dir, exp):
    # 把密码哈希的一段混进签名：改管理员密码后旧会话全部失效
    msg = f"{ADMIN_USER}|{exp}|{ADMIN_PW_HASH[-16:]}".encode()
    return hmac.new(key(data_dir), msg, hashlib.sha256).hexdigest()


def session_ok(h, data_dir):
    if not (ADMIN_USER and ADMIN_PW_HASH):
        return False
    for part in h.headers.get("Cookie", "").split(";"):
        k, _, v = part.strip().partition("=")
        if k != COOKIE:
            continue
        exp, _, mac = v.partition(".")
        if exp.isdigit() and int(exp) > now():
            return hmac.compare_digest(mac, sign(data_dir, int(exp)))
    return False


def client_ip(h):
    return h.headers.get("X-Real-IP") or h.client_address[0]


# ---------- 工具 ----------


def to_int(v, default=0, lo=None, hi=None):
    try:
        n = int(v)
    except (TypeError, ValueError):
        n = default
    if lo is not None:
        n = max(lo, n)
    if hi is not None:
        n = min(hi, n)
    return n


def need_uid(c, v):
    uid = to_int(v, -1)
    row = c.execute("SELECT * FROM users WHERE id=?", (uid,)).fetchone()
    if not row:
        raise AdminError(404, "no_user", "用户不存在")
    return row


def like(q):
    return "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"


def log(c, h, action, target="", detail=""):
    c.execute(
        "INSERT INTO admin_log(created, action, target, detail, ip) VALUES(?,?,?,?,?)",
        (now(), action, str(target)[:120], str(detail)[:500], client_ip(h)[:64]),
    )


def dir_size(path):
    total = 0
    for root, _, files in os.walk(path):
        for name in files:
            try:
                total += os.path.getsize(os.path.join(root, name))
            except OSError:
                pass
    return total


def user_row(c, data_dir, u, detail=False):
    ban = ban_of(c, u["id"])
    out = {
        "id": u["id"],
        "email": u["email"],
        "nickname": u["nickname"],
        "bio": u["bio"],
        "avatarVer": u["avatar_ver"],
        "hasAvatar": os.path.exists(
            os.path.join(data_dir, "avatars", f"{u['id']}.img")
        ),
        "created": u["created"],
        "ban": (
            {"until": ban["until"], "reason": ban["reason"], "created": ban["created"]}
            if ban
            else None
        ),
        "notes": c.execute(
            "SELECT COUNT(*) FROM items WHERE uid=? AND kind='note' AND deleted=0",
            (u["id"],),
        ).fetchone()[0],
        "shares": c.execute(
            "SELECT COUNT(*) FROM shares WHERE uid=?", (u["id"],)
        ).fetchone()[0],
    }
    if detail:
        out["devices"] = [
            {"device": r["device"] or "未知设备", "expires": r["expires"]}
            for r in c.execute(
                "SELECT device, expires FROM tokens WHERE uid=? AND expires>? ORDER BY expires DESC",
                (u["id"], now()),
            )
        ]
        out["items"] = {
            r["kind"]: {"live": r["live"], "deleted": r["dead"]}
            for r in c.execute(
                "SELECT kind, SUM(deleted=0) AS live, SUM(deleted=1) AS dead FROM items"
                " WHERE uid=? GROUP BY kind",
                (u["id"],),
            )
        }
        out["storage"] = dir_size(os.path.join(data_dir, "files", str(u["id"])))
        out["reports"] = c.execute(
            "SELECT COUNT(*) FROM share_reports r JOIN shares s ON s.id=r.share_id WHERE s.uid=?",
            (u["id"],),
        ).fetchone()[0]
    return out


def item_title(kind, data):
    try:
        d = json.loads(data)
    except ValueError:
        return ""
    if kind == "note":
        title = str(d.get("title") or "").strip()
        if title:
            return title[:80]
        body = re.sub(r"\s+", " ", str(d.get("body") or "")).strip()
        return body[:80]
    return str(d.get("name" if kind == "folder" else "text") or "").strip()[:80]


def bump_seq(c, uid):
    c.execute(
        "INSERT INTO counters VALUES(?,1) ON CONFLICT(uid) DO UPDATE SET seq=seq+1",
        (uid,),
    )
    return c.execute("SELECT seq FROM counters WHERE uid=?", (uid,)).fetchone()[0]


# ---------- 路由 ----------


def handle(h, method, path, ctx):
    """path 为 /admin 之后的部分。ctx 提供 db、data、check_pw、hash_pw、share 模块与删除账号。"""
    c = ctx["db"]()
    if (method, path) == ("POST", "/login"):
        return login(h, c, ctx)
    if (method, path) == ("POST", "/logout"):
        return h.reply(
            200,
            {"ok": True},
            headers={
                "Set-Cookie": f"{COOKIE}=; Path=/api/admin; Max-Age=0; HttpOnly; Secure; SameSite=Strict"
            },
        )
    if not session_ok(h, ctx["data"]):
        raise AdminError(401, "admin_login", "请先登录管理后台")
    if method == "POST" and h.headers.get("X-Admin") != "1":
        raise AdminError(403, "csrf", "请求来源不正确")
    fn = ROUTES.get((method, path))
    if fn is None:
        raise AdminError(404, "not_found", "接口不存在")
    q = {k: v[0] for k, v in parse_qs(urlsplit(h.path).query).items()}
    b = h.body() if method == "POST" else {}
    if not isinstance(b, dict):
        raise AdminError(400, "bad_json", "请求格式不正确")
    try:
        result = fn(h, c, ctx, q, b)
    except Replied:
        return None
    return h.reply(200, dict({"ok": True}, **result))


def login(h, c, ctx):
    if not (ADMIN_USER and ADMIN_PW_HASH):
        raise AdminError(503, "admin_off", "管理后台未配置账号")
    ip = client_ip(h)
    t = now()
    with _fail_lock:
        if len(_fails) > 2000:
            _fails.clear()
        recent = [x for x in _fails.get(ip, []) if t - x < LOGIN_WINDOW]
        _fails[ip] = recent
    if len(recent) >= LOGIN_MAX_FAILS:
        raise AdminError(429, "too_many", "尝试次数过多，请 15 分钟后再试")
    b = h.body()
    user = str(b.get("username") or "")
    pw = str(b.get("password") or "")
    ok = hmac.compare_digest(user.encode(), ADMIN_USER.encode()) and ctx["check_pw"](
        pw, ADMIN_PW_HASH
    )
    if not ok:
        with _fail_lock:
            _fails.setdefault(ip, []).append(t)
        time.sleep(0.4)
        log(c, h, "登录失败", user[:40])
        c.commit()
        raise AdminError(401, "bad_login", "账号或密码不正确")
    with _fail_lock:
        _fails.pop(ip, None)
    exp = t + SESSION_TTL
    log(c, h, "登录")
    c.commit()
    cookie = (
        f"{COOKIE}={exp}.{sign(ctx['data'], exp)}; Path=/api/admin; Max-Age={SESSION_TTL};"
        " HttpOnly; Secure; SameSite=Strict"
    )
    h.reply(
        200,
        {"ok": True, "user": ADMIN_USER, "expires": exp},
        headers={"Set-Cookie": cookie},
    )


def me(h, c, ctx, q, b):
    return {"user": ADMIN_USER}


def stats(h, c, ctx, q, b):
    t = now()
    one = lambda sql, *a: c.execute(sql, a).fetchone()[0]  # noqa: E731
    days = []
    for i in range(13, -1, -1):
        start = time.mktime(time.localtime(t - i * 86400)[:3] + (0, 0, 0, 0, 0, -1))
        days.append(
            {
                "day": time.strftime("%m-%d", time.localtime(start)),
                "users": one(
                    "SELECT COUNT(*) FROM users WHERE created>=? AND created<?",
                    int(start),
                    int(start) + 86400,
                ),
            }
        )
    return {
        "users": one("SELECT COUNT(*) FROM users"),
        "newUsers7d": one("SELECT COUNT(*) FROM users WHERE created>?", t - 7 * 86400),
        "banned": one("SELECT COUNT(*) FROM bans WHERE until=0 OR until>?", t),
        "online": one("SELECT COUNT(DISTINCT uid) FROM tokens WHERE expires>?", t),
        "notes": one("SELECT COUNT(*) FROM items WHERE kind='note' AND deleted=0"),
        "todos": one("SELECT COUNT(*) FROM items WHERE kind='todo' AND deleted=0"),
        "shares": one("SELECT COUNT(*) FROM shares"),
        "activeShares": one(
            "SELECT COUNT(*) FROM shares WHERE gone=0 AND (expires=0 OR expires>?)", t
        ),
        "pendingReports": one(
            "SELECT COUNT(*) FROM share_reports r LEFT JOIN report_actions a ON a.report_id=r.id"
            " WHERE a.report_id IS NULL"
        )
        + one("SELECT COUNT(*) FROM feed_reports WHERE handled=0"),
        "storage": dir_size(os.path.join(ctx["data"], "files"))
        + dir_size(os.path.join(ctx["data"], "avatars")),
        "signups": days,
    }


def users(h, c, ctx, q, b):
    where, args = ["1=1"], []
    text = (q.get("q") or "").strip()[:80]
    if text:
        where.append(
            "(u.email LIKE ? ESCAPE '\\' OR u.nickname LIKE ? ESCAPE '\\' OR CAST(u.id AS TEXT)=?)"
        )
        args += [like(text), like(text), text]
    if q.get("filter") == "banned":
        where.append(
            "EXISTS(SELECT 1 FROM bans b WHERE b.uid=u.id AND (b.until=0 OR b.until>?))"
        )
        args.append(now())
    page = to_int(q.get("page"), 0, 0)
    sql = " AND ".join(where)
    total = c.execute(f"SELECT COUNT(*) FROM users u WHERE {sql}", args).fetchone()[0]
    rows = c.execute(
        f"SELECT u.* FROM users u WHERE {sql} ORDER BY u.id DESC LIMIT ? OFFSET ?",
        args + [PAGE_SIZE, page * PAGE_SIZE],
    ).fetchall()
    return {
        "total": total,
        "page": page,
        "pageSize": PAGE_SIZE,
        "users": [user_row(c, ctx["data"], u) for u in rows],
    }


def user_detail(h, c, ctx, q, b):
    return {"user": user_row(c, ctx["data"], need_uid(c, q.get("id")), detail=True)}


def user_update(h, c, ctx, q, b):
    u = need_uid(c, b.get("id"))
    nick = str(b.get("nickname", u["nickname"]) or "").strip()
    if not 1 <= len(nick) <= 20:
        raise AdminError(400, "bad_nickname", "昵称长度需为 1 到 20 个字符")
    bio = str(b.get("bio", u["bio"]) or "").strip()
    if len(bio) > 60:
        raise AdminError(400, "bad_bio", "签名最多 60 个字符")
    c.execute("UPDATE users SET nickname=?, bio=? WHERE id=?", (nick, bio, u["id"]))
    changes = []
    if nick != u["nickname"]:
        changes.append(f"昵称：{u['nickname']} → {nick}")
    if bio != u["bio"]:
        changes.append("签名已修改")
    log(c, h, "修改资料", f"用户 {u['id']}", "；".join(changes) or "无变化")
    c.commit()
    return {"user": user_row(c, ctx["data"], need_uid(c, u["id"]), detail=True)}


def user_avatar(h, c, ctx, q, b):
    u = need_uid(c, b.get("id"))
    p = os.path.join(ctx["data"], "avatars", f"{u['id']}.img")
    if b.get("remove"):
        if os.path.exists(p):
            os.remove(p)
        c.execute("UPDATE users SET avatar_ver=0 WHERE id=?", (u["id"],))
        log(c, h, "移除头像", f"用户 {u['id']}")
    else:
        try:
            raw = base64.b64decode(str(b.get("image") or ""), validate=True)
        except ValueError:
            raise AdminError(400, "bad_image", "图片格式不正确")
        if not (
            raw[:3] == b"\xff\xd8\xff"
            or raw[:8] == b"\x89PNG\r\n\x1a\n"
            or raw[8:12] == b"WEBP"
        ):
            raise AdminError(400, "bad_image", "仅支持 JPG、PNG、WebP 图片")
        if len(raw) > 2 * 1024 * 1024:
            raise AdminError(413, "too_large", "头像不能超过 2 MB")
        with open(p, "wb") as f:
            f.write(raw)
        c.execute("UPDATE users SET avatar_ver=avatar_ver+1 WHERE id=?", (u["id"],))
        log(c, h, "更换头像", f"用户 {u['id']}")
    c.commit()
    return {"user": user_row(c, ctx["data"], need_uid(c, u["id"]), detail=True)}


def avatar_image(h, c, ctx, q, b):
    u = need_uid(c, q.get("id"))
    p = os.path.join(ctx["data"], "avatars", f"{u['id']}.img")
    if not os.path.exists(p):
        raise AdminError(404, "not_found", "没有头像")
    with open(p, "rb") as f:
        raw = f.read()
    ctype = (
        "image/png"
        if raw[:4] == b"\x89PNG"
        else "image/webp" if raw[8:12] == b"WEBP" else "image/jpeg"
    )
    h.reply(200, raw=raw, ctype=ctype, cache="private, max-age=60")
    raise Replied()


def apply_ban(c, h, uid, days, reason):
    if days not in BAN_DAYS:
        raise AdminError(400, "bad_days", "封禁时长不正确")
    until = 0 if days == 0 else now() + days * 86400
    c.execute(
        "INSERT INTO bans(uid, until, reason, created) VALUES(?,?,?,?)"
        " ON CONFLICT(uid) DO UPDATE SET until=excluded.until, reason=excluded.reason,"
        " created=excluded.created",
        (uid, until, reason, now()),
    )
    log(
        c,
        h,
        "封禁",
        f"用户 {uid}",
        ("永久" if days == 0 else f"{days} 天") + (f"，{reason}" if reason else ""),
    )


def user_ban(h, c, ctx, q, b):
    u = need_uid(c, b.get("id"))
    reason = str(b.get("reason") or "").strip()[:100]
    apply_ban(c, h, u["id"], to_int(b.get("days"), -1), reason)
    c.commit()
    return {"user": user_row(c, ctx["data"], u, detail=True)}


def user_unban(h, c, ctx, q, b):
    u = need_uid(c, b.get("id"))
    c.execute("DELETE FROM bans WHERE uid=?", (u["id"],))
    log(c, h, "解除封禁", f"用户 {u['id']}")
    c.commit()
    return {"user": user_row(c, ctx["data"], u, detail=True)}


def user_logout(h, c, ctx, q, b):
    u = need_uid(c, b.get("id"))
    n = c.execute("DELETE FROM tokens WHERE uid=?", (u["id"],)).rowcount
    log(c, h, "强制下线", f"用户 {u['id']}", f"{n} 台设备")
    c.commit()
    return {"user": user_row(c, ctx["data"], u, detail=True), "devices": n}


def user_delete(h, c, ctx, q, b):
    u = need_uid(c, b.get("id"))
    if str(b.get("confirm") or "").strip().lower() != u["email"].lower():
        raise AdminError(400, "confirm", "请输入该用户的邮箱以确认删除")
    ctx["delete_user"](u["id"])
    log(c, h, "删除账号", f"用户 {u['id']}", u["email"])
    c.commit()
    return {}


def share_row(r):
    t = now()
    state = (
        "gone"
        if r["gone"]
        else "expired" if r["expires"] and r["expires"] < t else "ok"
    )
    return {
        "id": r["id"],
        "uid": r["uid"],
        "nickname": r["nickname"],
        "email": r["email"],
        "noteId": r["note_id"],
        "kind": r["kind"],
        "title": r["title"] or "无标题",
        "locked": bool(r["pw"]),
        "expires": r["expires"],
        "created": r["created"],
        "updated": r["updated"],
        "views": r["views"],
        "state": state,
        "reports": r["reports"],
        "url": ("/s/" if r["kind"] == "page" else "/r/") + r["id"],
    }


SHARE_SELECT = (
    "SELECT s.*, u.nickname, u.email,"
    " (SELECT COUNT(*) FROM share_reports r WHERE r.share_id=s.id) AS reports"
    " FROM shares s JOIN users u ON u.id=s.uid"
)


def shares(h, c, ctx, q, b):
    where, args = ["1=1"], []
    text = (q.get("q") or "").strip()[:80]
    if text:
        where.append(
            "(s.title LIKE ? ESCAPE '\\' OR s.id=? OR u.email LIKE ? ESCAPE '\\')"
        )
        args += [like(text), text, like(text)]
    if q.get("uid"):
        where.append("s.uid=?")
        args.append(to_int(q.get("uid")))
    if q.get("filter") == "reported":
        where.append("EXISTS(SELECT 1 FROM share_reports r WHERE r.share_id=s.id)")
    page = to_int(q.get("page"), 0, 0)
    sql = " AND ".join(where)
    total = c.execute(
        f"SELECT COUNT(*) FROM shares s JOIN users u ON u.id=s.uid WHERE {sql}", args
    ).fetchone()[0]
    rows = c.execute(
        f"{SHARE_SELECT} WHERE {sql} ORDER BY s.updated DESC LIMIT ? OFFSET ?",
        args + [PAGE_SIZE, page * PAGE_SIZE],
    ).fetchall()
    return {
        "total": total,
        "page": page,
        "pageSize": PAGE_SIZE,
        "shares": [share_row(r) for r in rows],
    }


def share_detail(h, c, ctx, q, b):
    r = c.execute(
        f"{SHARE_SELECT} WHERE s.id=?", (str(q.get("id") or "")[:20],)
    ).fetchone()
    if not r:
        raise AdminError(404, "no_share", "分享不存在或已撤销")
    out = share_row(r)
    out["body"] = r["body"]
    return {"share": out}


def share_revoke(h, c, ctx, q, b):
    ids = [str(x)[:20] for x in (b.get("ids") or [])][:200]
    if not ids:
        raise AdminError(400, "bad_ids", "请选择要撤销的分享")
    marks = ",".join("?" * len(ids))
    n = c.execute(f"DELETE FROM shares WHERE id IN ({marks})", ids).rowcount
    log(c, h, "撤销分享", ",".join(ids)[:120], f"{n} 条")
    c.commit()
    return {"revoked": n}


def reports(h, c, ctx, q, b):
    handled = q.get("status") == "handled"
    page = to_int(q.get("page"), 0, 0)
    cond = "a.report_id IS NOT NULL" if handled else "a.report_id IS NULL"
    total = c.execute(
        "SELECT COUNT(*) FROM share_reports r LEFT JOIN report_actions a ON a.report_id=r.id"
        f" WHERE {cond}"
    ).fetchone()[0]
    rows = c.execute(
        "SELECT r.*, a.action, a.handled, s.title, s.uid, s.kind, u.nickname, u.email"
        " FROM share_reports r LEFT JOIN report_actions a ON a.report_id=r.id"
        " LEFT JOIN shares s ON s.id=r.share_id LEFT JOIN users u ON u.id=s.uid"
        f" WHERE {cond} ORDER BY r.id DESC LIMIT ? OFFSET ?",
        (PAGE_SIZE, page * PAGE_SIZE),
    ).fetchall()
    return {
        "total": total,
        "page": page,
        "pageSize": PAGE_SIZE,
        "reports": [
            {
                "id": r["id"],
                "shareId": r["share_id"],
                "reason": r["reason"],
                "detail": r["detail"],
                "created": r["created"],
                "action": r["action"],
                "handled": r["handled"],
                "title": r["title"],
                "uid": r["uid"],
                "nickname": r["nickname"],
                "email": r["email"],
                "exists": r["title"] is not None,
                "url": (
                    "/s/" + r["share_id"]
                    if r["kind"] == "page"
                    else "/r/" + r["share_id"]
                ),
            }
            for r in rows
        ],
    }


def report_handle(h, c, ctx, q, b):
    ids = [to_int(x, -1) for x in (b.get("ids") or [])][:200]
    action = b.get("action")
    if not ids or action not in REPORT_ACTIONS:
        raise AdminError(400, "bad_action", "处理方式不正确")
    marks = ",".join("?" * len(ids))
    rows = c.execute(
        f"SELECT r.id, r.share_id, s.uid FROM share_reports r LEFT JOIN shares s ON s.id=r.share_id"
        f" WHERE r.id IN ({marks})",
        ids,
    ).fetchall()
    if not rows:
        raise AdminError(404, "no_report", "举报不存在")
    share_ids = sorted({r["share_id"] for r in rows})
    if action in ("revoke", "revoke_ban"):
        smarks = ",".join("?" * len(share_ids))
        c.execute(f"DELETE FROM shares WHERE id IN ({smarks})", share_ids)
    if action == "revoke_ban":
        for uid in sorted({r["uid"] for r in rows if r["uid"]}):
            apply_ban(
                c,
                h,
                uid,
                to_int(b.get("days"), -1),
                str(b.get("reason") or "分享内容被举报")[:100],
            )
    # 同一条分享的其他未处理举报一并标记
    smarks = ",".join("?" * len(share_ids))
    all_ids = [
        r[0]
        for r in c.execute(
            f"SELECT id FROM share_reports WHERE share_id IN ({smarks})", share_ids
        )
    ]
    for rid in all_ids:
        c.execute(
            "INSERT OR IGNORE INTO report_actions(report_id, action, handled) VALUES(?,?,?)",
            (rid, action, now()),
        )
    label = {
        "dismiss": "忽略举报",
        "revoke": "举报：撤销分享",
        "revoke_ban": "举报：撤销并封禁",
    }[action]
    log(c, h, label, ",".join(share_ids)[:120], f"{len(all_ids)} 条举报")
    c.commit()
    return {"handled": len(all_ids)}


def items(h, c, ctx, q, b):
    where, args = ["1=1"], []
    if q.get("uid"):
        where.append("i.uid=?")
        args.append(to_int(q.get("uid")))
    if q.get("kind") in ITEM_KINDS:
        where.append("i.kind=?")
        args.append(q.get("kind"))
    if q.get("deleted") in ("0", "1"):
        where.append("i.deleted=?")
        args.append(int(q.get("deleted")))
    text = (q.get("q") or "").strip()[:80]
    if text:
        where.append("(i.data LIKE ? ESCAPE '\\' OR i.id=?)")
        args += [like(text), text]
    page = to_int(q.get("page"), 0, 0)
    sql = " AND ".join(where)
    total = c.execute(f"SELECT COUNT(*) FROM items i WHERE {sql}", args).fetchone()[0]
    rows = c.execute(
        "SELECT i.uid, i.kind, i.id, i.updated, i.deleted, i.data, LENGTH(i.data) AS size,"
        " u.nickname, u.email FROM items i JOIN users u ON u.id=i.uid"
        f" WHERE {sql} ORDER BY i.updated DESC LIMIT ? OFFSET ?",
        args + [PAGE_SIZE, page * PAGE_SIZE],
    ).fetchall()
    return {
        "total": total,
        "page": page,
        "pageSize": PAGE_SIZE,
        "items": [
            {
                "uid": r["uid"],
                "kind": r["kind"],
                "id": r["id"],
                "updated": r["updated"],
                "deleted": bool(r["deleted"]),
                "title": item_title(r["kind"], r["data"]),
                "size": r["size"],
                "nickname": r["nickname"],
                "email": r["email"],
            }
            for r in rows
        ],
    }


def need_item(c, b):
    r = c.execute(
        "SELECT * FROM items WHERE uid=? AND kind=? AND id=?",
        (to_int(b.get("uid")), str(b.get("kind") or ""), str(b.get("id") or "")[:64]),
    ).fetchone()
    if not r:
        raise AdminError(404, "no_item", "数据不存在")
    return r


def item_detail(h, c, ctx, q, b):
    r = need_item(c, q)
    return {
        "item": {
            "uid": r["uid"],
            "kind": r["kind"],
            "id": r["id"],
            "updated": r["updated"],
            "deleted": bool(r["deleted"]),
            "data": json.loads(r["data"]),
        }
    }


def item_state(h, c, ctx, q, b):
    """删除或恢复一条云端数据：更新时间取当前时刻并推进同步序号，各设备下次同步时随之删除或恢复。"""
    r = need_item(c, b)
    deleted = bool(b.get("deleted"))
    c.execute(
        "UPDATE items SET deleted=?, updated=?, seq=? WHERE uid=? AND kind=? AND id=?",
        (
            int(deleted),
            int(time.time() * 1000),
            bump_seq(c, r["uid"]),
            r["uid"],
            r["kind"],
            r["id"],
        ),
    )
    log(
        c,
        h,
        "删除云端数据" if deleted else "恢复云端数据",
        f"用户 {r['uid']} {r['kind']} {r['id']}",
    )
    c.commit()
    return item_detail(
        h, c, ctx, {"uid": r["uid"], "kind": r["kind"], "id": r["id"]}, {}
    )


# ---------- 喵见 ----------


def feed_counts(c, uid):
    one = lambda sql, *a: c.execute(sql, a).fetchone()[0]  # noqa: E731
    return {
        "posts": one("SELECT COUNT(*) FROM feed_posts WHERE uid=?", uid),
        "comments": one("SELECT COUNT(*) FROM feed_comments WHERE uid=?", uid),
        "followers": one("SELECT COUNT(*) FROM feed_follows WHERE target=?", uid),
        "following": one("SELECT COUNT(*) FROM feed_follows WHERE uid=?", uid),
        "likes": one("SELECT COALESCE(SUM(likes),0) FROM feed_posts WHERE uid=?", uid),
        "reports": one("SELECT COUNT(*) FROM feed_reports WHERE owner=? AND handled=0", uid),
    }


def feed_post_row(r):
    return {
        "id": r["id"],
        "title": r["title"],
        "excerpt": r["excerpt"],
        "topics": json.loads(r["topics"] or "[]"),
        "images": len(json.loads(r["images"] or "[]")),
        "created": r["created"],
        "updated": r["updated"],
        "likes": r["likes"],
        "favs": r["favs"],
        "comments": r["comments"],
    }


def feed_report_row(c, r):
    reporter = c.execute("SELECT nickname FROM users WHERE id=?", (r["reporter"],)).fetchone()
    owner = c.execute("SELECT nickname, email FROM users WHERE id=?", (r["owner"],)).fetchone()
    if r["kind"] == "post":
        exists = bool(c.execute("SELECT 1 FROM feed_posts WHERE id=?", (r["target"],)).fetchone())
    elif r["kind"] == "comment":
        exists = bool(c.execute("SELECT 1 FROM feed_comments WHERE id=?", (to_int(r["target"]),)).fetchone())
    else:
        exists = owner is not None
    return {
        "id": r["id"],
        "kind": r["kind"],
        "target": r["target"],
        "postId": r["post_id"],
        "uid": r["owner"],
        "nickname": owner["nickname"] if owner else "",
        "email": owner["email"] if owner else "",
        "reporter": r["reporter"],
        "reporterName": reporter["nickname"] if reporter else "",
        "reason": r["reason"],
        "detail": r["detail"],
        "snapshot": r["snapshot"],
        "created": r["created"],
        "handled": r["handled"],
        "action": r["action"],
        "exists": exists,
    }


def feed_users(h, c, ctx, q, b):
    where = [
        "(EXISTS(SELECT 1 FROM feed_posts p WHERE p.uid=u.id)"
        " OR EXISTS(SELECT 1 FROM feed_comments m WHERE m.uid=u.id)"
        " OR EXISTS(SELECT 1 FROM feed_reports r WHERE r.owner=u.id))"
    ]
    args = []
    text = (q.get("q") or "").strip()[:80]
    if text:
        where.append(
            "(u.email LIKE ? ESCAPE '\\' OR u.nickname LIKE ? ESCAPE '\\' OR CAST(u.id AS TEXT)=?)"
        )
        args += [like(text), like(text), text]
    if q.get("filter") == "reported":
        where.append("EXISTS(SELECT 1 FROM feed_reports r WHERE r.owner=u.id AND r.handled=0)")
    page = to_int(q.get("page"), 0, 0)
    sql = " AND ".join(where)
    total = c.execute(f"SELECT COUNT(*) FROM users u WHERE {sql}", args).fetchone()[0]
    rows = c.execute(
        f"SELECT u.*, (SELECT MAX(created) FROM feed_posts p WHERE p.uid=u.id) AS last"
        f" FROM users u WHERE {sql} ORDER BY last IS NULL, last DESC, u.id DESC LIMIT ? OFFSET ?",
        args + [PAGE_SIZE, page * PAGE_SIZE],
    ).fetchall()
    out = []
    for u in rows:
        row = user_row(c, ctx["data"], u)
        row["feed"] = feed_counts(c, u["id"])
        row["lastPost"] = u["last"] or 0
        out.append(row)
    pending = c.execute("SELECT COUNT(*) FROM feed_reports WHERE handled=0").fetchone()[0]
    return {"total": total, "page": page, "pageSize": PAGE_SIZE, "users": out, "pendingReports": pending}


def feed_user(h, c, ctx, q, b):
    u = need_uid(c, q.get("id"))
    row = user_row(c, ctx["data"], u)
    row["feed"] = feed_counts(c, u["id"])
    row["coverVer"] = feed.cover_ver(c, u["id"])
    posts = c.execute(
        "SELECT * FROM feed_posts WHERE uid=? ORDER BY created DESC LIMIT 200", (u["id"],)
    ).fetchall()
    reports = c.execute(
        "SELECT * FROM feed_reports WHERE owner=? ORDER BY handled, id DESC LIMIT 50", (u["id"],)
    ).fetchall()
    return {
        "user": row,
        "posts": [feed_post_row(p) for p in posts],
        "reports": [feed_report_row(c, r) for r in reports],
    }


def need_post(c, pid):
    r = c.execute("SELECT * FROM feed_posts WHERE id=?", (str(pid or ""),)).fetchone()
    if not r:
        raise AdminError(404, "no_post", "这篇日记已不在喵见")
    return r


def mark_feed_reports(c, kind, target, action):
    n = c.execute(
        "UPDATE feed_reports SET handled=?, action=? WHERE kind=? AND target=? AND handled=0",
        (now(), action, kind, str(target)),
    ).rowcount
    return n


def remove_feed_post(c, h, r, why):
    feed.drop_post(c, r["id"])
    mark_feed_reports(c, "post", r["id"], "remove")
    log(c, h, why, f"喵见日记 {r['id']}", (r["title"] or r["excerpt"] or "")[:80])


def feed_post_remove(h, c, ctx, q, b):
    r = need_post(c, b.get("id"))
    with feed._lock:
        remove_feed_post(c, h, r, "撤下喵见日记")
        c.commit()
    return {"removed": r["id"]}


def feed_reports(h, c, ctx, q, b):
    handled = q.get("status") == "handled"
    page = to_int(q.get("page"), 0, 0)
    cond = "handled>0" if handled else "handled=0"
    total = c.execute(f"SELECT COUNT(*) FROM feed_reports WHERE {cond}").fetchone()[0]
    rows = c.execute(
        f"SELECT * FROM feed_reports WHERE {cond} ORDER BY id DESC LIMIT ? OFFSET ?",
        (PAGE_SIZE, page * PAGE_SIZE),
    ).fetchall()
    return {
        "total": total,
        "page": page,
        "pageSize": PAGE_SIZE,
        "reports": [feed_report_row(c, r) for r in rows],
    }


def feed_report_handle(h, c, ctx, q, b):
    action = b.get("action")
    if action not in FEED_REPORT_ACTIONS:
        raise AdminError(400, "bad_action", "处理方式不正确")
    r = c.execute("SELECT * FROM feed_reports WHERE id=?", (to_int(b.get("id"), -1),)).fetchone()
    if not r:
        raise AdminError(404, "no_report", "举报不存在")
    if action == "remove" and r["kind"] == "user":
        raise AdminError(400, "bad_action", "用户举报请到用户页处理封禁")
    with feed._lock:
        if action == "remove" and r["kind"] == "post":
            p = c.execute("SELECT * FROM feed_posts WHERE id=?", (r["target"],)).fetchone()
            if p:
                feed.drop_post(c, p["id"])
        elif action == "remove" and r["kind"] == "comment":
            m = c.execute("SELECT * FROM feed_comments WHERE id=?", (to_int(r["target"]),)).fetchone()
            if m:
                feed.drop_comment(c, m)
        n = mark_feed_reports(c, r["kind"], r["target"], action)
        label = "喵见举报：忽略" if action == "dismiss" else "喵见举报：删除" + FEED_KIND_LABEL[r["kind"]]
        log(c, h, label, f"喵见{FEED_KIND_LABEL[r['kind']]} {r['target']}", f"{n} 条举报")
        c.commit()
    return {"handled": n}


# ---------- 喵见日记（瀑布流、详情与评论） ----------


def author_row(c, data_dir, uid):
    u = c.execute("SELECT * FROM users WHERE id=?", (uid,)).fetchone()
    if not u:
        return {"id": uid, "nickname": "已注销用户", "email": "", "avatarVer": 0, "hasAvatar": False, "ban": None}
    ban = ban_of(c, uid)
    return {
        "id": u["id"],
        "nickname": u["nickname"],
        "email": u["email"],
        "avatarVer": u["avatar_ver"],
        "hasAvatar": os.path.exists(os.path.join(data_dir, "avatars", f"{uid}.img")),
        "ban": {"until": ban["until"], "reason": ban["reason"], "created": ban["created"]} if ban else None,
    }


def feed_card(c, data_dir, r):
    images = json.loads(r["images"] or "[]")
    out = feed_post_row(r)
    out["uid"] = r["uid"]
    out["cover"] = images[0] if images else ""
    out["coverRatio"] = r["cover_ratio"]
    out["author"] = author_row(c, data_dir, r["uid"])
    out["commentsOn"] = not feed.comments_off(c, r["id"])
    out["pendingReports"] = c.execute(
        "SELECT COUNT(*) FROM feed_reports WHERE handled=0 AND (post_id=? AND kind IN ('post','comment'))",
        (r["id"],),
    ).fetchone()[0]
    return out


def feed_posts(h, c, ctx, q, b):
    where, args = ["1=1"], []
    text = (q.get("q") or "").strip()[:80]
    if text:
        where.append(
            "(p.title LIKE ? ESCAPE '\\' OR p.excerpt LIKE ? ESCAPE '\\'"
            " OR u.nickname LIKE ? ESCAPE '\\' OR u.email LIKE ? ESCAPE '\\' OR p.id=?)"
        )
        args += [like(text)] * 4 + [text]
    if q.get("uid"):
        where.append("p.uid=?")
        args.append(to_int(q.get("uid")))
    page = to_int(q.get("page"), 0, 0)
    sql = " AND ".join(where)
    base = f"FROM feed_posts p LEFT JOIN users u ON u.id=p.uid WHERE {sql}"
    total = c.execute(f"SELECT COUNT(*) {base}", args).fetchone()[0]
    rows = c.execute(
        f"SELECT p.* {base} ORDER BY p.created DESC, p.id DESC LIMIT ? OFFSET ?",
        args + [PAGE_SIZE, page * PAGE_SIZE],
    ).fetchall()
    return {
        "total": total,
        "page": page,
        "pageSize": PAGE_SIZE,
        "posts": [feed_card(c, ctx["data"], r) for r in rows],
    }


def feed_comment_row(c, data_dir, r):
    reply = None
    if r["reply_uid"]:
        x = c.execute("SELECT nickname FROM users WHERE id=?", (r["reply_uid"],)).fetchone()
        reply = x["nickname"] if x else "已注销用户"
    return {
        "id": r["id"],
        "rootId": r["root_id"],
        "replyTo": r["reply_to"],
        "replyName": reply,
        "text": r["text"],
        "images": json.loads(r["images"] or "[]"),
        "likes": r["likes"],
        "created": r["created"],
        "author": author_row(c, data_dir, r["uid"]),
        "pendingReports": c.execute(
            "SELECT COUNT(*) FROM feed_reports WHERE kind='comment' AND target=? AND handled=0",
            (str(r["id"]),),
        ).fetchone()[0],
    }


def feed_post_full(c, data_dir, r):
    out = feed_card(c, data_dir, r)
    out["body"] = r["body"]
    out["imageList"] = json.loads(r["images"] or "[]")
    rows = c.execute(
        "SELECT * FROM feed_comments WHERE post_id=? ORDER BY id LIMIT 500", (r["id"],)
    ).fetchall()
    out["commentList"] = [feed_comment_row(c, data_dir, x) for x in rows]
    return out


def feed_post(h, c, ctx, q, b):
    r = need_post(c, q.get("id"))
    return {"post": feed_post_full(c, ctx["data"], r)}


def feed_comment_remove(h, c, ctx, q, b):
    m = c.execute("SELECT * FROM feed_comments WHERE id=?", (to_int(b.get("id"), -1),)).fetchone()
    if not m:
        raise AdminError(404, "no_comment", "这条评论已删除")
    with feed._lock:
        ids = feed.drop_comment(c, m)
        for i in ids:
            mark_feed_reports(c, "comment", i, "remove")
        log(c, h, "删除喵见评论", f"喵见评论 {m['id']}", (m["text"] or "[图片]")[:80])
        c.commit()
    r = c.execute("SELECT * FROM feed_posts WHERE id=?", (m["post_id"],)).fetchone()
    return {"removed": len(ids), "post": feed_post_full(c, ctx["data"], r) if r else None}


def feed_image(h, c, ctx, q, b):
    uid = to_int(q.get("u"), -1)
    name = str(q.get("n") or "")
    if uid < 0 or not feed.FILE_RE.match(name):
        raise AdminError(404, "not_found", "图片不存在")
    if not c.execute("SELECT 1 FROM feed_files WHERE uid=? AND name=?", (uid, name)).fetchone():
        raise AdminError(404, "not_found", "图片不存在")
    p = os.path.join(ctx["data"], "files", str(uid), name)
    if not os.path.exists(p):
        raise AdminError(404, "not_found", "图片不存在")
    with open(p, "rb") as f:
        raw = f.read()
    h.reply(200, raw=raw, ctype=feed.image_type(raw), cache="private, max-age=600")
    raise Replied()


# ---------- 统一举报（分享页、喵见日记、评论、用户） ----------

INBOX_KINDS = ("share", "post", "comment", "user")
INBOX_ACTIONS = ("dismiss", "remove", "remove_ban", "ban")


def inbox_groups(c, handled):
    """把两张举报表按「类型 + 对象」合并成组，最新的在前。"""
    groups = {}

    def add(key, kind, target, item, base):
        g = groups.get(key)
        if g is None:
            g = dict(base, key=key, kind=kind, target=target, items=[], reasons=[], latest=0)
            groups[key] = g
        g["items"].append(item)
        g["latest"] = max(g["latest"], item["created"])
        if item["reason"] not in g["reasons"]:
            g["reasons"].append(item["reason"])

    cond = "a.report_id IS NOT NULL" if handled else "a.report_id IS NULL"
    for r in c.execute(
        "SELECT r.*, a.action, a.handled, s.title, s.uid, s.kind AS skind, u.nickname, u.email"
        " FROM share_reports r LEFT JOIN report_actions a ON a.report_id=r.id"
        " LEFT JOIN shares s ON s.id=r.share_id LEFT JOIN users u ON u.id=s.uid"
        f" WHERE {cond} ORDER BY r.id DESC LIMIT 2000"
    ):
        exists = r["title"] is not None
        add(
            "share:" + r["share_id"],
            "share",
            r["share_id"],
            {"id": r["id"], "src": "share", "reason": r["reason"], "detail": r["detail"], "created": r["created"],
             "reporter": "", "action": r["action"] or "", "handled": r["handled"] or 0},
            {"title": (r["title"] or "无标题") if exists else "", "exists": exists, "uid": r["uid"] or 0,
             "nickname": r["nickname"] or "", "email": r["email"] or "", "postId": "",
             "url": ("/s/" if r["skind"] == "page" else "/r/") + r["share_id"]},
        )
    fcond = "handled>0" if handled else "handled=0"
    for r in c.execute(f"SELECT * FROM feed_reports WHERE {fcond} ORDER BY id DESC LIMIT 2000"):
        row = feed_report_row(c, r)
        add(
            r["kind"] + ":" + r["target"],
            r["kind"],
            r["target"],
            {"id": r["id"], "src": "feed", "reason": r["reason"], "detail": r["detail"], "created": r["created"],
             "reporter": row["reporterName"], "action": r["action"] or "", "handled": r["handled"] or 0},
            {"title": r["snapshot"] or "", "exists": row["exists"], "uid": r["owner"], "nickname": row["nickname"],
             "email": row["email"], "postId": r["post_id"], "url": ""},
        )
    out = sorted(groups.values(), key=lambda g: g["latest"], reverse=True)
    for g in out:
        g["count"] = len(g["items"])
    return out


def inbox(h, c, ctx, q, b):
    handled = q.get("status") == "handled"
    kind = q.get("kind") if q.get("kind") in INBOX_KINDS else ""
    groups = inbox_groups(c, handled)
    counts = {k: 0 for k in INBOX_KINDS}
    for g in groups:
        counts[g["kind"]] += 1
    if kind:
        groups = [g for g in groups if g["kind"] == kind]
    page = to_int(q.get("page"), 0, 0)
    reports = sum(g["count"] for g in groups)
    return {
        "total": len(groups),
        "reports": reports,
        "counts": counts,
        "page": page,
        "pageSize": PAGE_SIZE,
        "groups": groups[page * PAGE_SIZE:(page + 1) * PAGE_SIZE],
    }


def inbox_handle(h, c, ctx, q, b):
    keys = [str(k) for k in (b.get("keys") or [])][:200]
    action = b.get("action")
    if not keys or action not in INBOX_ACTIONS:
        raise AdminError(400, "bad_action", "处理方式不正确")
    days = to_int(b.get("days"), -1)
    reason = str(b.get("reason") or "内容被举报").strip()[:100]
    if action in ("remove_ban", "ban") and days not in BAN_DAYS:
        raise AdminError(400, "bad_days", "封禁时长不正确")
    handled = 0
    owners = set()
    t = now()
    with feed._lock:
        for key in keys:
            kind, _, target = key.partition(":")
            if kind not in INBOX_KINDS or not target:
                continue
            if kind == "share":
                rows = c.execute(
                    "SELECT r.id, s.uid FROM share_reports r LEFT JOIN shares s ON s.id=r.share_id"
                    " LEFT JOIN report_actions a ON a.report_id=r.id WHERE r.share_id=? AND a.report_id IS NULL",
                    (target,),
                ).fetchall()
                owner = c.execute("SELECT uid FROM shares WHERE id=?", (target,)).fetchone()
                if action in ("remove", "remove_ban"):
                    c.execute("DELETE FROM shares WHERE id=?", (target,))
                tag = {"dismiss": "dismiss", "remove": "revoke", "remove_ban": "revoke_ban", "ban": "dismiss"}[action]
                for r in rows:
                    c.execute(
                        "INSERT OR IGNORE INTO report_actions(report_id, action, handled) VALUES(?,?,?)",
                        (r["id"], tag, t),
                    )
                handled += len(rows)
                if owner and owner["uid"]:
                    owners.add(owner["uid"])
                continue
            fr = c.execute(
                "SELECT owner FROM feed_reports WHERE kind=? AND target=? ORDER BY id DESC LIMIT 1",
                (kind, target),
            ).fetchone()
            if fr and fr["owner"]:
                owners.add(fr["owner"])
            if kind == "user" and action in ("remove", "remove_ban"):
                raise AdminError(400, "bad_action", "用户举报只能忽略或封禁")
            if action in ("remove", "remove_ban") and kind == "post":
                p = c.execute("SELECT id FROM feed_posts WHERE id=?", (target,)).fetchone()
                if p:
                    feed.drop_post(c, p["id"])
            elif action in ("remove", "remove_ban") and kind == "comment":
                m = c.execute("SELECT * FROM feed_comments WHERE id=?", (to_int(target, -1),)).fetchone()
                if m:
                    feed.drop_comment(c, m)
            tag = "remove" if action in ("remove", "remove_ban") else ("ban" if action == "ban" else "dismiss")
            handled += mark_feed_reports(c, kind, target, tag)
        if action in ("remove_ban", "ban"):
            for uid in sorted(owners):
                if c.execute("SELECT 1 FROM users WHERE id=?", (uid,)).fetchone():
                    apply_ban(c, h, uid, days, reason)
        label = {"dismiss": "举报：忽略", "remove": "举报：删除内容", "remove_ban": "举报：删除并封禁", "ban": "举报：封禁"}[action]
        log(c, h, label, ",".join(keys)[:120], f"{handled} 条举报")
        c.commit()
    return {"handled": handled}


def logs(h, c, ctx, q, b):
    page = to_int(q.get("page"), 0, 0)
    total = c.execute("SELECT COUNT(*) FROM admin_log").fetchone()[0]
    rows = c.execute(
        "SELECT * FROM admin_log ORDER BY id DESC LIMIT ? OFFSET ?",
        (PAGE_SIZE, page * PAGE_SIZE),
    ).fetchall()
    return {
        "total": total,
        "page": page,
        "pageSize": PAGE_SIZE,
        "logs": [dict(r) for r in rows],
    }


class Replied(Exception):
    """接口已自行写出响应（如图片），不再包装 JSON。"""


ROUTES = {
    ("GET", "/me"): me,
    ("GET", "/stats"): stats,
    ("GET", "/users"): users,
    ("GET", "/user"): user_detail,
    ("GET", "/user/avatar"): avatar_image,
    ("POST", "/user/update"): user_update,
    ("POST", "/user/avatar"): user_avatar,
    ("POST", "/user/ban"): user_ban,
    ("POST", "/user/unban"): user_unban,
    ("POST", "/user/logout"): user_logout,
    ("POST", "/user/delete"): user_delete,
    ("GET", "/shares"): shares,
    ("GET", "/share"): share_detail,
    ("POST", "/share/revoke"): share_revoke,
    ("GET", "/reports"): reports,
    ("POST", "/report/handle"): report_handle,
    ("GET", "/items"): items,
    ("GET", "/item"): item_detail,
    ("POST", "/item/state"): item_state,
    ("GET", "/logs"): logs,
    ("GET", "/feed/users"): feed_users,
    ("GET", "/feed/user"): feed_user,
    ("GET", "/feed/post"): feed_post,
    ("POST", "/feed/post/remove"): feed_post_remove,
    ("GET", "/feed/reports"): feed_reports,
    ("GET", "/feed/posts"): feed_posts,
    ("GET", "/feed/img"): feed_image,
    ("POST", "/feed/comment/remove"): feed_comment_remove,
    ("GET", "/inbox"): inbox,
    ("POST", "/inbox/handle"): inbox_handle,
    ("POST", "/feed/report/handle"): feed_report_handle,
}
