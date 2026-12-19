#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""لقطات شاشة حقيقية للتطبيق على محاكي أندرويد (GitHub Actions).

يفتح التطبيق، يتنقل بين الشاشات بالبحث عن النصوص في uiautomator dump،
وينقر مركز العنصر، ثم يلتقط كل شاشة بـ adb exec-out screencap -p.
"""
import hashlib
import json
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

CONFIG = {
    "package": "com.zaid.fbplaylist",
    "activity": ".MainActivity",
    "launch_wait": 4.0,
    "onboarding": [
        "Next",
        "التالي",
        "تخطي"
    ],
    "dismiss": [
        "موافق",
        "لاحقاً"
    ],
    "tabs": [],
    "extras": [
        [
            "Settings",
            "settings"
        ],
        [
            "From the start",
            "resume"
        ],
        [
            "Main list",
            "playlist"
        ]
    ],
    "scroll_shots": 0,
    "scroll_after_tab": 1,
    "scroll_in_extras": 1
}

PKG = CONFIG["package"]
OUT = "screenshots"
os.makedirs(OUT, exist_ok=True)
taken = []
misses = []


def run(cmd, timeout=180):
    return subprocess.run(cmd, capture_output=True, text=True, timeout=timeout)


def adb(*args, timeout=180):
    return run(["adb", *args], timeout=timeout)


def screen_size():
    out = adb("shell", "wm", "size").stdout
    m = re.search(r"(\d+)x(\d+)", out or "")
    return (int(m.group(1)), int(m.group(2))) if m else (1080, 2400)


W, H = screen_size()


def dump(retries=8):
    for _ in range(retries):
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", timeout=120)
        r = run(["adb", "exec-out", "cat", "/sdcard/ui.xml"])
        text = r.stdout.strip()
        if text.startswith("<?xml") or "<hierarchy" in text:
            return text
        time.sleep(1.2)
    return ""


def all_nodes(xml):
    if not xml:
        return []
    try:
        root = ET.fromstring(xml)
    except ET.ParseError:
        return []
    return [n.attrib for n in root.iter("node")]


def bounds(b):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", b or "")
    if not m:
        return None
    return tuple(int(v) for v in m.groups())


def center(b):
    r = bounds(b)
    if not r:
        return None
    x1, y1, x2, y2 = r
    return ((x1 + x2) // 2, (y1 + y2) // 2)


def label_of(a):
    return (a.get("text") or "").strip() or (a.get("content-desc") or "").strip()


def find(text, xml=None, bottommost=False, exact=False):
    hits = []
    for a in all_nodes(xml if xml is not None else dump()):
        lab = label_of(a)
        if not lab:
            continue
        ok = (lab == text) if exact else (text in lab)
        if ok:
            c = center(a.get("bounds"))
            if c:
                hits.append(c)
    if not hits:
        return None
    return max(hits, key=lambda c: c[1]) if bottommost else hits[0]


def tap(x, y, wait=1.6):
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(wait)


def tap_text(text, wait=1.8, bottommost=False, scroll=0):
    c = find(text, bottommost=bottommost)
    tries = 0
    while c is None and tries < scroll:
        adb("shell", "input", "swipe", str(W // 2), str(int(H * 0.75)), str(W // 2), str(int(H * 0.45)), "300")
        time.sleep(0.9)
        c = find(text, bottommost=bottommost)
        tries += 1
    if c is None:
        misses.append("tap:" + text)
        print("[miss] " + text, flush=True)
        return False
    tap(c[0], c[1], wait)
    print("[tap] %s -> %d,%d" % (text, c[0], c[1]), flush=True)
    return True


_last_hash = {"v": None, "sig": None}


def screen_signature():
    """بصمة محتوى الشاشة: نصوصها بلا أرقام، لتفريق الشاشات لا العدّادات."""
    labs = []
    for a in all_nodes(dump()):
        lab = label_of(a)
        if lab:
            labs.append(re.sub(r"[0-9٠-٩]+", "#", lab))
    return "|".join(sorted(set(labs)))


def shot(name, wait=1.0, check_focus=True):
    """لقطة واحدة فقط: تُهمَل إن كانت الشاشة ليست تطبيقنا أو مطابقة للسابقة."""
    time.sleep(wait)
    if check_focus and focused_package() != PKG:
        misses.append("focus:" + name)
        print("[skip-not-foreground] %s (%s)" % (name, focused_package() or "?"), flush=True)
        return False
    data = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=180).stdout
    if len(data) < 20000:
        misses.append("shot:" + name)
        print("[shot-empty] %s (%d bytes)" % (name, len(data)), flush=True)
        return False
    digest = hashlib.md5(data).hexdigest()
    sig = screen_signature()
    if digest == _last_hash["v"] or (sig and sig == _last_hash["sig"]):
        misses.append("dup:" + name)
        print("[dup] " + name, flush=True)
        return False
    _last_hash["v"] = digest
    _last_hash["sig"] = sig
    path = os.path.join(OUT, name)
    with open(path, "wb") as f:
        f.write(data)
    taken.append(name)
    print("[shot] %s (%d bytes)" % (name, len(data)), flush=True)
    return True


def back(wait=1.5):
    adb("shell", "input", "keyevent", "4")
    time.sleep(wait)
    # الرجوع من شاشة جذرية يُخرج التطبيق: أعده قبل متابعة اللقطات
    if focused_package() != PKG:
        print("[back] app left the foreground, relaunching", flush=True)
        ensure_foreground()


def dismiss():
    for lab in CONFIG.get("dismiss", []):
        c = find(lab)
        if c:
            tap(c[0], c[1], 0.9)
            print("[dialog] " + lab, flush=True)


def bottom_tabs():
    """أزرار الشريط السفلي: نصوص في آخر 300 بكسل، بلا تكرار على المحور نفسه."""
    out = []
    for a in all_nodes(dump()):
        r = bounds(a.get("bounds"))
        lab = label_of(a)
        if not r or not lab:
            continue
        x1, y1, x2, y2 = r
        if y1 < H - 300 or y2 > H:
            continue
        cx = (x1 + x2) // 2
        if any(abs(cx - p[1]) < 60 for p in out):
            continue
        out.append((lab, cx, (y1 + y2) // 2))
    return sorted(out, key=lambda t: -t[1])


def resolve_activity():
    """نشاط الإطلاق الحقيقي من الحزمة المثبّتة، لا تخميناً."""
    out = adb("shell", "cmd", "package", "resolve-activity", "--brief", PKG).stdout.strip()
    for line in reversed([l.strip() for l in out.splitlines() if l.strip()]):
        if "/" in line and not line.startswith("priority"):
            return line
    return PKG + "/" + CONFIG.get("activity", ".MainActivity")


def focused_package():
    out = adb("shell", "dumpsys", "window").stdout
    m = re.search(r"mCurrentFocus=Window\{[^}]*? ([\w\.]+)/", out or "")
    return m.group(1) if m else ""


def ensure_foreground(timeout=35):
    """فتح واحد، ثم انتظار حتى يصبح التطبيق في المقدمة فعلاً (لا فتح مزدوج)."""
    target = resolve_activity()
    print("[launch] " + target, flush=True)
    adb("shell", "am", "start", "-W", "-n", target)
    end = time.time() + timeout
    tried_monkey = False
    while time.time() < end:
        cur = focused_package()
        if cur == PKG:
            print("[focus] ok", flush=True)
            return True
        if not tried_monkey and time.time() > end - timeout + 12:
            print("[launch] still on %s, monkey retry" % (cur or "?"), flush=True)
            adb("shell", "monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1")
            tried_monkey = True
        time.sleep(2.5)
    print("[focus] " + (focused_package() or "?"), flush=True)
    return focused_package() == PKG


def main():
    # لا تُترك لقطة قديمة من تشغيل سابق: المجلد يُعاد بناؤه في كل تشغيل
    for old in os.listdir(OUT):
        if old.endswith(".png"):
            os.remove(os.path.join(OUT, old))
    adb("shell", "am", "force-stop", PKG)
    ensure_foreground()
    shot("01-launch.png", 1.5)
    time.sleep(CONFIG.get("launch_wait", 3.5))
    dismiss()
    shot("02-start.png", 0.5)

    step = 0
    for _ in range(5):
        moved = False
        for lab in CONFIG.get("onboarding", []):
            c = find(lab)
            if c:
                tap(c[0], c[1], 1.6)
                step += 1
                shot("03-onboarding-%d.png" % step, 0.4)
                dismiss()
                moved = True
                break
        if not moved:
            break

    dismiss()
    shot("04-main.png", 1.2)

    for label, stem in CONFIG.get("extras", []):
        if tap_text(label, 2.0, scroll=2):
            shot(stem + ".png")
            for k in range(CONFIG.get("scroll_in_extras", 0)):
                adb("shell", "input", "swipe", str(W // 2), str(int(H * 0.72)), str(W // 2), str(int(H * 0.32)), "300")
                time.sleep(1.0)
                shot("%s-scroll-%d.png" % (stem, k + 1))
            back()

    tabs = CONFIG.get("tabs") or [t[0] for t in bottom_tabs()]
    idx = 0
    for lab in tabs:
        idx += 1
        if tap_text(lab, 2.2, bottommost=True):
            shot("%02d-tab-%d.png" % (10 + idx, idx))
            for k in range(CONFIG.get("scroll_after_tab", 0)):
                adb("shell", "input", "swipe", str(W // 2), str(int(H * 0.72)), str(W // 2), str(int(H * 0.32)), "300")
                time.sleep(1.0)
                shot("%02d-tab-%d-scroll-%d.png" % (10 + idx, idx, k + 1))
            for extra in CONFIG.get("tab_extras", {}).get(lab, []):
                if tap_text(extra, 2.2, scroll=2):
                    stem = re.sub(r"[^A-Za-z0-9]+", "-", extra).strip("-") or "x"
                    shot("%02d-%s.png" % (20 + idx, stem))
                    back()

    for i in range(CONFIG.get("scroll_shots", 0)):
        adb("shell", "input", "swipe", str(W // 2), str(int(H * 0.75)), str(W // 2), str(int(H * 0.3)), "300")
        time.sleep(1.0)
        shot("30-scroll-%d.png" % (i + 1))

    props = {}
    for key in ("ro.product.model", "ro.build.version.sdk"):
        props[key] = adb("shell", "getprop", key).stdout.strip()
    manifest = {
        "package": PKG,
        "captured_at_utc": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()),
        "device": props,
        "screenshots": taken,
        "missing": misses,
    }
    with open(os.path.join(OUT, "manifest.json"), "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2)
    lines = ["# لقطات شاشة", "", "لقطات حقيقية من التطبيق على محاكي أندرويد (API 33) عبر adb screencap.", ""]
    for name in taken:
        lines.append("- [%s](%s)" % (name, name))
    with open(os.path.join(OUT, "README.md"), "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")

    print("\n=== LOGCAT (tail) ===", flush=True)
    print(adb("shell", "logcat", "-d", "-t", "60", "-v", "brief").stdout[-3000:], flush=True)
    print("\n=== SUMMARY ===", flush=True)
    print("captured %d screenshots: %s" % (len(taken), ", ".join(taken)), flush=True)
    print("missed: %s" % (", ".join(misses) if misses else "none"), flush=True)
    if not taken:
        print("ERROR: no screenshot captured", flush=True)
        return 1
    if len(taken) < 4:
        print("WARNING: few screenshots captured", flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
