#!/usr/bin/env bash
set -euo pipefail
python3 - "$@" <<'PY_LOTTE_REGULAR'
#!/usr/bin/env python3
"""Disposable offline emulator: selected calendar agenda reachability and return at 512x320dp."""
import os
import re
import shlex
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

if len(sys.argv) != 2:
    sys.exit("usage: python3 verification/isolated-ui-smoke.py app-debug.apk")
apk = Path(sys.argv[1]).resolve()
serial = os.environ.get("ANDROID_SERIAL", "")
if not serial:
    found = subprocess.check_output(["adb", "devices"], text=True).splitlines()[1:]
    online = [line.split()[0] for line in found if line.endswith("\tdevice")]
    if len(online) != 1:
        sys.exit("Refusing: exactly one online emulator required")
    serial = online[0]
if not re.fullmatch(r"emulator-[0-9]+", serial):
    sys.exit("Refusing non-emulator serial")
package = "com.bossxor.lottegiants"
out = Path("build/verification-isolated-ui/calendar-compact")
out.mkdir(parents=True, exist_ok=True)
def adb(*args, check=True):
    return subprocess.run(["adb", "-s", serial, *args], check=check, timeout=40, text=True, capture_output=True)
def shell(*args, check=True):
    return adb("shell", *args, check=check).stdout.strip()
def require(cond, message):
    if not cond:
        raise AssertionError(message)

require(shell("getprop", "ro.kernel.qemu") == "1", "Refusing non-QEMU device")
require(shell("getprop", "sys.boot_completed") == "1", "Emulator not booted")
require(int(shell("getprop", "ro.build.version.sdk")) >= 33, "API 33+ required")
require(apk.is_file(), "Debug APK missing")
sdk = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME") or "")
aapt_candidates = sorted((sdk / "build-tools").glob("*/aapt2"))
require(bool(aapt_candidates), "No Android aapt2; cannot verify network removal")
permissions = subprocess.check_output([str(aapt_candidates[-1]), "dump", "permissions", str(apk)], text=True, timeout=20)
require("package: " + package in permissions or "package: name='" + package + "'" in permissions,
        "Unexpected APK package")
require("android.permission.INTERNET" in permissions, "Expected ordinary APK manifest with INTERNET; inspect QA manifest merge")
require("android.permission.POST_NOTIFICATIONS" in permissions, "Fixture did not declare notification permission")
require(not shell("pm", "path", package, check=False), "Require a fresh isolated emulator; package is already installed")

# Guest-only controls: the guarded serial must be the disposable, debuggable QEMU instance.
require(shell("getprop", "ro.debuggable") == "1", "Refusing root on non-debuggable image")
adb("root")
adb("wait-for-device")
require(shell("getprop", "ro.kernel.qemu") == "1", "Refusing non-QEMU target after root")
require(shell("id", "-u") == "0", "Guest adbd root unavailable; app not installed")

# Do not start or install the app until the fixture is offline.
shell("cmd", "connectivity", "airplane-mode", "enable")
shell("svc", "wifi", "disable")
shell("svc", "data", "disable")
shell("settings", "put", "global", "mobile_data", "0")
# Allow the disposable emulator radio preferences a few seconds to settle.
for _ in range(10):
    airplane = shell("settings", "get", "global", "airplane_mode_on")
    wifi = shell("settings", "get", "global", "wifi_on")
    mobile = shell("settings", "get", "global", "mobile_data")
    if airplane == "1" and wifi in ("0", "null") and mobile in ("0", "null"):
        break
    time.sleep(0.5)
require(airplane == "1", "Airplane mode not set")
require(wifi in ("0", "null"), "Wi-Fi disable did not stick")
# Some image subscription preferences can disagree with the actual airplane state.
# The app keeps ordinary permissions; guest-global IPv4/IPv6 rules below prevent any egress.
print("Isolation fixture: airplane enabled; Wi-Fi disabled; mobile data disable issued; nominal flag off=" +
      str(mobile in ("0", "null")), flush=True)

OUTPUT_RULE = ["!", "-o", "lo", "-j", "REJECT"]
OUTPUT_RULE_PREFIX = ["-A", "OUTPUT", *OUTPUT_RULE]
REJECT_DEFAULTS = {
    "iptables": [[], ["--reject-with", "icmp-port-unreachable"]],
    "ip6tables": [[], ["--reject-with", "icmp6-port-unreachable"]],
}

def top_output_reject(tool):
    listing = shell(tool, "-w", "5", "-S", "OUTPUT")
    first = next((shlex.split(line) for line in listing.splitlines() if line.startswith("-A OUTPUT ")), [])
    return first[:len(OUTPUT_RULE_PREFIX)] == OUTPUT_RULE_PREFIX and first[len(OUTPUT_RULE_PREFIX):] in REJECT_DEFAULTS[tool]

def verify_guest_isolation(stage):
    for tool in REJECT_DEFAULTS:
        shell(tool, "-w", "5", "-C", "OUTPUT", *OUTPUT_RULE)
        require(top_output_reject(tool), f"{tool} non-loopback reject is not first in guest OUTPUT")
    require(shell("settings", "get", "global", "airplane_mode_on") == "1", "Airplane mode changed")
    print(f"Guest isolation {stage}: verified first-rule IPv4/IPv6 non-loopback OUTPUT reject", flush=True)

for tool in REJECT_DEFAULTS:
    if not top_output_reject(tool):
        shell(tool, "-w", "5", "-I", "OUTPUT", "1", *OUTPUT_RULE)
verify_guest_isolation("before install")

def app_liveness(stage):
    alive = bool(shell("pidof", package, check=False))
    activities = shell("dumpsys", "activity", "activities", check=False)
    resumed = [line for line in activities.splitlines()
               if "mResumedActivity" in line or "topResumedActivity" in line]
    own_resumed = any(package + "/" in line for line in resumed)
    exits = shell("dumpsys", "activity", "exit-info", package, check=False)
    reasons = re.findall(r"\breason=\d+\s*\(([A-Z_ ]+)\)", exits, re.I)[:4]
    # Debug fixture's own crash ledger, never print exception messages or raw logcat.
    raw = shell("run-as", package, "cat", "shared_prefs/crash_guard.xml", check=False)
    exception = "none"
    top = "none"
    if raw:
        try:
            crash = ET.fromstring(raw)
            msg = crash.findtext("./string[@name='last_crash_msg']", "")
            stack = crash.findtext("./string[@name='last_crash_stack']", "")
            matched = re.match(r"^([A-Za-z][A-Za-z0-9_]*)\s*:", msg)
            if matched:
                exception = matched.group(1)
            frame = re.match(r"^([A-Za-z0-9_.$<>-]+:[0-9]+)", stack)
            if frame:
                top = frame.group(1)
        except ET.ParseError:
            pass
    if exception == "none":
        # Restrict reads to the AndroidRuntime crash buffer tag; only summarize the exact app PID.
        crash_log = shell("logcat", "-b", "crash", "-d", "-v", "brief", "-s", "AndroidRuntime:E", check=False)
        app_pid = None
        for line in crash_log.splitlines():
            entry = re.match(r"^E/AndroidRuntime\(\s*(\d+)\):\s*(.*)$", line)
            if not entry:
                continue
            pid, msg = entry.groups()
            if msg.startswith("Process: "):
                owner = re.match(r"^Process:\s*([^,\s]+),\s*PID:", msg)
                app_pid = pid if owner and owner.group(1) == package else None
                if app_pid:
                    exception, top = "identified-process-crash", "none"
                continue
            if pid != app_pid:
                continue
            error = re.match(r"^(?:Caused by:\s*)?(?:(?:[A-Za-z_$][\w$]*\.)*)([A-Za-z_$][\w$]*(?:Exception|Error))\b", msg)
            frame = re.search(r"\bat (com\.bossxor\.lottegiants\.[A-Za-z0-9_.$<>-]+)\([A-Za-z0-9_.$-]+:(\d+)\)", msg)
            if error and (exception == "identified-process-crash" or msg.startswith("Caused by:")):
                exception = error.group(1)
            if frame and top == "none":
                top = f"{frame.group(1)}:{frame.group(2)}"
    print(f"App liveness {stage}: process={alive}; resumed={own_resumed}; exit={reasons}; crash={exception}; frame={top}", flush=True)

def xml_snapshot(tag):
    shell("uiautomator", "dump", "/data/local/tmp/lotte-qa.xml")
    xml = shell("cat", "/data/local/tmp/lotte-qa.xml")
    (out / (tag + ".xml")).write_text(xml, encoding="utf-8")
    return ET.fromstring(xml)
def labels(node):
    return (node.get("text", ""), node.get("content-desc", ""))
def find(root, target):
    return [n for n in root.iter("node") if target in labels(n)]
def wait_xml(tag, predicate, timeout=30):
    end = time.monotonic() + timeout
    last = None
    while time.monotonic() < end:
        try:
            last = xml_snapshot(tag)
            if predicate(last):
                return last
        except (ET.ParseError, subprocess.SubprocessError):
            pass
        time.sleep(.5)
    if last is not None:
        expected = ("집관 안내", "점수 먼저 보기", "라이브", "결과", "설정", "순위", "점수만")
        present = [label for label in expected if find(last, label)]
        selected = [label for label in expected if selected_node(last, label) is not None]
        print(f"UI diagnostic {tag}: rotation={last.get('rotation')}; known labels={present}; selected={selected}", flush=True)
    app_liveness(tag)
    raise AssertionError("Timed out: " + tag)
def rect(node):
    values = list(map(int, re.findall(r"-?\d+", node.get("bounds", ""))))
    require(len(values) == 4, "Missing screen bounds")
    return values
def selected_node(root, label, radio=False):
    parents = {child: parent for parent in root.iter() for child in parent}
    for item in find(root, label):
        while item is not None and item.tag == "node":
            if (item.get("focusable") == "true" or item.get("clickable") == "true") and (
                item.get("selected") == "true" or
                (radio and item.get("checkable") == "true" and item.get("checked") == "true")
            ):
                return item
            item = parents.get(item)
    return None
def tap(node):
    x1,y1,x2,y2 = rect(node)
    require(x2 > x1 and y2 > y1, "Target has no visible bounds")
    shell("input", "tap", str((x1+x2)//2), str((y1+y2)//2))
def permission_granted():
    raw = shell("dumpsys", "package", package)
    require("android.permission.POST_NOTIFICATIONS" in raw, "Installed fixture does not declare notifications")
    # A fresh, never-requested permission may have no explicit false row in the runtime section.
    rows = re.findall(r"android\.permission\.POST_NOTIFICATIONS:\s*granted\s*=\s*(true|false)", raw, re.I)
    appops = shell("appops", "get", "--user", "0", package, "POST_NOTIFICATION", check=False)
    explicit_allow = bool(re.search(r"\bPOST_NOTIFICATION:\s*allow(?:[;\s]|$)", appops, re.I))
    print(f"Notification runtime rows={len(rows)}; explicit app-op allow={explicit_allow}", flush=True)
    return any(value.lower() == "true" for value in rows) or explicit_allow

def owns_tree(root):
    return any(n.get("package") == package for n in root.iter("node"))
def no_system_permission(root):
    return not any("permissioncontroller" in n.get("package", "") for n in root.iter("node"))

def tap_label(tag, label):
    tree = wait_xml(tag, lambda x: find(x, label))
    nodes = find(tree, label)
    clickables = [n for n in nodes if n.get("clickable") == "true"]
    tap((clickables or nodes)[-1])

def find_after_scroll(tag, label, attempts=9):
    for _ in range(attempts):
        tree = xml_snapshot(tag)
        entries = find(tree, label)
        if entries:
            return entries[0]
        shell("input", "swipe", "430", "1290", "430", "527", "420")
        time.sleep(0.35)
    raise AssertionError("Settings choice not visible after scrolling: " + label)

installed = False
try:
    shell("wm", "size", "720x1152")
    shell("wm", "density", "360")  # 320 x 512 logical dp in portrait
    shell("settings", "put", "system", "font_scale", "1.0")
    shell("settings", "put", "system", "accelerometer_rotation", "0")
    shell("cmd", "window", "user-rotation", "lock", "0")
    require(shell("am", "get-current-user") == "0", "Expected isolated owner user")
    require("1.0" == shell("settings", "get", "system", "font_scale"), "font_scale did not persist")
    adb("install", "--user", "0", str(apk))
    installed = True
    require("android.permission.INTERNET" in shell("dumpsys", "package", package), "Expected ordinary installed APK")
    verify_guest_isolation("before launch")
    require(not permission_granted(), "Unexpected notification permission before cold launch")
    launch = shell("am", "start", "-W", "--user", "0", "-n", package + "/.MainActivity")
    require("Error" not in launch, "am start reported an error")
    for line in launch.splitlines():
        if re.fullmatch(r"(?:Status|LaunchState): [A-Za-z_]+|(?:TotalTime|WaitTime): \d+", line):
            print("Start: " + line, flush=True)
    def portrait_guide(tree):
        nodes = list(tree.iter("node"))
        launcher_anr = any(n.get("package") == "android" and
            "Pixel Launcher" in n.get("text", "") and "respond" in n.get("text", "") for n in nodes)
        if launcher_anr:
            close = next((n for n in nodes if n.get("resource-id") == "android:id/aerr_close"), None)
            if close is not None:
                print("Dismissing isolated emulator launcher ANR, not an app failure", flush=True)
                tap(close)
            return False
        return tree.get("rotation") == "0" and find(tree, "점수 먼저 보기") and no_system_permission(tree)
    wait_xml("01-guide", portrait_guide, 55)
    shell("input", "keyevent", "KEYCODE_BACK")
    wait_xml("02-back-dismissed", lambda x: owns_tree(x) and no_system_permission(x) and not find(x, "집관 안내") and selected_node(x, "라이브") is not None)
    require(not permission_granted(), "Back-dismissed guide granted notifications")
    tap_label("03-open-results", "결과")
    wait_xml("04-results-selected", lambda x: selected_node(x, "결과") is not None)
    # Establish actual network failure, not a missing fixture or a loading placeholder.
    wait_xml("04b-confirm-offline", lambda x: any(find(x,label) for label in ("다시 시도", "다시 불러오기")), 65)
    tap_label("05-open-calendar", "캘린더")
    def displayed_month(tree):
        return next((n.get("text") for n in tree.iter("node")
                     if re.fullmatch(r"[0-9]{4}년 [0-9]{1,2}월", n.get("text", ""))), None)
    def six_weeks(label):
        import calendar
        year, month = map(int,re.findall(r"[0-9]+",label))
        first, count=calendar.monthrange(year,month)
        return ((first+1)%7)+count>35
    calendar = wait_xml("06-calendar", lambda x: selected_node(x, "캘린더", radio=True) is not None and displayed_month(x))
    for _ in range(14):
        if six_weeks(displayed_month(calendar)): break
        old = displayed_month(calendar)
        tap_label("07-prev","이전 달")
        calendar=wait_xml("08-other-month",lambda x: displayed_month(x) and displayed_month(x)!=old)
    require(six_weeks(displayed_month(calendar)), "six-week calendar not established")
    old=displayed_month(calendar)
    def swiped(x1,y1,x2,y2):
        shell("input","swipe",str(x1),str(y1),str(x2),str(y2),"400");time.sleep(.45)
    def agenda(tree):
        return [n for n in tree.iter("node") if re.fullmatch(r"[0-9]{1,2}월 [0-9]{1,2}일 경기",n.get("text",""))]
    def retry(tree):
        return [n for n in tree.iter("node") if n.get("text","") in ("다시 시도","다시 불러오기","새로고침","다시시도")]
    def visible(n):
        a,b,c,d=rect(n)
        return c>a and d>b and d>0 and b<bottom
    shell("cmd","window","user-rotation","lock","1")
    compact=wait_xml("09-landscape",lambda x:x.get("rotation")=="1" and displayed_month(x)==old and selected_node(x,"결과") is not None,40)
    # Use the actual calendar scroll viewport, not the gap above the bottom bar.
    parent = {child: node for node in compact.iter() for child in node}
    title = find(compact, old)[0]
    host = parent.get(title)
    while host is not None and host.get("scrollable") != "true":
        host = parent.get(host)
    if host is not None:
        left, top, right, bottom = rect(host)
        require(bottom-top>=45, "candidate fixture has no calendar scroll viewport")
    else:
        left, top, right, _ = rect(title)
        _, nav_top, _, _ = rect(selected_node(compact, "결과"))
        bottom = min(nav_top-45, top+85)
        require(bottom-top>=45, "control fixture has no calendar gesture lane")
    print(f"Calendar gesture viewport: {(left,top,right,bottom)} scrollable={host is not None}", flush=True)
    x=(left+right)//2
    start_y=bottom-6; end_y=top+6
    seen_header=False
    for k in range(18):
        shot=xml_snapshot("10-agenda")
        seen_header=seen_header or bool([n for n in agenda(shot) if visible(n)])

        # The offline/empty/error state exposes the app's actual retry action under the selected day.
        found=[n for n in retry(shot) if visible(n)]
        if found: break
        swiped(x,start_y,x,end_y)
    if not found:
        print(f"Agenda diagnostics seen_day_header={seen_header}; labels={[(n.get('text'),n.get('bounds')) for n in shot.iter('node') if n.get('text') and 'android' not in n.get('package','')][:18]}")
    require(bool(found),"Calendar agenda retry unreachable after scrolling month")
    require(seen_header, "Retry visible but selected-date agenda never reached")
    tap(found[0])
    print("CALENDAR_COMPACT_AGENDA_RETRY_VISIBLE_AND_TAPPED")
    for k in range(18):
        shot=xml_snapshot("11-back-to-top")
        if displayed_month(shot)==old and find(shot,"이전 달"):break
        swiped(x,end_y,x,start_y)
    require(displayed_month(shot)==old and bool(find(shot,"이전 달")),"Cannot return to original calendar month")
    require(not permission_granted(),"Permission mutated")
    print("CALENDAR_COMPACT_SCROLL_ROUNDTRIP")
finally:
    if installed:
        try:
            verify_guest_isolation("after smoke")
        finally:
            adb("uninstall", package, check=False)

PY_LOTTE_REGULAR
