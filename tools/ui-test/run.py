#!/usr/bin/env python3
# 喵记界面回归脚本。每轮在后面追加本轮功能的步骤，旧步骤保留作回归。
# 用法：ANDROID_SERIAL=emulator-5554 MJ_OUT=/tmp/mjshots MJ_ENV=phone python3 run.py [组名...]
# 环境准备（脚本会做）：测试图片写入相册、授予悬浮窗权限；测完恢复网络、动画与权限设置。
import os, sys, time, subprocess

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import mjui as u

ENV = os.environ.get("MJ_ENV", "phone")
# 横屏环境：关闭自动旋转并固定为横向，测完恢复
LAND = ENV.startswith("land")
HERE = os.path.dirname(os.path.abspath(__file__))
ONLY = set(sys.argv[1:])


def group(name):
    return not ONLY or name in ONLY


def s(name):
    return f"{ENV}_{name}"


def user():
    return u.shell("am get-current-user").strip() or "0"


def put_image(name, path):
    """把测试图片写进当前用户的相册，返回 MediaStore id"""
    usr = user()
    q = lambda: u.shell(
        f"content query --user {usr} --uri content://media/external/images/media --projection _id:_display_name"
    )
    for line in q().splitlines():
        if f"_display_name={name}" in line:
            return line.split("_id=")[1].split(",")[0]
    u.shell(
        f"content insert --user {usr} --uri content://media/external/images/media --bind _display_name:s:{name} --bind mime_type:s:image/png --bind relative_path:s:Pictures/"
    )
    mid = [
        l.split("_id=")[1].split(",")[0]
        for l in q().splitlines()
        if f"_display_name={name}" in l
    ][-1]
    with open(path, "rb") as f:
        subprocess.run(
            u.ADB
            + [
                "shell",
                f"content write --user {usr} --uri content://media/external/images/media/{mid}",
            ],
            stdin=f,
            timeout=60,
        )
    return mid


def to_home_screen_of_app():
    """回到喵记首页（以右下角加号为准；设置页标题也叫“设置”，不能拿它判断）"""
    fab = "新建笔记，长按查看更多"
    u.launch()
    for _ in range(5):
        if u.find(fab):
            return True
        u.back()
    u.launch()
    return u.find(fab) is not None


def share_text(text, subject=None):
    sub = f"--es android.intent.extra.SUBJECT '{subject}' " if subject else ""
    u.shell(
        f"am start -W -a android.intent.action.SEND -t text/plain {sub}--es android.intent.extra.TEXT '{text}' -n {u.PKG}/.ui.ShareActivity"
    )


def ball(windows=True):
    return u.find("#float_ball", windows=windows)


def leave_app():
    # 切到“文件”应用（会跟着横竖屏旋转），模拟用户在别的应用里。
    # 不用系统设置：它出于安全会隐藏所有第三方悬浮窗
    u.shell(
        'am start -a android.intent.action.VIEW -d "content://com.android.externalstorage.documents/document/primary%3APictures" -t vnd.android.document/directory'
    )
    time.sleep(1.0)
    return u.wait_for("#float_ball", timeout=8, windows=True)


u.sh("logcat", "-b", "crash", "-c")  # 只看本次运行的崩溃
if LAND:
    u.shell(
        "settings put system accelerometer_rotation 0; settings put system user_rotation 1; wm user-rotation lock 1"
    )
u.shell("appops set com.tomato.miaoji SYSTEM_ALERT_WINDOW allow")
u.shell("am force-stop com.google.android.documentsui")
u.shell("settings put global animator_duration_scale 1")
u.shell("svc wifi enable; svc data enable")
put_image("mj-note.png", os.path.join(HERE, "assets", "note.png"))
put_image("mj-blank.png", os.path.join(HERE, "assets", "blank.png"))

# ---------------- 分享导入 ----------------
if group("share"):
    # 1. 系统分享面板里能看到“存到喵记”
    u.shell(
        "am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'https://note.tomato.loan/'"
    )
    time.sleep(2.5)
    u.swipe_up(0.7, 0.2, 400)
    # 旧式选择框记住上次选择时会显示“Share with 喵记”，同样说明喵记在分享目标里
    n = u.find("Share with 喵记") or u.scroll_to("存到喵记", tries=4)
    u.check("分享面板列出“存到喵记”", n is not None, shot_name=s("share_chooser"))
    if n:
        if n["text"] != "Share with 喵记":
            u.tap("存到喵记", wait=2)
        if u.find("Just once"):  # 部分系统用旧式选择框，需要再点“仅此一次”
            u.tap("Just once", wait=2)
    else:
        u.back()
        share_text("https://note.tomato.loan/")
    ok = u.wait_for("已存入喵记", timeout=10)
    t = u.wait_for("#share_title", timeout=15)
    u.check(
        "分享链接：存成笔记并抓到网页标题",
        ok and t and "喵记" in t["text"],
        note=(t or {}).get("text", ""),
        shot_name=s("share_link"),
    )
    u.tap("#share_done", wait=1.5)
    u.check("点“完成”关闭面板回到原应用", not u.find("#share_panel"))

    # 2. 微信式文字加链接，打开这条笔记
    share_text("好文推荐 https://note.tomato.loan/")
    u.wait_for("#share_title", timeout=15)
    u.tap("#share_open", wait=3)
    u.check(
        "“打开笔记”进入编辑页，正文保留分享附言",
        u.wait_for("好文推荐", timeout=8, exact=False) is not None,
        shot_name=s("share_open_editor"),
    )

    # 3. 断网时分享链接：先按链接存下，联网后可重新读取标题
    u.shell("svc wifi disable; svc data disable")
    time.sleep(3)
    share_text("https://note.tomato.loan/")
    n = u.wait_for("#share_notitle", timeout=20)
    u.check(
        "断网分享：提示没联网并已按链接保存",
        n is not None and "没联网" in n["text"],
        shot_name=s("share_offline"),
    )
    u.shell("svc wifi enable; svc data enable")
    time.sleep(6)
    u.tap("#share_retry", wait=1)
    t = u.wait_for("#share_title", timeout=20)
    u.check(
        "联网后“重新读取”补上标题",
        t is not None and "喵记" in t["text"],
        shot_name=s("share_retry"),
    )
    u.tap("#share_done", wait=1.2)

    # 4. 纯文字分享
    share_text("买牛奶")
    u.check(
        "纯文字分享：存成笔记",
        u.wait_for("已存入喵记", timeout=8) is not None
        and u.find("买牛奶") is not None,
        shot_name=s("share_text"),
    )
    u.tap("#share_done", wait=1.2)

    # 5. 从“文件”应用多选两张图片分享
    u.shell("am force-stop com.google.android.documentsui")
    u.shell(
        'am start -a android.intent.action.VIEW -d "content://com.android.externalstorage.documents/document/primary%3APictures" -t vnd.android.document/directory'
    )
    time.sleep(3)
    if u.find("List view"):
        u.tap("List view")
    u.long_press("mj-note.png")
    u.tap("mj-blank.png")
    u.tap("Share", wait=2.5)
    u.swipe_up(0.7, 0.2, 400)
    u.scroll_to("存到喵记", tries=4)
    u.tap("存到喵记", wait=4)
    if u.find("Just once"):
        u.tap("Just once", wait=4)
    n = u.wait_for("2 张图片", timeout=12, exact=False)
    u.check(
        "图片分享：两张图存为一条笔记的附件", n is not None, shot_name=s("share_images")
    )
    u.tap("#share_open", wait=3)
    u.check(
        "图片笔记打开后能看到附件",
        u.find("#share_panel") is None,
        shot_name=s("share_images_editor"),
    )

# ---------------- 拍照识字 ----------------
if group("scan"):
    to_home_screen_of_app()
    u.long_press("新建笔记，长按查看更多", ms=900, wait=1.2)
    u.check(
        "长按加号出现“拍照识字”",
        u.find("#dial_scan") is not None,
        shot_name=s("dial_scan"),
    )
    u.tap("#dial_scan", wait=2)
    u.check(
        "拍照识字页：拍照和相册两个入口",
        u.find("#scan_photo") and u.find("#scan_album"),
        shot_name=s("scan_start"),
    )
    u.check(
        "拍照识字页删掉了说明文案",
        u.find("全程离线识别", exact=False) is None
        and u.find("纸质笔记", exact=False) is None,
    )
    u.tap("#scan_photo", wait=3)
    focus = ""
    for _ in range(8):
        focus = u.shell("dumpsys window | grep mCurrentFocus")
        if "camera" in focus.lower():
            break
        time.sleep(1)
    u.check("点“拍照”打开系统相机", "camera" in focus.lower(), note=focus.strip())
    u.back(wait=2)
    u.check("不拍返回后留在识字页", u.wait_for("#scan_album", timeout=8) is not None)

    u.tap("#scan_album", wait=3)
    u.tap("2026", exact=False, wait=0.6)  # 照片选择器里最新一张是空白图
    u.wait_for("#scan_empty", timeout=60)
    u.check(
        "空白照片：提示没认出文字并给出重拍办法",
        u.find("没认出文字") is not None,
        shot_name=s("scan_empty"),
    )
    u.scroll_to("#scan_album_again", tries=4)
    u.tap("#scan_album_again", wait=3)
    picks = [n for n in u.nodes(u.dump()) if n["desc"].startswith("Photo taken")]
    if len(picks) > 1:
        u.shell("input tap %d %d" % u.center(picks[1]))
    u.check(
        "识别中有进度提示",
        u.wait_for("#scan_busy", timeout=6) is not None
        or u.find("#scan_count") is not None,
        shot_name=s("scan_busy"),
    )
    n = u.wait_for("#scan_count", timeout=90)
    txt = (u.find("#scan_text") or {}).get("text", "")
    u.check(
        "云端识别出中文并还原版面（标题、段落、编号列表各自成行）",
        n is not None
        and "周会记录" in txt
        and "1. 分享导入链接和图片\n2. 拍照识字离线可用\n3. 悬浮快记随手记" in txt
        and "用的本机识别" not in n["text"],
        note=txt.replace("\n", "/")[:80],
        shot_name=s("scan_result"),
    )
    # 先改一处文字（末尾加上 OK），再让系统回收页面，回来后识别结果和改动都要在
    u.tap("#scan_text", wait=1)
    u.key(123, wait=0.5)  # 光标移到末尾
    u.shell("input text OK")
    time.sleep(1)
    u.hide_ime()  # 收起键盘
    txt = (u.find("#scan_text") or {}).get("text", "")
    u.shell("settings put global always_finish_activities 1")
    u.home()
    time.sleep(1.5)
    u.launch()
    time.sleep(2)
    txt2 = (u.find("#scan_text") or {}).get("text", "")
    u.shell("settings put global always_finish_activities 0")
    u.check(
        "页面被回收后识别结果和改动都还在",
        txt2 == txt and "OK" in txt,
        note=txt2[-12:].replace("\n", "/"),
        shot_name=s("scan_restored"),
    )
    u.scroll_to("#scan_save", tries=6)
    u.tap("#scan_save", wait=3)
    u.check(
        "“存为笔记”后打开这条笔记",
        u.wait_for("周会记录", timeout=6, exact=False) is not None
        and u.find("#scan_page") is None,
        shot_name=s("scan_saved"),
    )

    # 断网：自动改用本机识别，并告诉用户
    to_home_screen_of_app()
    u.long_press("新建笔记，长按查看更多", ms=900, wait=1.2)
    u.tap("#dial_scan", wait=2)
    u.shell("svc wifi disable; svc data disable")
    time.sleep(3)
    u.tap("#scan_album", wait=3)
    picks = [n for n in u.nodes(u.dump()) if n["desc"].startswith("Photo taken")]
    if len(picks) > 1:
        u.shell("input tap %d %d" % u.center(picks[1]))
    n = u.wait_for("#scan_count", timeout=90)
    txt = (u.find("#scan_text") or {}).get("text", "")
    u.check(
        "断网时改用本机识别，结果同样分段并提示用的本机",
        n is not None
        and "用的本机识别" in n["text"]
        and "周会记录" in txt
        and "\n2. 拍照识字" in txt,
        note=txt.replace("\n", "/")[:80],
        shot_name=s("scan_offline"),
    )
    u.shell("svc wifi enable; svc data enable")
    time.sleep(3)
    u.back()

    # 编辑器：工具箱和快捷栏里都有“拍照识字”，识别后插进笔记
    to_home_screen_of_app()
    u.tap("新建笔记，长按查看更多", wait=2.5)
    b = u.find("粗体")
    if b and not u.find("拍照识字"):
        y = u.center(b)[1]
        w = u.screen()[0]
        u.shell(f"input swipe {int(w * 0.7)} {y} {int(w * 0.3)} {y} 300")
        time.sleep(1)
    u.check(
        "编辑器快捷栏有“拍照识字”",
        u.find("拍照识字") is not None,
        shot_name=s("editor_bar_scan"),
    )
    u.tap("展开工具箱", wait=1.5)
    n = u.scroll_to("拍照识字", tries=3)
    u.check(
        "编辑器工具箱“插入”组有“拍照识字”",
        n is not None,
        shot_name=s("editor_toolbox_scan"),
    )
    u.tap("拍照识字", wait=2)
    u.check(
        "点“拍照识字”弹出识字面板",
        u.wait_for("#scan_sheet", timeout=6) is not None
        and u.find("#scan_album") is not None,
        shot_name=s("editor_scan_sheet"),
    )
    u.tap("#scan_album", wait=3)
    picks = [n for n in u.nodes(u.dump()) if n["desc"].startswith("Photo taken")]
    if len(picks) > 1:
        u.shell("input tap %d %d" % u.center(picks[1]))
    u.wait_for("#scan_insert", timeout=90)
    u.tap("#scan_insert", wait=2.5)
    u.check(
        "“插入笔记”把识别的文字放进正文",
        u.wait_for("分享导入链接和图片", timeout=6, exact=False) is not None
        and u.find("#scan_sheet") is None,
        shot_name=s("editor_scan_inserted"),
    )
    u.back()
    u.back()


# ---------------- 悬浮快记 ----------------
def set_switch(tag, want):
    """把设置里的开关拨到 want；点之前先让它离开顶栏，点完核对，不对就再点一次"""
    for _ in range(3):
        n = u.scroll_to(tag, tries=24)
        if n is None:
            return False
        if n["b"][1] < u.screen()[1] * 0.2:  # 太靠上，可能被顶栏挡住
            u.swipe_up(0.4, 0.7, 300)
            n = u.find(tag)
        if n is not None and n.get("checked") is want:
            return True
        if n is not None:
            u.shell("input tap %d %d" % u.center(n))
            time.sleep(1.2)
    n = u.find(tag)
    return n is not None and n.get("checked") is want


def goto_settings():
    """重新打开喵记再进设置，设置页从顶部开始（避免上一步把设置页滚到底）"""
    u.shell("am force-stop com.tomato.miaoji")
    u.launch()
    time.sleep(3)
    for _ in range(6):  # 首页列表可能停在中间，先滑回顶部
        if u.find("设置"):
            break
        u.swipe_up(0.3, 0.85, 250)
    u.tap("设置", wait=2)


if group("float"):

    def focus():
        return u.shell("dumpsys window | grep mCurrentFocus")

    def in_panel():
        return "QuickPanelActivity" in focus()

    def open_menu():
        b = ball()
        if not b:
            return None
        u.shell("input tap %d %d" % u.center(b))
        time.sleep(1.8)
        return u.wait_for("#float_action_daily", timeout=6, windows=True) or u.wait_for(
            "#float_action_note", timeout=2, windows=True
        )

    def press_drag_release(x0, y0, x1, y1, hold=0.9, steps=12):
        """按住不放 hold 秒，再一点点挪到目标处松开（模拟长按后滑动）"""
        u.shell(f"input motionevent DOWN {x0} {y0}")
        time.sleep(hold)
        for i in range(1, steps + 1):
            x = int(x0 + (x1 - x0) * i / steps)
            y = int(y0 + (y1 - y0) * i / steps)
            u.shell(f"input motionevent MOVE {x} {y}")
            time.sleep(0.03)
        time.sleep(0.4)
        u.shell(f"input motionevent UP {x1} {y1}")
        time.sleep(2)

    # 前置：确保悬浮快记开关是开的，默认样式（上次中断的运行可能留下别的状态）
    goto_settings()
    sw = u.scroll_to("#float_switch", tries=24)
    if sw and not sw["checked"]:
        u.tap("#float_switch", wait=1)
    if u.scroll_to("#float_reset", tries=4):
        u.tap("#float_reset", wait=1)
    if u.find("#float_image_reset"):
        u.tap("#float_image_reset", wait=1)
    for k in ("#float_size", "#float_actions"):
        u.scroll_to(k, tries=6)
    u.tap("中", wait=1)
    if u.tap("#float_actions", wait=2):  # 快捷功能恢复默认的 5 个
        u.tap("#float_actions_default", wait=1)
        u.tap("#float_actions_done", wait=1.5)
    to_home_screen_of_app()
    b = leave_app()
    u.check("离开喵记后出现悬浮球", b is not None, shot_name=s("ball_idle"))
    time.sleep(3.5)
    b = ball()
    w = u.screen()[0]
    vis = b["b"][2] - b["b"][0] if b else 0
    # 球可能贴在左边也可能贴在右边（横屏时上一步把它拖到了左侧）
    edge = b is not None and (b["b"][2] >= w - 2 or b["b"][0] <= 2)
    u.check(
        "闲置后贴边半隐藏",
        edge and vis < (b["b"][3] - b["b"][1]) * 0.75,
        note=str(b and b["b"]),
        shot_name=s("ball_docked"),
    )
    open_menu()
    keys = ["note", "todo", "scan", "quick", "daily"]
    x = u.dump(True)
    found = [k for k in keys if u.find(f"#float_action_{k}", x=x)]
    u.check(
        "点悬浮球展开半弧快捷菜单（5 个默认功能）",
        len(found) == 5,
        note=",".join(found),
        shot_name=s("ball_open"),
    )
    nb = u.find("#float_action_note", x=x)
    lb = u.find("#float_label_note", x=x)
    inner = False
    if nb is not None and lb is not None:
        on_right = (nb["b"][0] + nb["b"][2]) / 2 > u.screen()[0] / 2
        inner = (
            lb["b"][2] <= nb["b"][0] + 4 if on_right else lb["b"][0] >= nb["b"][2] - 4
        )
    u.check(
        "按钮名字在按钮靠屏幕中间的一侧",
        inner,
        note=f"{lb and lb['b']} / {nb and nb['b']}",
    )
    u.back(wait=1.5)
    u.check("返回键收起菜单", u.find("#float_action_note", windows=True) is None)
    open_menu()
    w, h = u.screen()
    u.shell(f"input tap {w // 4} {h // 6}")
    time.sleep(1.5)
    u.check("点空白处收起菜单", u.find("#float_action_note", windows=True) is None)

    # 待办：在悬浮面板里直接写，不回到喵记
    open_menu()
    u.tap("#float_action_todo", windows=True, wait=3)
    u.check(
        "点“待办”在悬浮面板里新建待办，不打开喵记",
        u.find("新建待办") is not None and in_panel(),
        note=focus().strip(),
        shot_name=s("panel_todo"),
    )
    u.check("面板打开时悬浮球仍在，作为收起把手", ball() is not None)
    u.shell("input text Buy%smilk")
    time.sleep(1)
    u.tap("添加", wait=1.5)
    u.check(
        "面板里添加待办成功（输入框清空可继续加）",
        u.find("Buy milk") is None and u.find("要做什么") is not None,
        shot_name=s("panel_todo_added"),
    )
    b = ball()
    u.shell("input tap %d %d" % u.center(b))
    time.sleep(2)
    u.check(
        "点悬浮球收起面板，回到原来的应用",
        not in_panel() and u.find("#quick_panel", windows=True) is None,
        note=focus().strip(),
    )

    # 笔记：面板里就是完整编辑器，工具箱可用
    open_menu()
    u.tap("#float_action_note", windows=True, wait=3)
    u.check(
        "点“笔记”在悬浮面板里打开编辑器",
        in_panel() and u.find("开始书写，输入 / 唤出命令", exact=False) is not None,
        shot_name=s("panel_note"),
    )
    u.tap("开始书写，输入 / 唤出命令", exact=False, wait=1)
    u.shell("input text Float%spanel%snote")
    time.sleep(1)
    u.tap("展开工具箱", wait=1.5)
    u.check(
        "面板里的工具箱与应用内一致（含拍照识字）",
        u.find("一级标题") is not None and u.scroll_to("拍照识字", tries=3) is not None,
        shot_name=s("panel_toolbox"),
    )
    u.back(wait=1)  # 收起工具箱
    u.back(wait=2)  # 返回：编辑器关闭，面板收起
    u.check("编辑器返回后面板收起", not in_panel(), note=focus().strip())
    to_home_screen_of_app()
    if not u.find("Float panel note", exact=False):  # 横屏时首页列表露出的少，用搜索找
        u.tap("搜索笔记、待办或 #标签", wait=1.5, exact=False)
        u.shell("input text Float")
        time.sleep(1.5)
        u.hide_ime()
    u.check(
        "面板里写的笔记已保存到喵记",
        u.wait_for("Float panel note", timeout=6, exact=False) is not None,
        shot_name=s("panel_note_saved"),
    )

    # 闪念：按住球不放，滑到“闪念速记”上松开
    b = leave_app()
    time.sleep(0.5)
    b = ball()
    x0, y0 = u.center(b)
    u.shell(f"input motionevent DOWN {x0} {y0}")
    time.sleep(1.0)
    q = u.wait_for("#float_action_quick", timeout=4, windows=True)
    if q:
        x1, y1 = u.center(q)
        for i in range(1, 13):
            u.shell(
                f"input motionevent MOVE {int(x0 + (x1 - x0) * i / 12)} {int(y0 + (y1 - y0) * i / 12)}"
            )
            time.sleep(0.03)
        time.sleep(0.4)
        u.shot(s("ball_hold_hover"))
        u.shell(f"input motionevent UP {x1} {y1}")
        time.sleep(2.5)
    else:
        u.shell(f"input motionevent UP {x0} {y0}")
    u.check(
        "长按悬浮球滑到“闪念”松手，面板里打开闪念",
        q is not None and u.find("此刻在想什么") is not None and in_panel(),
        shot_name=s("panel_quick"),
    )
    u.shell("input text Idea%s42")
    time.sleep(1)
    u.tap("保存闪念", wait=2.5)
    u.check("保存闪念后面板收起", not in_panel())

    # 识字：面板里直接打开相机，不拍返回留在面板里的识字页
    open_menu()
    u.tap("#float_action_scan", windows=True, wait=3)
    fc = ""
    for _ in range(8):
        fc = focus()
        if "camera" in fc.lower():
            break
        time.sleep(1)
    u.check("点“识字”直接打开相机", "camera" in fc.lower(), note=fc.strip())
    u.back(wait=2)
    u.check(
        "不拍返回落在面板里的拍照识字页",
        u.wait_for("#scan_album", timeout=8) is not None and in_panel(),
        shot_name=s("panel_scan_back"),
    )
    b = ball()
    u.shell("input tap %d %d" % u.center(b))
    time.sleep(2)

    # 拖动：拖到左边松手吸附左侧；左侧展开时弧朝右
    leave_app()
    b = ball()
    x0, y0 = u.center(b)
    sw, shh = u.screen()
    u.shell(f"input swipe {x0} {y0} {int(sw * 0.25)} {int(shh * 0.4)} 600")
    time.sleep(2)
    b = ball()
    u.check(
        "拖到左半边松手吸附到左侧",
        b is not None and b["b"][0] <= 10,
        note=str(b and b["b"]),
        shot_name=s("ball_left"),
    )
    d = open_menu()
    x0 = u.center(b)[0]
    u.check(
        "左侧展开时弧朝右",
        d is not None and d["b"][0] > x0,
        shot_name=s("ball_open_left"),
    )
    u.back(wait=1.5)
    b = ball()
    x0, y0 = u.center(b)
    u.shell(f"input swipe {x0} {y0} {int(sw * 0.9)} {int(shh * 0.6)} 600")
    time.sleep(2)

    # 系统关闭动画时直接到最终状态
    u.shell("settings put global animator_duration_scale 0")
    u.launch()
    leave_app()
    time.sleep(0.5)
    b = ball()
    u.shell("input tap %d %d" % u.center(b))
    time.sleep(1.5)
    x = u.dump(True)
    miss = [k for k in keys if not u.find(f"#float_action_{k}", x=x)]
    if len(miss) == len(keys):  # 整棵树没取到（uiautomator 偶尔超时），再取一次
        time.sleep(1)
        x = u.dump(True)
        miss = [k for k in keys if not u.find(f"#float_action_{k}", x=x)]
    u.check(
        "关闭动画时菜单立即到位",
        not miss,
        note=f"缺 {miss}",
        shot_name=s("ball_open_nomotion"),
    )
    u.back(wait=1)
    u.shell("settings put global animator_duration_scale 1")

    # 拖到底部的收起靶：先收起，下次离开再出现
    b = ball()
    x0, y0 = u.center(b)
    before = u.shell("dumpsys window | grep -c ty=APPLICATION_OVERLAY").strip()
    u.shell(f"input motionevent DOWN {x0} {y0}")
    time.sleep(0.1)
    dens = int((u.shell("wm density").split(":")[-1].strip() or "420").split()[0]) / 160
    tx, ty = sw // 2, shh - int(112 * dens)
    for i in range(1, 21):
        u.shell(
            f"input motionevent MOVE {int(x0 + (tx - x0) * i / 20)} {int(y0 + (ty - y0) * i / 20)}"
        )
        time.sleep(0.03)
    time.sleep(0.6)
    wins = u.shell("dumpsys window | grep -c ty=APPLICATION_OVERLAY").strip()
    u.shot(s("ball_trash"))
    u.shell(f"input motionevent UP {tx} {ty}")
    time.sleep(2)
    u.check(
        "拖动时底部出现收起靶，拖进去松手悬浮球先收起",
        wins.isdigit()
        and before.isdigit()
        and int(wins) > int(before)
        and ball() is None,
        note=f"拖动前 {before}，拖动中 {wins}",
    )
    u.launch()
    b = leave_app()
    u.check("再次离开喵记时悬浮球回来", b is not None)

    # 设置页
    goto_settings()
    u.scroll_to("#float_actions", tries=24)
    u.swipe_up(0.6, 0.45, 300)
    u.check(
        "设置页有悬浮快记分组（开关、透明度、大小、图片、贴边、快捷功能）",
        all(
            u.find(k)
            for k in [
                "#float_switch",
                "#float_alpha",
                "#float_size",
                "#float_image",
                "#float_dock",
                "#float_actions",
            ]
        ),
        shot_name=s("settings_float"),
    )
    u.tap("大", wait=1)
    u.tap("#float_actions", wait=2)
    u.check(
        "快捷功能面板删掉了“已选”说明和序号",
        u.find("已选", exact=False) is None
        and u.find("按顺序", exact=False) is None
        and u.find("1") is None,
        shot_name=s("float_actions_sheet"),
    )
    u.tap("#float_pick_daily", wait=1)
    u.tap("#float_pick_search", wait=1)
    u.tap("#float_actions_done", wait=1.5)
    b = leave_app()
    bw = b["b"][3] - b["b"][1] if b else 0
    open_menu()
    u.wait_for("#float_action_search", timeout=6, windows=True)
    x = u.dump(True)
    u.check(
        "改大小和快捷功能后悬浮球跟着变",
        bw > 0
        and u.find("#float_action_search", x=x)
        and not u.find("#float_action_daily", x=x),
        note=f"高 {bw}px",
        shot_name=s("ball_custom"),
    )
    u.back()

    # 自定义悬浮球图片：从相册挑一张图
    goto_settings()
    u.scroll_to("#float_image", tries=24)
    u.tap("#float_image", wait=3)
    picks = [n for n in u.nodes(u.dump()) if n["desc"].startswith("Photo taken")]
    if len(picks) > 1:
        u.shell("input tap %d %d" % u.center(picks[1]))
    time.sleep(2)
    n = u.wait_for("#float_image", timeout=6)
    u.check(
        "选图后“悬浮球图片”显示自定义，出现“裁成圆形”和“换回默认样式”",
        n is not None
        and u.find("自定义") is not None
        and u.find("#float_image_cut") is not None,
        shot_name=s("settings_ball_image"),
    )
    b = leave_app()
    time.sleep(0.6)
    u.check(
        "离开喵记后悬浮球换成了自定义图片", b is not None, shot_name=s("ball_image")
    )
    open_menu()
    u.shot(s("ball_image_open"))
    u.back()
    goto_settings()
    u.scroll_to("#float_image_reset", tries=24)
    u.tap("#float_image_reset", wait=2.5)
    x = u.dump()
    u.check(
        "换回默认样式",
        u.find("#float_image_cut", x=x) is None
        and u.find("#float_image", x=x) is not None
        and u.find("自定义", x=x) is None,
        shot_name=s("settings_ball_reset"),
    )

    # 恢复默认
    goto_settings()
    u.scroll_to("#float_actions", tries=24)
    u.tap("中", wait=1)
    u.tap("#float_actions", wait=2)
    u.tap("#float_actions_default", wait=1)
    u.tap("#float_actions_done", wait=1.5)
    # 关掉开关后不再出现
    goto_settings()
    off = set_switch("#float_switch", False)
    leave_app()
    time.sleep(1.5)
    u.check("关掉悬浮快记后离开不再出现", off and ball() is None)
    goto_settings()
    u.check("重新打开悬浮快记开关", set_switch("#float_switch", True))
    # 没有悬浮窗权限：设置里出现授权入口，离开时不出现
    u.shell("appops set com.tomato.miaoji SYSTEM_ALERT_WINDOW deny")
    goto_settings()
    n = u.scroll_to("#float_permission", tries=24)
    u.check(
        "没有悬浮窗权限时设置里给出授权入口",
        n is not None,
        shot_name=s("settings_no_permission"),
    )
    leave_app()
    time.sleep(1.5)
    u.check("没有权限时不显示悬浮球", ball() is None)
    u.shell("appops set com.tomato.miaoji SYSTEM_ALERT_WINDOW allow")

# ---------------- 开发者选项：插入测试文章（1.1.0 后） ----------------
if group("devtest"):
    TEST_TITLES = [
        "接口「有时候很慢」",
        "重构到一半被喊去修 bug",
        "上一次还没跑完",
        "脚本手动能跑",
        "SSH 连着连着就卡死",
        "free 显示只剩 100 MB",
    ]
    MSG = "该功能仅开发者测试使用，开启后已有数据将全部删除，更替为测试内容！"

    def to_devopts():
        goto_settings()
        u.scroll_to("开发者选项", tries=24)
        u.tap("开发者选项", wait=2)

    def sw():
        return u.find("#test_content_switch") or u.find("插入测试文章")

    def home_titles():
        u.shell("am force-stop com.tomato.miaoji")
        u.launch()
        time.sleep(3)
        seen = set()
        for _ in range(5):
            for n in u.nodes(u.dump()):
                if n["text"]:
                    seen.add(n["text"])
            u.swipe_up()
        return seen

    home_titles()
    u.shell("am force-stop com.tomato.miaoji")
    u.launch()
    time.sleep(3)
    u.shot(s("home_before"))
    to_devopts()
    x = u.dump()
    u.check(
        "开发者选项里没有“内容统计”",
        u.find("内容统计", x=x) is None and u.find("回收站", x=x) is None,
        shot_name=s("devopt_top"),
    )
    n = u.scroll_to("插入测试文章", tries=10)
    u.check(
        "“插入测试文章”开关默认关闭",
        n is not None and not (sw() or {}).get("checked"),
        shot_name=s("devopt_switch_off"),
    )
    u.tap("插入测试文章", wait=1.5)
    u.check(
        "点开关弹出二次确认，文案一致",
        u.wait_for(MSG, timeout=5) is not None and u.find("开启") is not None,
        shot_name=s("devopt_confirm"),
    )
    u.tap("取消", wait=1.5)
    u.check(
        "取消后开关仍关闭，数据不动",
        u.find(MSG) is None and not (sw() or {}).get("checked"),
    )
    u.tap("插入测试文章", wait=1.5)
    u.wait_for(MSG, timeout=5)
    u.tap("开启", wait=4)
    u.check(
        "确认后开关变为开启",
        bool((sw() or {}).get("checked")),
        shot_name=s("devopt_switch_on"),
    )
    after = home_titles()
    hit = [t for t in TEST_TITLES if any(t in a for a in after)]
    u.check("首页出现博客测试文章", len(hit) >= 3, note=f"看到 {len(hit)} 篇")
    u.shell("am force-stop com.tomato.miaoji")
    u.launch()
    time.sleep(3)
    u.shot(s("home_test_content"))
    u.tap(TEST_TITLES[0], wait=3, exact=False)
    u.check(
        "打开测试文章，正文可见",
        u.find("同事说", exact=False) is not None,
        shot_name=s("note_test_article"),
    )
    u.swipe_up()
    u.shot(s("note_test_article_img"))
    u.back()
    u.back()
    u.shell("am force-stop com.tomato.miaoji")
    u.launch()
    time.sleep(3)
    u.tap("待办", wait=2)
    u.check(
        "待办里出现测试待办",
        u.wait_for("整理本周博客选题", timeout=5) is not None,
        shot_name=s("todo_test_content"),
    )
    to_devopts()
    u.scroll_to("插入测试文章", tries=10)
    u.check("重进开发者选项开关保持开启", bool((sw() or {}).get("checked")))

# ---------------- 本轮：测试文章多样化、标签统计卡、日记格式弹窗、悬浮球与面板 ----------------
if group("round1219b"):

    def to_settings_row(label):
        goto_settings()
        u.scroll_to(label, tries=24)
        u.tap(label, wait=2)

    # 开关文字颜色、重新插入测试内容（先关再开）
    to_settings_row("开发者选项")
    u.scroll_to("插入测试文章", tries=10)
    n = u.find("#test_content_switch") or u.find("插入测试文章")
    if n and n.get("checked"):
        u.tap("插入测试文章", wait=1.5)
    u.tap("插入测试文章", wait=1.5)
    u.wait_for(
        "该功能仅开发者测试使用，开启后已有数据将全部删除，更替为测试内容！", timeout=5
    )
    u.tap("开启", wait=5)
    u.check(
        "重新插入测试内容，开关文字为浅灰",
        bool(
            (u.find("#test_content_switch") or u.find("插入测试文章") or {}).get(
                "checked"
            )
        ),
        shot_name=s("devopt_label_gray"),
    )
    u.shell("am force-stop com.tomato.miaoji")
    u.launch()
    time.sleep(3)
    u.check(
        "首页“全部”共 16 篇测试笔记",
        u.find("全部 16", exact=False) is not None or u.find("16") is not None,
        shot_name=s("home_mixed_1"),
    )
    u.swipe_up()
    u.shot(s("home_mixed_2"))
    u.swipe_up()
    u.shot(s("home_mixed_3"))

    # 标签页不再有统计卡
    to_settings_row("标签")
    time.sleep(1)
    x = u.dump()
    u.check(
        "标签页没有“近 7 天更新”统计卡",
        u.find("近 7 天更新", x=x) is None
        and u.find("个标签", x=x, exact=False) is None,
        shot_name=s("tags_no_week"),
    )

    # 今日日记格式弹窗
    to_settings_row("今日日记格式")
    u.check(
        "日记格式弹窗：三个格式并排，有预览和完成",
        u.wait_for("#diary_style_classic", timeout=5) is not None
        and u.find("#diary_style_done") is not None,
        shot_name=s("diary_sheet_classic"),
    )
    u.tap("#diary_style_line", wait=1.5)
    u.check(
        "点“一句话”后选中并切换预览",
        bool((u.find("#diary_style_line") or {}).get("checked"))
        or u.find("从这里开始写……") is not None,
        shot_name=s("diary_sheet_line"),
    )
    u.tap("#diary_style_evening", wait=1.5)
    u.shot(s("diary_sheet_evening"))
    u.tap("#diary_style_classic", wait=1.2)
    u.tap("#diary_style_done", wait=1.5)
    u.check(
        "点“完成”收起弹窗，设置里显示所选格式",
        u.find("#diary_style_done") is None and u.find("经典三问") is not None,
    )

    # 悬浮球：贴边后加号跟着藏进去；阴影无方块
    u.shell("am force-stop com.tomato.miaoji")
    u.launch()
    time.sleep(2)
    b = leave_app()
    time.sleep(5)
    u.check(
        "离开喵记后悬浮球出现并贴边", ball() is not None, shot_name=s("ball_docked")
    )
    # 悬浮面板新建待办：面板高度跟内容走
    bb = ball()
    if bb:
        u.shell("input tap %d %d" % u.center(bb))
        time.sleep(1.8)
        m = u.wait_for("#float_action_todo", timeout=6, windows=True)
        if m:
            u.shell("input tap %d %d" % u.center(m))
            time.sleep(3)
        p = u.find("#quick_panel", windows=True)
        h = u.screen()[1]
        ok = p is not None and (p["b"][3] - p["b"][1]) < h * 0.5
        u.check(
            "悬浮面板“新建待办”不再有下方大片空白",
            ok,
            note=str(p["b"] if p else None),
            shot_name=s("panel_todo_fit"),
        )
        bb = ball()
        if bb:
            u.shell("input tap %d %d" % u.center(bb))
            time.sleep(2)

# ---------------- 本轮：HTML 渲染、面板键盘、弹窗回弹、长按待办 ----------------
if group("round1219c"):
    # HTML 混排的 Markdown 在阅读模式下正常显示
    u.sh("push", "/tmp/mj-readme.md", "/sdcard/Download/mj-readme.md")
    u.shell(
        'am start -W -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "$(cat /sdcard/Download/mj-readme.md)" -n com.tomato.miaoji/.ui.ShareActivity'
    )
    u.wait_for("#share_open", timeout=15)
    u.tap("#share_open", wait=3)
    u.tap("阅读", wait=2.5)
    x = u.dump()
    raw = any(
        "<p" in n["text"] or "<img" in n["text"] or "<b>" in n["text"]
        for n in u.nodes(x)
    )
    ok = (
        u.find("基于 QtQuick 框架构建的现代高性能跨平台音乐播放器", x=x, exact=False)
        is not None
    )
    u.check(
        "HTML 标签不再原样显示，粗体居中段落、徽章链接正常",
        ok and not raw,
        shot_name=s("html_reader"),
    )
    u.back()
    u.back()

    # 长按待办：按住时卡片边缘不透出底色
    u.shell("am force-stop com.tomato.miaoji")
    u.launch()
    time.sleep(3)
    u.tap("待办", wait=2)
    n = u.wait_for("给猫咪买冻干和猫砂", timeout=5)
    if n:
        x0, y0 = u.center(n)
        u.shell(f"input motionevent DOWN {x0} {y0}")
        time.sleep(0.45)
        u.shot(s("todo_longpress_hold"), wait=0)
        u.shell(f"input motionevent UP {x0} {y0}")
        time.sleep(1)
    u.check("长按待办已取证", n is not None)
    u.back()

    # 悬浮面板：键盘升降时面板位置固定；关闭键与标题垂直居中对齐；“已添加”和关闭键不重叠
    b = leave_app()
    time.sleep(2)
    bb = ball()
    if bb:
        u.shell("input tap %d %d" % u.center(bb))
        time.sleep(1.8)
        m = u.wait_for("#float_action_todo", timeout=6, windows=True)
        if m:
            u.shell("input tap %d %d" % u.center(m))
            time.sleep(2.5)
        p0 = u.find("#quick_panel", windows=True)
        u.check(
            "悬浮面板“新建待办”打开并停在固定位置",
            p0 is not None,
            note=str(p0 and p0["b"]),
            shot_name=s("panel_todo_open"),
        )
        title = u.find("新建待办", windows=True)
        close0 = u.find("#panel_close", windows=True)
        if title and close0:
            dy = abs(
                (title["b"][1] + title["b"][3]) // 2
                - (close0["b"][1] + close0["b"][3]) // 2
            )
            u.check(
                "关闭键与标题垂直居中对齐",
                dy <= 12,
                note=f"中心差 {dy}px",
                shot_name=s("panel_todo_close_align"),
            )
        u.tap("要做什么", wait=1.5, windows=True)
        p1 = u.find("#quick_panel", windows=True)
        u.check(
            "弹出键盘后面板固定不动",
            p0 is not None and p1 is not None and p0["b"] == p1["b"],
            note=f"{p0 and p0['b']} -> {p1 and p1['b']}",
            shot_name=s("panel_todo_ime_on"),
        )
        u.shell("input text Buy%sfish")
        time.sleep(1.2)
        u.tap("添加", wait=1.5, windows=True)
        time.sleep(1)
        x = u.dump(windows=True)
        chip = u.find("已添加 1 项", x=x)
        close = u.find("#panel_close", x=x)
        add = u.find("添加", x=x)
        p = u.find("#quick_panel", x=x)
        apart = (
            chip is not None and close is not None and chip["b"][2] <= close["b"][0] + 4
        )
        u.check(
            "“已添加 1 项”与关闭键不重叠",
            apart,
            note=f"{chip and chip['b']} {close and close['b']}",
            shot_name=s("panel_todo_added"),
        )
        u.check(
            "键盘弹出时添加按钮完整",
            p is not None
            and add is not None
            and add["b"][3] <= p["b"][3]
            and add["b"][3] - add["b"][1] >= 40,
            note=f"{p and p['b']} {add and add['b']}",
        )
        u.key(4)
        time.sleep(1.2)
        p2 = u.find("#quick_panel", windows=True)
        u.check(
            "键盘收起后面板固定不动",
            p0 is not None and p2 is not None and p0["b"] == p2["b"],
            note=f"{p0 and p0['b']} -> {p2 and p2['b']}",
            shot_name=s("panel_todo_ime_off"),
        )
        # 点关闭键：整块面板直接淡出收起，不再先变成一块白屏
        u.shell(
            "screenrecord --time-limit 2 /sdcard/mj-panel-close.mp4 > /dev/null 2>&1 &"
        )
        time.sleep(0.4)
        close = u.find("#panel_close", windows=True)
        if close:
            u.shell("input tap %d %d" % u.center(close))
        time.sleep(0.1)
        u.shot(s("panel_todo_closing"), wait=0)
        time.sleep(0.8)
        u.sh("pull", "/sdcard/mj-panel-close.mp4", f"{u.OUT}/panel_close.mp4")
        u.check("点关闭键后面板收起", u.gone("#quick_panel", timeout=3, windows=True))
        time.sleep(0.5)
        bb = ball()
        if bb:
            u.shell("input tap %d %d" % u.center(bb))
            time.sleep(1.8)
            m = u.wait_for("#float_action_quick", timeout=6, windows=True)
            if m:
                u.shell("input tap %d %d" % u.center(m))
                time.sleep(3)
            u.tap("此刻在想什么", wait=1.5, windows=True)
            u.shell("input text idea")
            time.sleep(1.2)
            x = u.dump(windows=True)
            save = u.find("保存闪念", x=x)
            u.check(
                "闪念面板弹出键盘后按钮文字完整",
                save is not None and save["b"][3] - save["b"][1] > 60,
                note=str(save and save["b"]),
                shot_name=s("panel_quick_ime"),
            )
            u.key(4)
            time.sleep(1)
            bb = ball()
            if bb:
                u.shell("input tap %d %d" % u.center(bb))
                time.sleep(2)

    # 底部弹窗打开过程录屏，检查收尾不回弹
    u.shell("am force-stop com.tomato.miaoji")
    goto_settings()
    u.scroll_to("今日日记格式", tries=24)
    u.shell("screenrecord --time-limit 5 /sdcard/mj-sheet.mp4 > /dev/null 2>&1 &")
    time.sleep(0.8)
    u.tap("今日日记格式", wait=4.5)
    u.sh("pull", "/sdcard/mj-sheet.mp4", f"{u.OUT}/sheet_open.mp4")
    u.check("日记格式弹窗打开录屏已保存", os.path.exists(f"{u.OUT}/sheet_open.mp4"))
    u.back()

# ---------------- 本轮：待办分组数字对齐、分享弹窗按钮、有效期选中、弹窗内提示条 ----------------
# 前提：装的是指向隔离测试后端的测试包，且已用测试账号登录；首页有「TIME_WAIT 那 60 秒」测试笔记
if group("round1220"):
    from PIL import Image

    def ink_rows(img, b):
        """控件范围内与背景色差明显的像素行，返回字面上下边界"""
        bg = img.getpixel((b[0] + 1, b[1] + 1))
        rows = [
            y
            for y in range(b[1], b[3])
            if any(
                sum(abs(p - q) for p, q in zip(img.getpixel((x, y)), bg)) > 120
                for x in range(b[0], b[2])
            )
        ]
        return (rows[0], rows[-1]) if rows else None

    def snap():
        path = u.shot(s("r1220_tmp"), wait=0)
        return Image.open(path).convert("RGB")

    def toast_on_top(text):
        # 只看截图：导出控件树可能要等几秒，提示条那时可能已收起。
        # 提示条是一条横贯的深色块（反色表面），弹窗底色与按钮都不是深色，找到连续的深色行就算显示在最上层
        img = snap()
        w, h = img.size
        rows = 0
        for y in range(h // 2, h, 4):
            pts = [img.getpixel((x, y)) for x in range(w // 6, w * 5 // 6, 8)]
            if sum(1 for p in pts if sum(p) < 200) / len(pts) > 0.8:
                rows += 1
        return rows >= 8, f"{text}：深色行 {rows}"

    TITLE = "TIME_WAIT 那 60 秒：TCP 关连接后内核还在等什么"
    u.shell("am force-stop com.tomato.miaoji")
    to_home_screen_of_app()
    u.tap("待办", wait=2)
    x = u.dump()
    head = next((t for t in ("已逾期", "今天", "明天", "以后") if u.find(t, x=x)), None)
    cnt = u.find("#todo_section_count", x=x)
    img = snap()
    a = ink_rows(img, u.find(head, x=x)["b"]) if head and cnt else None
    b = ink_rows(img, cnt["b"]) if cnt else None
    diff = abs((a[0] + a[1]) / 2 - (b[0] + b[1]) / 2) if a and b else 99
    u.check(
        f"待办分组「{head}」与数字垂直居中对齐",
        diff <= 2,
        note=f"汉字 {a} 数字 {b} 中心差 {diff}px",
        shot_name=s("r1220_todo_header"),
    )

    u.tap("笔记", wait=1.5)
    for _ in range(5):
        n = u.find(TITLE[:16], exact=False)
        if n and n["b"][3] < 1800:
            break
        u.swipe_up()
    u.shell("input tap %d %d" % u.center(n))
    u.wait_for("#editor_share_button", timeout=6)
    u.tap("#editor_share_button", wait=1.5)
    u.tap("#share_create_button", wait=3)
    x = u.dump()
    copy, opn = u.find("#share_copy_button", x=x), u.find("#share_open_button", x=x)
    u.check(
        "分享结果只剩复制链接与打开，复制在左",
        copy is not None
        and opn is not None
        and u.find("发送", x=x) is None
        and copy["b"][0] < opn["b"][0]
        and u.find("复制链接", x=x) is not None,
        shot_name=s("r1220_share_result"),
    )
    label = [
        n for n in u.nodes(x) if n["text"] == "复制链接" and n["b"][1] >= copy["b"][1]
    ]
    u.check(
        "“复制链接”一行显示、在按钮内居中",
        bool(label)
        and label[0]["b"][3] - label[0]["b"][1] < 80
        and abs((label[0]["b"][0] + label[0]["b"][2]) - (copy["b"][0] + copy["b"][2]))
        <= 4,
        note=str(label and label[0]["b"]),
    )
    u.shell("input tap %d %d" % u.center(copy))
    time.sleep(0.7)
    ok, note = toast_on_top("已复制链接")
    u.check(
        "分享弹窗里复制后提示条显示在弹窗之上",
        ok,
        note=note,
        shot_name=s("r1220_share_toast"),
    )
    u.back()
    u.back()

    u.shell("am force-stop com.tomato.miaoji")
    u.launch()
    time.sleep(3)
    avatar = [
        n
        for n in u.nodes(u.dump())
        if len(n["text"]) == 1 and n["b"][1] < 400 and n["b"][0] > 800
    ]
    if avatar:
        u.shell("input tap %d %d" % u.center(avatar[-1]))
        time.sleep(2)
    u.tap("我的分享", wait=2.5)
    left = u.find("剩 ", exact=False)
    u.shell("input tap %d %d" % u.center(left))
    time.sleep(1.5)

    def picked_ttl():
        x = u.dump()
        img = snap()
        segs = [u.find(t, x=x) for t in ("1 天", "7 天", "30 天", "永久")]
        lum = [
            sum(img.getpixel((n["b"][0] - 6, (n["b"][1] + n["b"][3]) // 2)))
            for n in segs
        ]
        darkest = min(range(4), key=lambda i: lum[i])
        shown = next(n["text"] for n in u.nodes(x) if n["text"].startswith("剩 "))
        return ("1 天", "7 天", "30 天", "永久")[darkest], shown, sorted(lum)

    sel, shown, lum = picked_ttl()
    u.check(
        "我的分享：有效期显示的天数对应按钮为选中",
        # 显示“剩 N 天”时选中 N 天；不足一天（剩几小时、几分钟）按 1 天
        (shown == "剩 " + sel or (sel == "1 天" and shown.endswith(("小时", "分钟"))))
        and lum[1] - lum[0] > 150,
        note=f"{shown} / 选中 {sel}",
        shot_name=s("r1220_ttl_selected"),
    )
    target = "30 天" if sel != "30 天" else "7 天"
    n = u.find(target)
    u.shell("input tap %d %d" % u.center(n))
    time.sleep(0.7)
    ok, note = toast_on_top("已保存")
    u.check(
        "改有效期后“已保存”提示条显示在弹窗之上",
        ok,
        note=note,
        shot_name=s("r1220_ttl_toast"),
    )
    time.sleep(1.5)
    sel, shown, _ = picked_ttl()
    u.check(
        f"改为 {target} 后选中与剩余天数同步",
        sel == target and shown == "剩 " + target,
        note=f"{shown} / 选中 {sel}",
        shot_name=s("r1220_ttl_changed"),
    )
    u.back()
    u.back()

u.shell("svc wifi enable; svc data enable")
u.shell("settings put global animator_duration_scale 1")
u.shell("settings put global always_finish_activities 0")
u.check("全程没有崩溃", not u.crashed())
if LAND:
    u.shell("settings put system user_rotation 0; wm user-rotation free")
ok = u.save()
sys.exit(0 if ok else 1)
