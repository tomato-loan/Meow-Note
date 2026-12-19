#!/usr/bin/env python3
# 喵记界面测试工具：按 testTag（resource-id）或可见文字查找控件，点按、截图、断言，每步输出 PASS / FAIL
# 用法：ANDROID_SERIAL=emulator-5554 MJ_OUT=/tmp/mjshots python3 run.py
import json, os, re, subprocess, time

SERIAL = os.environ.get("ANDROID_SERIAL", "emulator-5554")
ADB = [os.environ.get("ADB", "adb"), "-s", SERIAL]
PKG = "com.tomato.miaoji"
OUT = os.environ.get("MJ_OUT", "/tmp/mjshots")
os.makedirs(OUT, exist_ok=True)
RESULTS = []


def sh(*a, timeout=60):
    return subprocess.run(
        ADB + list(a), capture_output=True, text=True, timeout=timeout
    )


def shell(cmd):
    return sh("shell", cmd).stdout


def dump(windows=False):
    # --windows 会把悬浮窗等所有窗口一起导出（Android 13 起）
    for _ in range(4):
        args = (
            ["shell", "uiautomator", "dump"]
            + (["--windows"] if windows else [])
            + ["/sdcard/u.xml"]
        )
        sh(*args)
        x = sh("shell", "cat", "/sdcard/u.xml").stdout
        if "<hierarchy" in x or "<windows" in x or "<node" in x:
            return x
        time.sleep(0.8)
    return ""


def nodes(x):
    out = []
    for n in re.findall(r"<node [^>]*?>", x):
        b = re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', n)
        if not b:
            continue
        g = lambda k: (re.search(k + r'="([^"]*)"', n) or [None, ""])[1]
        out.append(
            {
                "text": g(" text").replace("&#10;", "\n"),
                "desc": g("content-desc"),
                "res": g("resource-id"),
                "checked": g("checked") == "true",
                "enabled": g("enabled") != "false",
                "b": tuple(int(v) for v in b.groups()),
            }
        )
    return out


def find(key, windows=False, x=None, exact=True):
    """key 以 # 开头按 testTag 查找，否则按文字或读屏描述查找"""
    x = x if x is not None else dump(windows)
    for n in nodes(x):
        if key.startswith("#"):
            ok = n["res"] == key[1:] or n["res"].endswith("/" + key[1:])
        else:
            ok = (
                (n["text"] == key or n["desc"] == key)
                if exact
                else (key in n["text"] or key in n["desc"])
            )
        if ok and n["b"][2] > n["b"][0] and n["b"][3] > n["b"][1]:
            return n
    return None


def center(n):
    b = n["b"]
    return (b[0] + b[2]) // 2, (b[1] + b[3]) // 2


def tap(key, wait=1.2, windows=False, exact=True):
    n = find(key, windows, exact=exact)
    if not n:
        return False
    shell("input tap %d %d" % center(n))
    time.sleep(wait)
    return True


def long_press(key, ms=900, wait=1.0, windows=False):
    n = find(key, windows)
    if not n:
        return False
    x, y = center(n)
    shell(f"input swipe {x} {y} {x} {y} {ms}")
    time.sleep(wait)
    return True


def wait_for(key, timeout=10, windows=False, exact=True):
    end = time.time() + timeout
    while time.time() < end:
        n = find(key, windows, exact=exact)
        if n:
            return n
        time.sleep(0.6)
    return None


def gone(key, timeout=6, windows=False):
    end = time.time() + timeout
    while time.time() < end:
        if not find(key, windows):
            return True
        time.sleep(0.6)
    return False


def key(code, wait=1.0):
    shell(f"input keyevent {code}")
    time.sleep(wait)


def ime_shown():
    return "mInputShown=true" in shell("dumpsys input_method | grep mInputShown")


def hide_ime(wait=1.0):
    """只在软键盘弹出时按返回收起它，免得误把页面退掉"""
    if ime_shown():
        back(wait)


def back(wait=1.0):
    key(4, wait)


def home(wait=1.5):
    key(3, wait)


def screen():
    """当前方向下的屏幕宽高（wm size 只报竖屏尺寸，这里读显示的实际尺寸）"""
    m = re.search(r"cur=(\d+)x(\d+)", shell("dumpsys window displays"))
    if m:
        return int(m.group(1)), int(m.group(2))
    w, h = [int(v) for v in shell("wm size").split()[-1].split("x")]
    return w, h


def swipe_up(frac_from=0.75, frac_to=0.3, ms=350):
    w, h = screen()
    x = int(w * 0.75) if w > h else w // 2  # 横屏是左右两栏，详情页在右栏
    shell(f"input swipe {x} {int(h * frac_from)} {x} {int(h * frac_to)} {ms}")
    time.sleep(0.9)


def scroll_to(k, tries=8, windows=False):
    for _ in range(tries):
        n = find(k, windows)
        if n:
            return n
        swipe_up()
    return None


def shot(name, wait=0.6):
    time.sleep(wait)
    png = subprocess.run(
        ADB + ["exec-out", "screencap", "-p"], capture_output=True, timeout=30
    ).stdout
    path = f"{OUT}/{name}.png"
    open(path, "wb").write(png)
    return path


def crashed():
    return PKG in sh("logcat", "-d", "-b", "crash").stdout


def check(case, ok, note="", shot_name=None):
    if shot_name:
        shot(shot_name, wait=0.3)
    RESULTS.append(
        {"case": case, "ok": bool(ok), "note": note, "shot": shot_name or ""}
    )
    print(
        ("PASS " if ok else "FAIL ")
        + case
        + (("  " + note) if note else "")
        + (f"  [{shot_name}.png]" if shot_name else ""),
        flush=True,
    )
    return ok


def launch(action=None, extra=""):
    a = f"-a {action} " if action else ""
    shell(f"am start -W {a}-n {PKG}/.ui.MainActivity {extra}")
    time.sleep(1.5)


def save(path=None):
    path = path or f"{OUT}/results.json"
    json.dump(RESULTS, open(path, "w"), ensure_ascii=False, indent=1)
    fails = [r for r in RESULTS if not r["ok"]]
    print(f"== {len(RESULTS) - len(fails)} PASS, {len(fails)} FAIL ==")
    return not fails
