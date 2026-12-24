"""喵见：把日记分享到社区，按最新、关注、话题浏览，点赞、收藏、评论（可带图、可回复）与关注作者。

帖子保存日记内容的副本，作者改动日记后客户端重新发布同一条（按 uid + note_id 更新，链接与互动保留）。
读取接口允许未登录访问；互动、发布、消息都需要登录。帖子与评论里的图片只在仍被引用时公开。
"""

import base64
import json
import os
import re
import secrets
import threading
import time

FILE_RE = re.compile(r"^[A-Za-z0-9_\-]{8,64}\.(jpg|png|webp)$")
ID_ALPHABET = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789"
POST_ID_RE = re.compile(r"^[A-Za-z0-9]{12}$")
NOTE_ID_RE = re.compile(r"^[A-Za-z0-9_\-]{1,64}$")
TOPIC_RE = re.compile(r"^[^\s#,，]{1,20}$")
PAGE = 20
MAX_TITLE = 200
MAX_BODY = 300_000
MAX_EXCERPT = 200
MAX_TOPICS = 5
MAX_POST_IMAGES = 60
MAX_COMMENT = 500
MAX_COMMENT_IMAGES = 3
MAX_POSTS = 1000
COMMENT_BURST = 20  # 每分钟最多评论数
COVER_LIMIT = 3 * 1024 * 1024
REPORT_REASONS = ("违法违规", "色情低俗", "广告引流", "侵犯权益", "其他")
REPORT_KINDS = ("post", "comment", "user")
REPORT_MAX = 10  # 每人每小时最多举报数
MAX_REPORT_DETAIL = 500

_lock = threading.Lock()
_comment_hits = {}
_report_hits = {}


class FeedError(Exception):
    def __init__(self, status, code, msg):
        super().__init__(msg)
        self.status, self.code, self.msg = status, code, msg


def now():
    return int(time.time())


def init(c):
    c.executescript("""
        CREATE TABLE IF NOT EXISTS feed_posts(
            id TEXT PRIMARY KEY,
            uid INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            note_id TEXT NOT NULL,
            title TEXT NOT NULL DEFAULT '',
            body TEXT NOT NULL DEFAULT '',
            excerpt TEXT NOT NULL DEFAULT '',
            images TEXT NOT NULL DEFAULT '[]',
            cover_ratio REAL NOT NULL DEFAULT 0,
            topics TEXT NOT NULL DEFAULT '[]',
            note_created INTEGER NOT NULL DEFAULT 0,
            created INTEGER NOT NULL,
            updated INTEGER NOT NULL,
            likes INTEGER NOT NULL DEFAULT 0,
            favs INTEGER NOT NULL DEFAULT 0,
            comments INTEGER NOT NULL DEFAULT 0,
            UNIQUE(uid, note_id));
        CREATE INDEX IF NOT EXISTS feed_posts_time ON feed_posts(created, id);
        CREATE INDEX IF NOT EXISTS feed_posts_uid ON feed_posts(uid, created);
        CREATE TABLE IF NOT EXISTS feed_topics(
            post_id TEXT NOT NULL REFERENCES feed_posts(id) ON DELETE CASCADE,
            topic TEXT NOT NULL,
            created INTEGER NOT NULL,
            PRIMARY KEY(post_id, topic));
        CREATE INDEX IF NOT EXISTS feed_topics_name ON feed_topics(topic, created);
        CREATE TABLE IF NOT EXISTS feed_likes(
            post_id TEXT NOT NULL REFERENCES feed_posts(id) ON DELETE CASCADE,
            uid INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            created INTEGER NOT NULL,
            PRIMARY KEY(post_id, uid));
        CREATE TABLE IF NOT EXISTS feed_favs(
            post_id TEXT NOT NULL REFERENCES feed_posts(id) ON DELETE CASCADE,
            uid INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            created INTEGER NOT NULL,
            PRIMARY KEY(post_id, uid));
        CREATE INDEX IF NOT EXISTS feed_favs_uid ON feed_favs(uid, created);
        CREATE TABLE IF NOT EXISTS feed_comments(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            post_id TEXT NOT NULL REFERENCES feed_posts(id) ON DELETE CASCADE,
            uid INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            root_id INTEGER NOT NULL DEFAULT 0,
            reply_to INTEGER NOT NULL DEFAULT 0,
            reply_uid INTEGER NOT NULL DEFAULT 0,
            text TEXT NOT NULL DEFAULT '',
            images TEXT NOT NULL DEFAULT '[]',
            likes INTEGER NOT NULL DEFAULT 0,
            created INTEGER NOT NULL);
        CREATE INDEX IF NOT EXISTS feed_comments_post ON feed_comments(post_id, root_id, id);
        CREATE TABLE IF NOT EXISTS feed_comment_likes(
            comment_id INTEGER NOT NULL REFERENCES feed_comments(id) ON DELETE CASCADE,
            uid INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            PRIMARY KEY(comment_id, uid));
        CREATE TABLE IF NOT EXISTS feed_follows(
            uid INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            target INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            created INTEGER NOT NULL,
            PRIMARY KEY(uid, target));
        CREATE INDEX IF NOT EXISTS feed_follows_target ON feed_follows(target, created);
        CREATE TABLE IF NOT EXISTS feed_files(
            uid INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            name TEXT NOT NULL,
            ref TEXT NOT NULL,
            PRIMARY KEY(uid, name, ref));
        CREATE INDEX IF NOT EXISTS feed_files_ref ON feed_files(ref);
        CREATE TABLE IF NOT EXISTS feed_notices(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            uid INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            actor INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            kind TEXT NOT NULL,
            post_id TEXT NOT NULL DEFAULT '',
            comment_id INTEGER NOT NULL DEFAULT 0,
            text TEXT NOT NULL DEFAULT '',
            created INTEGER NOT NULL,
            read INTEGER NOT NULL DEFAULT 0);
        CREATE INDEX IF NOT EXISTS feed_notices_uid ON feed_notices(uid, id);
        CREATE TABLE IF NOT EXISTS feed_covers(
            uid INTEGER PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
            ver INTEGER NOT NULL DEFAULT 0);
        CREATE TABLE IF NOT EXISTS feed_reports(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            kind TEXT NOT NULL,
            target TEXT NOT NULL,
            owner INTEGER NOT NULL DEFAULT 0,
            post_id TEXT NOT NULL DEFAULT '',
            reporter INTEGER NOT NULL DEFAULT 0,
            reason TEXT NOT NULL,
            detail TEXT NOT NULL DEFAULT '',
            snapshot TEXT NOT NULL DEFAULT '',
            created INTEGER NOT NULL,
            handled INTEGER NOT NULL DEFAULT 0,
            action TEXT NOT NULL DEFAULT '');
        CREATE INDEX IF NOT EXISTS feed_reports_state ON feed_reports(handled, created);
        CREATE INDEX IF NOT EXISTS feed_reports_owner ON feed_reports(owner);
        CREATE TABLE IF NOT EXISTS feed_post_opts(
            post_id TEXT PRIMARY KEY REFERENCES feed_posts(id) ON DELETE CASCADE,
            no_comments INTEGER NOT NULL DEFAULT 0);
        """)


def cover_ver(c, uid):
    """个人主页头图版本，0 表示未设置。单独成表，不改动 users 表结构。"""
    r = c.execute("SELECT ver FROM feed_covers WHERE uid=?", (uid,)).fetchone()
    return r[0] if r else 0


def comments_off(c, pid):
    """作者关闭评论的帖子。单独成表，不改动 feed_posts 表结构；没有记录即开启评论。"""
    r = c.execute("SELECT no_comments FROM feed_post_opts WHERE post_id=?", (pid,)).fetchone()
    return bool(r and r[0])


def set_comments_off(c, pid, off):
    c.execute(
        "INSERT INTO feed_post_opts(post_id, no_comments) VALUES(?,?)"
        " ON CONFLICT(post_id) DO UPDATE SET no_comments=excluded.no_comments",
        (pid, 1 if off else 0),
    )


# ---------- 参数 ----------


def q(h):
    from urllib.parse import parse_qsl

    s = h.path.split("?", 1)
    return dict(parse_qsl(s[1])) if len(s) > 1 else {}


def int_arg(v, default=0):
    try:
        return int(v)
    except (TypeError, ValueError):
        return default


def text_arg(v, limit, field, required=False):
    if v is None:
        v = ""
    if not isinstance(v, str):
        raise FeedError(400, "bad_" + field, "内容格式不正确")
    v = v.replace("\r\n", "\n").strip()
    if len(v) > limit:
        raise FeedError(413, "too_long_" + field, "内容过长")
    if required and not v:
        raise FeedError(400, "empty_" + field, "内容不能为空")
    return v


def images_arg(v, limit):
    if v is None:
        return []
    if not isinstance(v, list) or len(v) > limit:
        raise FeedError(400, "bad_images", f"图片最多 {limit} 张")
    out = []
    for n in v:
        if not isinstance(n, str) or not FILE_RE.match(n):
            raise FeedError(400, "bad_images", "图片名称不正确")
        if n not in out:
            out.append(n)
    return out


def topics_arg(v):
    if v is None:
        return []
    if not isinstance(v, list):
        raise FeedError(400, "bad_topics", "话题格式不正确")
    out = []
    for t in v:
        if not isinstance(t, str):
            raise FeedError(400, "bad_topics", "话题格式不正确")
        t = t.strip().lstrip("#")
        if not t:
            continue
        if not TOPIC_RE.match(t):
            raise FeedError(400, "bad_topics", "话题不超过 20 个字，且不含空格和 #")
        if t not in out:
            out.append(t)
    if len(out) > MAX_TOPICS:
        raise FeedError(400, "bad_topics", f"话题最多 {MAX_TOPICS} 个")
    return out


def cursor_arg(v):
    """列表游标：上一页最后一条的 “创建时间_编号”。"""
    if not v:
        return None
    m = re.fullmatch(r"(\d{1,12})_([A-Za-z0-9]{1,16})", v)
    if not m:
        raise FeedError(400, "bad_cursor", "参数不正确")
    return int(m.group(1)), m.group(2)


def new_post_id():
    return "".join(secrets.choice(ID_ALPHABET) for _ in range(12))


def banned_clause():
    return "(SELECT uid FROM bans WHERE until=0 OR until>%d)" % now()


# ---------- 输出 ----------


def user_brief(r, prefix=""):
    return {
        "id": r[prefix + "id"] if prefix else r["id"],
        "nickname": r[prefix + "nickname"],
        "avatarVer": r[prefix + "avatar_ver"],
    }


def author_of(c, uid):
    r = c.execute(
        "SELECT id, nickname, avatar_ver FROM users WHERE id=?", (uid,)
    ).fetchone()
    if not r:
        return {"id": uid, "nickname": "已注销用户", "avatarVer": 0}
    return user_brief(r)


def post_json(c, r, me, full=False):
    images = json.loads(r["images"])
    out = {
        "id": r["id"],
        "noteId": r["note_id"] if me and me == r["uid"] else "",
        "author": author_of(c, r["uid"]),
        "title": r["title"],
        "excerpt": r["excerpt"],
        "cover": images[0] if images else "",
        "coverRatio": r["cover_ratio"],
        "imageCount": len(images),
        "topics": json.loads(r["topics"]),
        "created": r["created"],
        "updated": r["updated"],
        "noteCreated": r["note_created"],
        "likes": r["likes"],
        "favs": r["favs"],
        "comments": r["comments"],
        "liked": False,
        "faved": False,
        "mine": bool(me and me == r["uid"]),
        "commentsOn": not comments_off(c, r["id"]),
    }
    if me:
        out["liked"] = bool(
            c.execute(
                "SELECT 1 FROM feed_likes WHERE post_id=? AND uid=?", (r["id"], me)
            ).fetchone()
        )
        out["faved"] = bool(
            c.execute(
                "SELECT 1 FROM feed_favs WHERE post_id=? AND uid=?", (r["id"], me)
            ).fetchone()
        )
    if full:
        out["body"] = r["body"]
        out["images"] = images
        out["following"] = bool(
            me
            and c.execute(
                "SELECT 1 FROM feed_follows WHERE uid=? AND target=?", (me, r["uid"])
            ).fetchone()
        )
    return out


def page_of(c, rows, me):
    items = [post_json(c, r, me) for r in rows[:PAGE]]
    nxt = ""
    if len(rows) > PAGE:
        last = rows[PAGE - 1]
        nxt = f"{last['created']}_{last['id']}"
    return {"ok": True, "posts": items, "cursor": nxt}


def keyset(cur, alias="p", col="created"):
    if not cur:
        return "", ()
    t, i = cur
    return f" AND ({alias}.{col}<? OR ({alias}.{col}=? AND {alias}.id<?))", (t, t, i)


def comment_json(c, r, me):
    out = {
        "id": r["id"],
        "postId": r["post_id"],
        "author": author_of(c, r["uid"]),
        "rootId": r["root_id"],
        "replyTo": r["reply_to"],
        "replyUser": author_of(c, r["reply_uid"]) if r["reply_uid"] else None,
        "text": r["text"],
        "images": json.loads(r["images"]),
        "likes": r["likes"],
        "liked": bool(
            me
            and c.execute(
                "SELECT 1 FROM feed_comment_likes WHERE comment_id=? AND uid=?",
                (r["id"], me),
            ).fetchone()
        ),
        "created": r["created"],
        "mine": bool(me and me == r["uid"]),
    }
    return out


def get_post(c, pid):
    if not isinstance(pid, str) or not POST_ID_RE.match(pid):
        raise FeedError(404, "post_missing", "这篇日记已不在喵见")
    r = c.execute(
        f"SELECT * FROM feed_posts WHERE id=? AND uid NOT IN {banned_clause()}", (pid,)
    ).fetchone()
    if not r:
        raise FeedError(404, "post_missing", "这篇日记已不在喵见")
    return r


def notify(c, to, actor, kind, post_id="", comment_id=0, text=""):
    if not to or to == actor:
        return
    if kind in ("like", "fav", "follow"):
        # 同一个人反复点赞、收藏或关注只留最新一条
        c.execute(
            "DELETE FROM feed_notices WHERE uid=? AND actor=? AND kind=? AND post_id=?",
            (to, actor, kind, post_id),
        )
    c.execute(
        "INSERT INTO feed_notices(uid, actor, kind, post_id, comment_id, text, created)"
        " VALUES(?,?,?,?,?,?,?)",
        (to, actor, kind, post_id, comment_id, text[:120], now()),
    )


def set_files(c, uid, ref, names):
    c.execute("DELETE FROM feed_files WHERE ref=?", (ref,))
    for n in names:
        c.execute("INSERT OR IGNORE INTO feed_files VALUES(?,?,?)", (uid, n, ref))


# ---------- 处理 ----------


def handle(h, method, path, ctx):
    """path 为 /feed 之后的部分，例如 /latest。"""
    c = ctx["db"]()
    fn = ROUTES.get((method, path))
    if fn is None:
        if method == "GET" and path.startswith("/img/"):
            return image(h, c, path[5:], ctx)
        if method == "GET" and path.startswith("/cover/"):
            return cover(h, c, path[7:], ctx)
        raise FeedError(404, "not_found", "接口不存在")
    return fn(h, c, ctx)


def me_of(h, ctx):
    u = ctx["viewer"](h)
    return u["id"] if u else 0


def latest(h, c, ctx):
    me = me_of(h, ctx)
    cur = cursor_arg(q(h).get("cursor"))
    ks, args = keyset(cur)
    rows = c.execute(
        f"SELECT p.* FROM feed_posts p WHERE p.uid NOT IN {banned_clause()}{ks}"
        " ORDER BY p.created DESC, p.id DESC LIMIT ?",
        args + (PAGE + 1,),
    ).fetchall()
    h.reply(200, page_of(c, rows, me))


def following(h, c, ctx):
    u = ctx["auth"](h)
    cur = cursor_arg(q(h).get("cursor"))
    ks, args = keyset(cur)
    rows = c.execute(
        "SELECT p.* FROM feed_posts p JOIN feed_follows f ON f.target=p.uid AND f.uid=?"
        f" WHERE p.uid NOT IN {banned_clause()}{ks}"
        " ORDER BY p.created DESC, p.id DESC LIMIT ?",
        (u["id"],) + args + (PAGE + 1,),
    ).fetchall()
    out = page_of(c, rows, u["id"])
    out["followingCount"] = c.execute(
        "SELECT COUNT(*) FROM feed_follows WHERE uid=?", (u["id"],)
    ).fetchone()[0]
    h.reply(200, out)


def topics(h, c, ctx):
    rows = c.execute(
        "SELECT t.topic AS topic, COUNT(*) AS n, MAX(t.created) AS last FROM feed_topics t"
        f" JOIN feed_posts p ON p.id=t.post_id WHERE p.uid NOT IN {banned_clause()}"
        " GROUP BY t.topic ORDER BY n DESC, last DESC LIMIT 60"
    ).fetchall()
    out = []
    for r in rows:
        # 话题卡片的封面：该话题最新一篇带图日记的首图
        cover = c.execute(
            "SELECT p.uid, p.images FROM feed_topics t JOIN feed_posts p ON p.id=t.post_id"
            f" WHERE t.topic=? AND p.images!='[]' AND p.uid NOT IN {banned_clause()}"
            " ORDER BY t.created DESC LIMIT 1",
            (r["topic"],),
        ).fetchone()
        out.append(
            {
                "name": r["topic"],
                "posts": r["n"],
                "last": r["last"],
                "cover": json.loads(cover["images"])[0] if cover else "",
                "coverUid": cover["uid"] if cover else 0,
            }
        )
    h.reply(200, {"ok": True, "topics": out})


def topic(h, c, ctx):
    me = me_of(h, ctx)
    args_ = q(h)
    name = (args_.get("name") or "").strip().lstrip("#")
    if not TOPIC_RE.match(name):
        raise FeedError(400, "bad_topic", "话题不正确")
    cur = cursor_arg(args_.get("cursor"))
    ks, args = keyset(cur)
    rows = c.execute(
        "SELECT p.* FROM feed_posts p JOIN feed_topics t ON t.post_id=p.id AND t.topic=?"
        f" WHERE p.uid NOT IN {banned_clause()}{ks}"
        " ORDER BY p.created DESC, p.id DESC LIMIT ?",
        (name,) + args + (PAGE + 1,),
    ).fetchall()
    out = page_of(c, rows, me)
    out["total"] = c.execute(
        "SELECT COUNT(*) FROM feed_topics WHERE topic=?", (name,)
    ).fetchone()[0]
    h.reply(200, out)


def search(h, c, ctx):
    me = me_of(h, ctx)
    args_ = q(h)
    kw = (args_.get("q") or "").strip()
    if not kw:
        return h.reply(200, {"ok": True, "posts": [], "users": [], "cursor": ""})
    if len(kw) > 40:
        kw = kw[:40]
    like = "%" + kw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
    cur = cursor_arg(args_.get("cursor"))
    ks, args = keyset(cur)
    rows = c.execute(
        "SELECT p.* FROM feed_posts p WHERE (p.title LIKE ? ESCAPE '\\' OR p.excerpt LIKE ?"
        " ESCAPE '\\' OR p.topics LIKE ? ESCAPE '\\')"
        f" AND p.uid NOT IN {banned_clause()}{ks}"
        " ORDER BY p.created DESC, p.id DESC LIMIT ?",
        (like, like, like) + args + (PAGE + 1,),
    ).fetchall()
    out = page_of(c, rows, me)
    users = []
    if not cur:
        for r in c.execute(
            "SELECT id, nickname, avatar_ver, bio FROM users WHERE nickname LIKE ? ESCAPE '\\'"
            f" AND id NOT IN {banned_clause()} LIMIT 10",
            (like,),
        ).fetchall():
            b = user_brief(r)
            b["bio"] = r["bio"]
            b["followers"] = c.execute(
                "SELECT COUNT(*) FROM feed_follows WHERE target=?", (r["id"],)
            ).fetchone()[0]
            b["following"] = bool(
                me
                and c.execute(
                    "SELECT 1 FROM feed_follows WHERE uid=? AND target=?", (me, r["id"])
                ).fetchone()
            )
            users.append(b)
    out["users"] = users
    h.reply(200, out)


def post(h, c, ctx):
    me = me_of(h, ctx)
    r = get_post(c, q(h).get("id"))
    h.reply(200, {"ok": True, "post": post_json(c, r, me, full=True)})


def publish(h, c, ctx):
    u = ctx["auth"](h)
    b = h.body(strict=True)
    note_id = b.get("noteId")
    if not isinstance(note_id, str) or not NOTE_ID_RE.match(note_id):
        raise FeedError(400, "bad_note", "日记不存在")
    title = text_arg(b.get("title"), MAX_TITLE, "title")
    body = text_arg(b.get("body"), MAX_BODY, "body")
    if not title and not body:
        raise FeedError(400, "empty", "空白日记无法分享")
    excerpt = text_arg(b.get("excerpt"), MAX_EXCERPT * 2, "excerpt")[:MAX_EXCERPT]
    images = images_arg(b.get("images"), MAX_POST_IMAGES)
    tops = topics_arg(b.get("topics"))
    try:
        ratio = float(b.get("coverRatio") or 0)
    except (TypeError, ValueError):
        ratio = 0.0
    ratio = min(max(ratio, 0.0), 4.0)
    comments_on = b.get("commentsOn")
    if comments_on is not None and not isinstance(comments_on, bool):
        raise FeedError(400, "bad_comments", "参数不正确")
    note_created = int_arg(b.get("noteCreated"))
    if note_created > 10**11:  # 客户端传毫秒
        note_created //= 1000
    t = now()
    with _lock:
        row = c.execute(
            "SELECT * FROM feed_posts WHERE uid=? AND note_id=?", (u["id"], note_id)
        ).fetchone()
        if row:
            pid = row["id"]
            c.execute(
                "UPDATE feed_posts SET title=?, body=?, excerpt=?, images=?, cover_ratio=?,"
                " topics=?, note_created=?, updated=? WHERE id=?",
                (
                    title,
                    body,
                    excerpt,
                    json.dumps(images),
                    ratio,
                    json.dumps(tops, ensure_ascii=False),
                    note_created,
                    t,
                    pid,
                ),
            )
        else:
            n = c.execute(
                "SELECT COUNT(*) FROM feed_posts WHERE uid=?", (u["id"],)
            ).fetchone()[0]
            if n >= MAX_POSTS:
                raise FeedError(429, "too_many", "分享到喵见的日记已达上限")
            pid = new_post_id()
            while c.execute("SELECT 1 FROM feed_posts WHERE id=?", (pid,)).fetchone():
                pid = new_post_id()
            c.execute(
                "INSERT INTO feed_posts(id, uid, note_id, title, body, excerpt, images,"
                " cover_ratio, topics, note_created, created, updated)"
                " VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",
                (
                    pid,
                    u["id"],
                    note_id,
                    title,
                    body,
                    excerpt,
                    json.dumps(images),
                    ratio,
                    json.dumps(tops, ensure_ascii=False),
                    note_created,
                    t,
                    t,
                ),
            )
        c.execute("DELETE FROM feed_topics WHERE post_id=?", (pid,))
        created = c.execute(
            "SELECT created FROM feed_posts WHERE id=?", (pid,)
        ).fetchone()[0]
        for tp in tops:
            c.execute("INSERT INTO feed_topics VALUES(?,?,?)", (pid, tp, created))
        set_files(c, u["id"], "p:" + pid, images)
        # 旧版客户端不带这个字段：新帖默认开启评论，重新发布保持原设置
        if comments_on is not None:
            set_comments_off(c, pid, not comments_on)
        c.commit()
    r = c.execute("SELECT * FROM feed_posts WHERE id=?", (pid,)).fetchone()
    h.reply(200, {"ok": True, "post": post_json(c, r, u["id"], full=True), "new": not row})


def unpublish(h, c, ctx):
    u = ctx["auth"](h)
    b = h.body(strict=True)
    pid = b.get("id")
    note_id = b.get("noteId")
    if isinstance(pid, str) and POST_ID_RE.match(pid):
        r = c.execute(
            "SELECT id FROM feed_posts WHERE id=? AND uid=?", (pid, u["id"])
        ).fetchone()
    elif isinstance(note_id, str) and NOTE_ID_RE.match(note_id):
        r = c.execute(
            "SELECT id FROM feed_posts WHERE note_id=? AND uid=?", (note_id, u["id"])
        ).fetchone()
    else:
        raise FeedError(400, "bad_id", "参数不正确")
    if r:
        drop_post(c, r["id"])
        c.commit()
    h.reply(200, {"ok": True, "removed": bool(r)})


def drop_post(c, pid):
    c.execute("DELETE FROM feed_files WHERE ref=?", ("p:" + pid,))
    for cid in c.execute(
        "SELECT id FROM feed_comments WHERE post_id=?", (pid,)
    ).fetchall():
        c.execute("DELETE FROM feed_files WHERE ref=?", ("c:%d" % cid[0],))
    c.execute("DELETE FROM feed_notices WHERE post_id=?", (pid,))
    c.execute("DELETE FROM feed_posts WHERE id=?", (pid,))


def mine(h, c, ctx):
    u = ctx["auth"](h)
    rows = c.execute(
        "SELECT id, note_id, updated FROM feed_posts WHERE uid=?", (u["id"],)
    ).fetchall()
    h.reply(
        200,
        {
            "ok": True,
            "posts": [
                {"id": r["id"], "noteId": r["note_id"], "updated": r["updated"]}
                for r in rows
            ],
        },
    )


def toggle(table, counter, kind):
    def fn(h, c, ctx):
        u = ctx["auth"](h)
        b = h.body(strict=True)
        r = get_post(c, b.get("id"))
        on = b.get("on") is True
        with _lock:
            had = c.execute(
                f"SELECT 1 FROM {table} WHERE post_id=? AND uid=?", (r["id"], u["id"])
            ).fetchone()
            if on and not had:
                c.execute(
                    f"INSERT INTO {table} VALUES(?,?,?)", (r["id"], u["id"], now())
                )
                c.execute(
                    f"UPDATE feed_posts SET {counter}={counter}+1 WHERE id=?", (r["id"],)
                )
                notify(c, r["uid"], u["id"], kind, r["id"], text=r["title"])
            elif not on and had:
                c.execute(
                    f"DELETE FROM {table} WHERE post_id=? AND uid=?", (r["id"], u["id"])
                )
                c.execute(
                    f"UPDATE feed_posts SET {counter}=MAX({counter}-1,0) WHERE id=?",
                    (r["id"],),
                )
                c.execute(
                    "DELETE FROM feed_notices WHERE uid=? AND actor=? AND kind=? AND post_id=?",
                    (r["uid"], u["id"], kind, r["id"]),
                )
            c.commit()
        n = c.execute(
            f"SELECT {counter} FROM feed_posts WHERE id=?", (r["id"],)
        ).fetchone()[0]
        h.reply(200, {"ok": True, "on": on, "count": n})

    return fn


def comments(h, c, ctx):
    me = me_of(h, ctx)
    a = q(h)
    r = get_post(c, a.get("post"))
    before = int_arg(a.get("cursor"), 0)
    sql = "SELECT * FROM feed_comments WHERE post_id=? AND root_id=0"
    args = [r["id"]]
    if before:
        sql += " AND id<?"
        args.append(before)
    rows = c.execute(sql + " ORDER BY id DESC LIMIT ?", args + [PAGE + 1]).fetchall()
    out = []
    for row in rows[:PAGE]:
        cj = comment_json(c, row, me)
        cj["replyCount"] = c.execute(
            "SELECT COUNT(*) FROM feed_comments WHERE root_id=?", (row["id"],)
        ).fetchone()[0]
        cj["replies"] = [
            comment_json(c, x, me)
            for x in c.execute(
                "SELECT * FROM feed_comments WHERE root_id=? ORDER BY id LIMIT 2",
                (row["id"],),
            ).fetchall()
        ]
        out.append(cj)
    nxt = str(rows[PAGE - 1]["id"]) if len(rows) > PAGE else ""
    h.reply(
        200, {"ok": True, "comments": out, "cursor": nxt, "total": r["comments"]}
    )


def replies(h, c, ctx):
    me = me_of(h, ctx)
    a = q(h)
    root = int_arg(a.get("root"))
    after = int_arg(a.get("cursor"))
    rr = c.execute(
        "SELECT * FROM feed_comments WHERE id=? AND root_id=0", (root,)
    ).fetchone()
    if not rr:
        raise FeedError(404, "comment_missing", "评论已删除")
    get_post(c, rr["post_id"])
    rows = c.execute(
        "SELECT * FROM feed_comments WHERE root_id=? AND id>? ORDER BY id LIMIT ?",
        (root, after, PAGE + 1),
    ).fetchall()
    nxt = str(rows[PAGE - 1]["id"]) if len(rows) > PAGE else ""
    h.reply(
        200,
        {
            "ok": True,
            "replies": [comment_json(c, x, me) for x in rows[:PAGE]],
            "cursor": nxt,
        },
    )


def comment_limited(uid):
    t = now()
    with _lock:
        hits = [x for x in _comment_hits.get(uid, []) if t - x < 60]
        if len(hits) >= COMMENT_BURST:
            _comment_hits[uid] = hits
            return True
        hits.append(t)
        _comment_hits[uid] = hits
        return False


def add_comment(h, c, ctx):
    u = ctx["auth"](h)
    b = h.body(strict=True)
    r = get_post(c, b.get("post"))
    text = text_arg(b.get("text"), MAX_COMMENT, "text")
    images = images_arg(b.get("images"), MAX_COMMENT_IMAGES)
    if comments_off(c, r["id"]):
        raise FeedError(403, "comments_off", "作者关闭了评论")
    if not text and not images:
        raise FeedError(400, "empty_text", "写点什么或配一张图吧")
    # 图片必须是本人已上传的文件
    for n in images:
        if not os.path.exists(os.path.join(ctx["data"], "files", str(u["id"]), n)):
            raise FeedError(400, "image_missing", "图片还没有上传完成，请重试")
    if comment_limited(u["id"]):
        raise FeedError(429, "too_fast", "评论太频繁了，稍后再试")
    root, reply_to, reply_uid = 0, 0, 0
    target = int_arg(b.get("replyTo"))
    if target:
        t = c.execute(
            "SELECT * FROM feed_comments WHERE id=? AND post_id=?", (target, r["id"])
        ).fetchone()
        if not t:
            raise FeedError(404, "comment_missing", "要回复的评论已删除")
        root = t["root_id"] or t["id"]
        reply_to, reply_uid = t["id"], t["uid"]
    with _lock:
        cur = c.execute(
            "INSERT INTO feed_comments(post_id, uid, root_id, reply_to, reply_uid, text, images,"
            " created) VALUES(?,?,?,?,?,?,?,?)",
            (
                r["id"],
                u["id"],
                root,
                reply_to,
                reply_uid,
                text,
                json.dumps(images),
                now(),
            ),
        )
        cid = cur.lastrowid
        c.execute("UPDATE feed_posts SET comments=comments+1 WHERE id=?", (r["id"],))
        set_files(c, u["id"], "c:%d" % cid, images)
        preview = text or "[图片]"
        if reply_uid:
            notify(c, reply_uid, u["id"], "reply", r["id"], cid, preview)
        if r["uid"] != reply_uid:
            notify(c, r["uid"], u["id"], "comment", r["id"], cid, preview)
        c.commit()
    row = c.execute("SELECT * FROM feed_comments WHERE id=?", (cid,)).fetchone()
    cj = comment_json(c, row, u["id"])
    cj["replyCount"] = 0
    cj["replies"] = []
    n = c.execute("SELECT comments FROM feed_posts WHERE id=?", (r["id"],)).fetchone()[0]
    h.reply(200, {"ok": True, "comment": cj, "total": n})


def delete_comment(h, c, ctx):
    u = ctx["auth"](h)
    b = h.body(strict=True)
    cid = int_arg(b.get("id"))
    row = c.execute("SELECT * FROM feed_comments WHERE id=?", (cid,)).fetchone()
    if not row:
        return h.reply(200, {"ok": True, "removed": 0})
    post_row = c.execute(
        "SELECT uid FROM feed_posts WHERE id=?", (row["post_id"],)
    ).fetchone()
    if row["uid"] != u["id"] and not (post_row and post_row["uid"] == u["id"]):
        raise FeedError(403, "forbidden", "只能删除自己的评论")
    with _lock:
        ids = drop_comment(c, row)
        c.commit()
    n = c.execute(
        "SELECT comments FROM feed_posts WHERE id=?", (row["post_id"],)
    ).fetchone()
    h.reply(200, {"ok": True, "removed": len(ids), "total": n[0] if n else 0})


def drop_comment(c, row):
    """删除一条评论及其下的回复，返回删掉的编号。调用方负责加锁与提交。"""
    cid = row["id"]
    ids = [cid] + [
        x[0]
        for x in c.execute(
            "SELECT id FROM feed_comments WHERE root_id=?", (cid,)
        ).fetchall()
    ]
    for i in ids:
        c.execute("DELETE FROM feed_files WHERE ref=?", ("c:%d" % i,))
        c.execute("DELETE FROM feed_notices WHERE comment_id=?", (i,))
    c.execute(
        "DELETE FROM feed_comments WHERE id IN (%s)" % ",".join("?" * len(ids)), ids
    )
    c.execute(
        "UPDATE feed_posts SET comments=MAX(comments-?,0) WHERE id=?",
        (len(ids), row["post_id"]),
    )
    return ids


def like_comment(h, c, ctx):
    u = ctx["auth"](h)
    b = h.body(strict=True)
    cid = int_arg(b.get("id"))
    row = c.execute("SELECT * FROM feed_comments WHERE id=?", (cid,)).fetchone()
    if not row:
        raise FeedError(404, "comment_missing", "评论已删除")
    on = b.get("on") is True
    with _lock:
        had = c.execute(
            "SELECT 1 FROM feed_comment_likes WHERE comment_id=? AND uid=?",
            (cid, u["id"]),
        ).fetchone()
        if on and not had:
            c.execute("INSERT INTO feed_comment_likes VALUES(?,?)", (cid, u["id"]))
            c.execute("UPDATE feed_comments SET likes=likes+1 WHERE id=?", (cid,))
        elif not on and had:
            c.execute(
                "DELETE FROM feed_comment_likes WHERE comment_id=? AND uid=?",
                (cid, u["id"]),
            )
            c.execute("UPDATE feed_comments SET likes=MAX(likes-1,0) WHERE id=?", (cid,))
        c.commit()
    n = c.execute("SELECT likes FROM feed_comments WHERE id=?", (cid,)).fetchone()[0]
    h.reply(200, {"ok": True, "on": on, "count": n})


def follow(h, c, ctx):
    u = ctx["auth"](h)
    b = h.body(strict=True)
    target = int_arg(b.get("uid"))
    if target == u["id"]:
        raise FeedError(400, "self", "不能关注自己")
    if not c.execute("SELECT 1 FROM users WHERE id=?", (target,)).fetchone():
        raise FeedError(404, "user_missing", "用户不存在")
    on = b.get("on") is True
    with _lock:
        if on:
            cur = c.execute(
                "INSERT OR IGNORE INTO feed_follows VALUES(?,?,?)",
                (u["id"], target, now()),
            )
            if cur.rowcount:
                notify(c, target, u["id"], "follow")
        else:
            c.execute(
                "DELETE FROM feed_follows WHERE uid=? AND target=?", (u["id"], target)
            )
            c.execute(
                "DELETE FROM feed_notices WHERE uid=? AND actor=? AND kind='follow'",
                (target, u["id"]),
            )
        c.commit()
    n = c.execute(
        "SELECT COUNT(*) FROM feed_follows WHERE target=?", (target,)
    ).fetchone()[0]
    h.reply(200, {"ok": True, "on": on, "followers": n})


def user(h, c, ctx):
    me = me_of(h, ctx)
    uid = int_arg(q(h).get("id"))
    r = c.execute("SELECT * FROM users WHERE id=?", (uid,)).fetchone()
    if not r:
        raise FeedError(404, "user_missing", "用户不存在")
    banned = bool(
        c.execute(
            "SELECT 1 FROM bans WHERE uid=? AND (until=0 OR until>?)", (uid, now())
        ).fetchone()
    )
    one = lambda sql, *a: c.execute(sql, a).fetchone()[0]  # noqa: E731
    h.reply(
        200,
        {
            "ok": True,
            "user": {
                "id": r["id"],
                "nickname": r["nickname"],
                "bio": r["bio"],
                "avatarVer": r["avatar_ver"],
                "coverVer": cover_ver(c, uid),
                "created": r["created"],
                "banned": banned,
                "posts": 0 if banned else one("SELECT COUNT(*) FROM feed_posts WHERE uid=?", uid),
                "followers": one("SELECT COUNT(*) FROM feed_follows WHERE target=?", uid),
                "followingCount": one("SELECT COUNT(*) FROM feed_follows WHERE uid=?", uid),
                "likes": one("SELECT COALESCE(SUM(likes),0) FROM feed_posts WHERE uid=?", uid),
                "following": bool(
                    me
                    and c.execute(
                        "SELECT 1 FROM feed_follows WHERE uid=? AND target=?", (me, uid)
                    ).fetchone()
                ),
                "followsMe": bool(
                    me
                    and c.execute(
                        "SELECT 1 FROM feed_follows WHERE uid=? AND target=?", (uid, me)
                    ).fetchone()
                ),
                "me": me == uid,
            },
        },
    )


def user_posts(h, c, ctx):
    me = me_of(h, ctx)
    a = q(h)
    uid = int_arg(a.get("id"))
    cur = cursor_arg(a.get("cursor"))
    ks, args = keyset(cur)
    rows = c.execute(
        f"SELECT p.* FROM feed_posts p WHERE p.uid=? AND p.uid NOT IN {banned_clause()}{ks}"
        " ORDER BY p.created DESC, p.id DESC LIMIT ?",
        (uid,) + args + (PAGE + 1,),
    ).fetchall()
    h.reply(200, page_of(c, rows, me))


def favs(h, c, ctx):
    u = ctx["auth"](h)
    cur = cursor_arg(q(h).get("cursor"))
    # 收藏按收藏时间排序，游标用收藏时间
    ks, args = keyset(cur, alias="f", col="created")
    ks = ks.replace("f.id", "p.id")
    rows = c.execute(
        "SELECT p.*, f.created AS fav_created FROM feed_favs f JOIN feed_posts p ON p.id=f.post_id"
        f" WHERE f.uid=? AND p.uid NOT IN {banned_clause()}{ks}"
        " ORDER BY f.created DESC, p.id DESC LIMIT ?",
        (u["id"],) + args + (PAGE + 1,),
    ).fetchall()
    items = [post_json(c, r, u["id"]) for r in rows[:PAGE]]
    nxt = ""
    if len(rows) > PAGE:
        last = rows[PAGE - 1]
        nxt = f"{last['fav_created']}_{last['id']}"
    h.reply(200, {"ok": True, "posts": items, "cursor": nxt})


def follows(h, c, ctx):
    me = me_of(h, ctx)
    a = q(h)
    uid = int_arg(a.get("id"))
    kind = a.get("kind") or "followers"
    if kind not in ("followers", "following"):
        raise FeedError(400, "bad_kind", "参数不正确")
    before = int_arg(a.get("cursor"), 0)
    col, other = ("uid", "target") if kind == "followers" else ("target", "uid")
    sql = (
        f"SELECT u.id, u.nickname, u.avatar_ver, u.bio, f.created FROM feed_follows f"
        f" JOIN users u ON u.id=f.{col} WHERE f.{other}=?"
    )
    args = [uid]
    if before:
        sql += " AND f.created<?"
        args.append(before)
    rows = c.execute(sql + " ORDER BY f.created DESC LIMIT ?", args + [51]).fetchall()
    out = []
    for r in rows[:50]:
        b = user_brief(r)
        b["bio"] = r["bio"]
        b["following"] = bool(
            me
            and c.execute(
                "SELECT 1 FROM feed_follows WHERE uid=? AND target=?", (me, r["id"])
            ).fetchone()
        )
        out.append(b)
    nxt = str(rows[49]["created"]) if len(rows) > 50 else ""
    h.reply(200, {"ok": True, "users": out, "cursor": nxt})


def notices(h, c, ctx):
    u = ctx["auth"](h)
    before = int_arg(q(h).get("cursor"), 0)
    sql = "SELECT * FROM feed_notices WHERE uid=?"
    args = [u["id"]]
    if before:
        sql += " AND id<?"
        args.append(before)
    rows = c.execute(sql + " ORDER BY id DESC LIMIT ?", args + [PAGE + 1]).fetchall()
    out = []
    for r in rows[:PAGE]:
        item = {
            "id": r["id"],
            "kind": r["kind"],
            "actor": author_of(c, r["actor"]),
            "postId": r["post_id"],
            "commentId": r["comment_id"],
            "text": r["text"],
            "created": r["created"],
            "read": bool(r["read"]),
        }
        if r["post_id"]:
            p = c.execute(
                "SELECT uid, title, excerpt, images FROM feed_posts WHERE id=?",
                (r["post_id"],),
            ).fetchone()
            if p:
                imgs = json.loads(p["images"])
                item["post"] = {
                    "title": p["title"] or p["excerpt"][:30],
                    "cover": imgs[0] if imgs else "",
                    "uid": p["uid"],
                }
        out.append(item)
    nxt = str(rows[PAGE - 1]["id"]) if len(rows) > PAGE else ""
    unread = c.execute(
        "SELECT COUNT(*) FROM feed_notices WHERE uid=? AND read=0", (u["id"],)
    ).fetchone()[0]
    h.reply(200, {"ok": True, "notices": out, "cursor": nxt, "unread": unread})


def unread(h, c, ctx):
    u = ctx["auth"](h)
    n = c.execute(
        "SELECT COUNT(*) FROM feed_notices WHERE uid=? AND read=0", (u["id"],)
    ).fetchone()[0]
    h.reply(200, {"ok": True, "unread": n})


def read_all(h, c, ctx):
    u = ctx["auth"](h)
    c.execute("UPDATE feed_notices SET read=1 WHERE uid=? AND read=0", (u["id"],))
    c.commit()
    h.reply(200, {"ok": True, "unread": 0})


def image(h, c, rest, ctx):
    """/feed/img/{uid}/{name}：只公开仍被喵见帖子或评论引用的图片。"""
    parts = rest.split("/")
    if len(parts) != 2 or not parts[0].isdigit() or not FILE_RE.match(parts[1]):
        raise FeedError(404, "not_found", "图片不存在")
    uid, name = int(parts[0]), parts[1]
    if not c.execute(
        f"SELECT 1 FROM feed_files WHERE uid=? AND name=? AND uid NOT IN {banned_clause()}",
        (uid, name),
    ).fetchone():
        raise FeedError(404, "not_found", "图片不存在")
    p = os.path.join(ctx["data"], "files", str(uid), name)
    if not os.path.exists(p):
        raise FeedError(404, "not_found", "图片不存在")
    with open(p, "rb") as f:
        raw = f.read()
    h.reply(200, raw=raw, ctype=image_type(raw), cache="public, max-age=86400")


def image_type(raw):
    if raw[:4] == b"\x89PNG":
        return "image/png"
    if raw[8:12] == b"WEBP":
        return "image/webp"
    return "image/jpeg"


def upload_cover(h, c, ctx):
    u = ctx["auth"](h)
    b = h.body(strict=True)
    try:
        raw = base64.b64decode(b.get("image") or "", validate=True)
    except Exception:
        raise FeedError(400, "bad_image", "图片格式不正确")
    if not (
        raw[:3] == b"\xff\xd8\xff"
        or raw[:8] == b"\x89PNG\r\n\x1a\n"
        or raw[8:12] == b"WEBP"
    ):
        raise FeedError(400, "bad_image", "仅支持 JPG、PNG、WebP 图片")
    if len(raw) > COVER_LIMIT:
        raise FeedError(413, "too_large", "头图不能超过 3 MB")
    d = os.path.join(ctx["data"], "covers")
    os.makedirs(d, exist_ok=True)
    tmp = os.path.join(d, f"{u['id']}.tmp")
    with open(tmp, "wb") as f:
        f.write(raw)
    os.replace(tmp, os.path.join(d, f"{u['id']}.img"))
    c.execute(
        "INSERT INTO feed_covers(uid, ver) VALUES(?, 1)"
        " ON CONFLICT(uid) DO UPDATE SET ver=ver+1",
        (u["id"],),
    )
    c.commit()
    ver = cover_ver(c, u["id"])
    h.reply(200, {"ok": True, "coverVer": ver})


def remove_cover(h, c, ctx):
    u = ctx["auth"](h)
    p = os.path.join(ctx["data"], "covers", f"{u['id']}.img")
    if os.path.exists(p):
        os.remove(p)
    c.execute("DELETE FROM feed_covers WHERE uid=?", (u["id"],))
    c.commit()
    h.reply(200, {"ok": True, "coverVer": 0})


def cover(h, c, rest, ctx):
    if not rest.isdigit():
        raise FeedError(404, "not_found", "头图不存在")
    p = os.path.join(ctx["data"], "covers", f"{rest}.img")
    if not os.path.exists(p):
        raise FeedError(404, "not_found", "头图不存在")
    with open(p, "rb") as f:
        raw = f.read()
    h.reply(200, raw=raw, ctype=image_type(raw), cache="public, max-age=86400")


def report_limited(uid):
    t = now()
    with _lock:
        hits = [x for x in _report_hits.get(uid, []) if t - x < 3600]
        _report_hits[uid] = hits
        return len(hits) >= REPORT_MAX


def report(h, c, ctx):
    """举报日记、评论或用户：入库等后台处理；同一人对同一对象未处理的举报只记一条。"""
    u = ctx["auth"](h)
    b = h.body(strict=True)
    kind = b.get("kind")
    if kind not in REPORT_KINDS:
        raise FeedError(400, "bad_kind", "参数不正确")
    reason = b.get("reason")
    if reason not in REPORT_REASONS:
        raise FeedError(400, "bad_reason", "请选择举报原因")
    detail = text_arg(b.get("detail"), MAX_REPORT_DETAIL, "detail")
    target = str(b.get("target") or "")
    post_id = ""
    if kind == "post":
        if not POST_ID_RE.match(target):
            raise FeedError(400, "bad_id", "参数不正确")
        r = c.execute("SELECT uid, title, excerpt FROM feed_posts WHERE id=?", (target,)).fetchone()
        if not r:
            raise FeedError(404, "post_missing", "这篇日记已不在喵见")
        owner, post_id = r["uid"], target
        snapshot = (r["title"] or r["excerpt"] or "")[:200]
    elif kind == "comment":
        cid = int_arg(target)
        r = c.execute("SELECT uid, post_id, text FROM feed_comments WHERE id=?", (cid,)).fetchone()
        if not r:
            raise FeedError(404, "comment_missing", "这条评论已删除")
        owner, post_id, target = r["uid"], r["post_id"], str(cid)
        snapshot = (r["text"] or "[图片]")[:200]
    else:
        uid = int_arg(target)
        r = c.execute("SELECT id, nickname FROM users WHERE id=?", (uid,)).fetchone()
        if not r:
            raise FeedError(404, "user_missing", "用户不存在")
        owner, target = r["id"], str(uid)
        snapshot = r["nickname"][:200]
    if owner == u["id"]:
        raise FeedError(400, "self_report", "不能举报自己")
    dup = c.execute(
        "SELECT 1 FROM feed_reports WHERE kind=? AND target=? AND reporter=? AND handled=0",
        (kind, target, u["id"]),
    ).fetchone()
    if dup:
        return h.reply(200, {"ok": True})
    if report_limited(u["id"]):
        raise FeedError(429, "too_fast", "举报过于频繁，请稍后再试")
    with _lock:
        _report_hits.setdefault(u["id"], []).append(now())
        c.execute(
            "INSERT INTO feed_reports(kind, target, owner, post_id, reporter, reason, detail,"
            " snapshot, created) VALUES(?,?,?,?,?,?,?,?,?)",
            (kind, target, owner, post_id, u["id"], reason, detail, snapshot, now()),
        )
        c.commit()
    h.reply(200, {"ok": True})


def delete_user_files(data_dir, uid):
    p = os.path.join(data_dir, "covers", f"{uid}.img")
    if os.path.exists(p):
        os.remove(p)


ROUTES = {
    ("GET", "/latest"): latest,
    ("GET", "/following"): following,
    ("GET", "/topics"): topics,
    ("GET", "/topic"): topic,
    ("GET", "/search"): search,
    ("GET", "/post"): post,
    ("POST", "/publish"): publish,
    ("POST", "/unpublish"): unpublish,
    ("GET", "/mine"): mine,
    ("POST", "/like"): toggle("feed_likes", "likes", "like"),
    ("POST", "/fav"): toggle("feed_favs", "favs", "fav"),
    ("GET", "/comments"): comments,
    ("GET", "/replies"): replies,
    ("POST", "/comment"): add_comment,
    ("POST", "/comment/delete"): delete_comment,
    ("POST", "/comment/like"): like_comment,
    ("POST", "/follow"): follow,
    ("GET", "/user"): user,
    ("GET", "/user/posts"): user_posts,
    ("GET", "/favs"): favs,
    ("GET", "/follows"): follows,
    ("GET", "/notices"): notices,
    ("GET", "/unread"): unread,
    ("POST", "/notices/read"): read_all,
    ("POST", "/cover"): upload_cover,
    ("POST", "/cover/delete"): remove_cover,
    ("POST", "/report"): report,
}
