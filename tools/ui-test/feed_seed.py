#!/usr/bin/env python3
"""喵见联调用的隔离测试数据：在指定数据目录建三个账号、几篇带图日记、评论、关注与消息。

用法：MJ_DATA=/tmp/xxx python3 feed_seed.py <测试图片目录>
只写入 MJ_DATA 指向的测试库，不碰线上数据。
"""

import base64
import hashlib
import json
import os
import shutil
import sys
import time

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "..", "server"))
import server  # noqa: E402
import feed  # noqa: E402

server.init_db()
c = server.db()
img_dir = sys.argv[1]
imgs = sorted(f for f in os.listdir(img_dir) if f.endswith(".jpg"))[:12]
now = int(time.time())
users = [
    (1, "tester@miaoji.test", "测试喵", "写日记的第 100 天"),
    (2, "juzi@miaoji.test", "小橘子", "爱拍天空和猫"),
    (3, "mo@miaoji.test", "墨墨", "城市漫步记录者"),
]
for uid, email, nick, bio in users:
    c.execute(
        "INSERT OR REPLACE INTO users(id,email,pw,nickname,bio,avatar_ver,created) VALUES(?,?,?,?,?,0,?)",
        (uid, email, server.hash_pw("miaotest123"), nick, bio, now - 86400 * 30),
    )


def put_file(uid, name):
    d = os.path.join(server.DATA, "files", str(uid))
    os.makedirs(d, exist_ok=True)
    shutil.copy(os.path.join(img_dir, name), os.path.join(d, name))


# 头像：用测试图当头像
for uid, i in [(2, 3), (3, 7)]:
    shutil.copy(os.path.join(img_dir, imgs[i]), os.path.join(server.DATA, "avatars", f"{uid}.img"))
    c.execute("UPDATE users SET avatar_ver=1 WHERE id=?", (uid,))

posts = [
    (2, "n-sky", "傍晚的天空", "下班路上抬头，整片天都是橘粉色的。停下来拍了好几张，风也刚刚好。\n\n![](%s)\n\n希望明天也是好天气。", [imgs[0], imgs[1]], ["天空", "日常"]),
    (3, "n-walk", "城南小巷漫步", "周末沿着老城区走了三公里，发现一家只卖手冲的小店。\n\n![](%s)", [imgs[2]], ["城市漫步", "咖啡"]),
    (2, "n-cat", "", "今天猫咪第一次自己跳上书桌，把我的笔记本当成了床。", [], ["猫咪"]),
    (3, "n-read", "读书笔记：小王子", "“正是你为你的玫瑰花费的时间，才使你的玫瑰变得如此重要。”\n\n重读一遍，还是会在这里停很久。", [], ["读书"]),
    (2, "n-rain", "雨天", "下了一整天雨，窝在家里整理照片。\n\n![](%s)", [imgs[4]], ["日常", "天空"]),
    (3, "n-food", "自己做的晚饭", "番茄牛腩炖了两个小时。\n\n![](%s)", [imgs[5]], ["美食"]),
]
for i, (uid, nid, title, body, pimgs, tops) in enumerate(posts):
    for n in pimgs:
        put_file(uid, n)
    b = body % tuple(pimgs[:1]) if "%s" in body else body
    pid = "seedpost%04d" % i
    t = now - (len(posts) - i) * 3600
    c.execute(
        "INSERT OR REPLACE INTO feed_posts(id,uid,note_id,title,body,excerpt,images,cover_ratio,topics,note_created,created,updated)"
        " VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",
        (pid, uid, nid, title, b, b.replace("\n", " ")[:200].split("![](")[0].strip(), json.dumps(pimgs), 0.75 if i % 2 == 0 else 1.33, json.dumps(tops, ensure_ascii=False), t, t, t),
    )
    for tp in tops:
        c.execute("INSERT OR REPLACE INTO feed_topics VALUES(?,?,?)", (pid, tp, t))
    feed.set_files(c, uid, "p:" + pid, pimgs)
# 关注、点赞、评论与消息
c.execute("INSERT OR IGNORE INTO feed_follows VALUES(1,2,?)", (now - 500,))
c.execute("INSERT OR IGNORE INTO feed_follows VALUES(3,1,?)", (now - 400,))
c.execute("INSERT OR IGNORE INTO feed_likes VALUES('seedpost0000',1,?)", (now,))
c.execute("UPDATE feed_posts SET likes=3 WHERE id='seedpost0000'")
cur = c.execute(
    "INSERT INTO feed_comments(post_id,uid,root_id,reply_to,reply_uid,text,images,created) VALUES('seedpost0000',3,0,0,0,'这颜色太美了！在哪里拍的？','[]',?)",
    (now - 1200,),
)
root = cur.lastrowid
c.execute(
    "INSERT INTO feed_comments(post_id,uid,root_id,reply_to,reply_uid,text,images,created) VALUES('seedpost0000',2,?,?,3,'就在公司楼下的天桥上～','[]',?)",
    (root, root, now - 1100),
)
c.execute("UPDATE feed_posts SET comments=2 WHERE id='seedpost0000'")
feed.notify(c, 1, 3, "follow")
c.commit()
print("seeded", len(posts), "posts")
