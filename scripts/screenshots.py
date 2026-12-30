#!/usr/bin/env python3
"""Install the debug APK on a running emulator, enter demo mode and capture every tab."""
import glob
import os
import re
import shutil
import subprocess
import time
import xml.etree.ElementTree as ET

PACKAGE = "by.schoolbypro.debug"
OUT = "screenshots"
TABS = [
    ("home", ("Home", "Главная", "Галоўная")),
    ("diary", ("Diary", "Дневник", "Дзённік")),
    ("report", ("Report Card", "Табель")),
    ("subjects", ("Subjects", "Предметы", "Прадметы")),
    ("profile", ("Profile", "Профиль", "Профіль")),
]


DEADLINE = time.time() + 20 * 60
SHOTS = set()
SERIAL = "emulator-5554"
APK_PATH = None


def log(message):
    line = time.strftime("%H:%M:%S ") + message
    print(line, flush=True)
    with open(os.path.join(OUT, "progress.txt"), "a") as f:
        f.write(line + "\n")


def _reconnect():
    for args in (("reconnect",), ("wait-for-device",)):
        try:
            subprocess.run(["adb", "-s", SERIAL, *args], check=False, capture_output=True, timeout=15)
        except Exception:
            pass


def adb(*args, check=True, timeout=90):
    if time.time() > DEADLINE:
        raise SystemExit("Out of time")
    attempts = 3 if check else 1
    error = None
    for attempt in range(attempts):
        try:
            return subprocess.run(
                ["adb", "-s", SERIAL, *args], check=check, capture_output=True, timeout=timeout
            ).stdout
        except subprocess.TimeoutExpired as exc:
            log("adb timed out: " + " ".join(args))
            error = exc
        except subprocess.CalledProcessError as exc:
            log(f"adb failed ({exc.returncode}): " + " ".join(args))
            error = exc
        if attempt + 1 < attempts:
            time.sleep(2)
            _reconnect()
    if check:
        raise error
    return b""


def shell(command, check=True):
    return adb("shell", command, check=check)


def restart_emulator():
    """Relaunch the CI emulator with the same renderer after a lost connection."""
    avd_name = os.environ.get("ANDROID_AVD_NAME", "test")
    avd_home = os.environ.get("ANDROID_AVD_HOME", os.path.expanduser("~/.android/avd"))
    if not os.path.isdir(os.path.join(avd_home, avd_name + ".avd")):
        log("restart_emulator: AVD not found, cannot restart")
        return False
    emulator = shutil.which("emulator")
    if not emulator:
        sdk = os.environ.get("ANDROID_HOME", "/usr/local/lib/android/sdk")
        emulator = os.path.join(sdk, "emulator", "emulator")
    log("restarting emulator")
    try:
        subprocess.run(["adb", "-s", SERIAL, "emu", "kill"], check=False, capture_output=True, timeout=10)
    except Exception:
        pass
    time.sleep(2)
    proc = subprocess.Popen(
        [emulator, "-avd", avd_name, "-port", "5554", "-no-window", "-gpu", "lavapipe",
         "-noaudio", "-no-boot-anim", "-no-snapshot"],
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
    )
    deadline = min(DEADLINE, time.time() + 180)
    while time.time() < deadline:
        if proc.poll() is not None:
            log("emulator exited during restart")
            return False
        try:
            out = subprocess.run(
                ["adb", "-s", SERIAL, "shell", "getprop", "sys.boot_completed"],
                capture_output=True, timeout=10,
            ).stdout.strip()
        except Exception:
            out = b""
        if out == b"1":
            log("emulator restarted")
            return True
        time.sleep(3)
    log("emulator restart timed out")
    return False


def reinstall_apk():
    """Wait until PackageManager sees our package after a restart; reinstall if missing."""
    deadline = min(DEADLINE, time.time() + 90)
    while time.time() < deadline:
        try:
            out = subprocess.run(
                ["adb", "-s", SERIAL, "shell", "pm", "path", PACKAGE],
                capture_output=True, timeout=10,
            ).stdout.strip()
        except Exception:
            out = b""
        if out:
            return True
        time.sleep(2)
    if APK_PATH:
        log("package missing after restart, reinstalling")
        adb("install", "-r", APK_PATH)
        return True
    return False


def shot(name):
    log("shot " + name)
    # Let the caller retry this tab after a disconnect, including a truncated capture.
    data = adb("exec-out", "screencap", "-p")
    if not data.startswith(b"\x89PNG\r\n\x1a\n") or not data.endswith(b"IEND\xae\x42\x60\x82"):
        raise RuntimeError(f"Incomplete screenshot: {name}")
    with open(os.path.join(OUT, name + ".png"), "wb") as f:
        f.write(data)
    SHOTS.add(name)


def tap(pattern, attempts=4):
    regex = re.compile(pattern, re.IGNORECASE)
    for _ in range(attempts):
        shell("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml", check=False)
        raw = shell("cat /sdcard/ui.xml", check=False)
        try:
            nodes = list(ET.fromstring(raw).iter("node"))
        except ET.ParseError:
            nodes = []
        for node in nodes:
            text_values = (
                node.get("text", ""),
                node.get("content-desc", ""),
                node.get("resource-id", ""),
            )
            if any(regex.search(value) for value in text_values):
                if node.get("package") not in ("", PACKAGE):
                    continue
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
                shell(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
                log(f"tapped {pattern} at {(x1 + x2) // 2},{(y1 + y2) // 2}")
                time.sleep(3)
                return True
        time.sleep(2)
    log("Not found: " + pattern)
    return False


def find_tab(tree, labels):
    # Compose may expose the name on a virtual child. Prefer the nearest control.
    # An already selected Role.Tab is reported as selected but not clickable.
    for node in reversed(list(tree.iter("node"))):
        if node.get("package") != PACKAGE or node.get("enabled") == "false":
            continue
        if node.get("selected") != "true" and node.get("clickable") != "true":
            continue
        for child in node.iter("node"):
            if child.get("package") == PACKAGE and child.get("content-desc") in labels:
                return node, child.get("content-desc")
    return None


def select_tab(labels):
    # Use the tab's accessible name and bounds. System bars move between emulator images.
    for _ in range(4):
        shell("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml", check=False)
        try:
            tree = ET.fromstring(shell("cat /sdcard/ui.xml", check=False))
        except ET.ParseError:
            continue
        match = find_tab(tree, labels)
        if match is not None:
            node, label = match
            if node.get("selected") == "true":
                log("Selected tab: " + label)
                return
            bounds = re.findall(r"-?\d+", node.get("bounds", ""))
            if len(bounds) == 4:
                x1, y1, x2, y2 = map(int, bounds)
                if 0 <= x1 < x2 and 0 <= y1 < y2:
                    shell(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
        time.sleep(2)
    raise RuntimeError(f"Tab selection not confirmed: {labels[0]}")


def enter_demo(theme):
    shell("cmd uimode night " + ("yes" if theme == "dark" else "no"))
    shell("pm clear " + PACKAGE)
    shell(f"pm grant {PACKAGE} android.permission.POST_NOTIFICATIONS", check=False)
    shell(f"am start -W -n {PACKAGE}/by.schoolbypro.ui.MainActivity")
    time.sleep(8)
    shot(f"{theme}-0-login")
    if not tap(".*(Демо-режим|[Dd]emo).*\\(.*"):
        if not tap(".*(Демо|Demo).*"):
            raise RuntimeError("Demo mode entry was not found.")
    app_visible = False
    for attempt in range(8):
        time.sleep(2)
        shell("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml", check=False)
        raw = shell("cat /sdcard/ui.xml", check=False)
        try:
            nodes = list(ET.fromstring(raw).iter("node"))
            app_nodes = [node for node in nodes if node.get("package") == PACKAGE]
        except ET.ParseError:
            app_nodes = []
        app_text = " | ".join(
            value for node in app_nodes
            for value in (node.get("text", ""), node.get("content-desc", ""))
            if value
        )
        if app_nodes:
            log(f"demo UI attempt {attempt + 1}: {app_text[:500]}")
        if any(re.search(r"Главная|Home|Today", app_text, re.IGNORECASE) for _ in (0,)):
            app_visible = True
            break
    if not app_visible:
        raise RuntimeError("Demo mode did not reach the app navigation UI.")


def capture_tab(theme, index, name, labels):
    select_tab(labels)
    shot(f"{theme}-{index}-{name}")
    shell("input swipe 540 1800 540 700 400", check=False)
    time.sleep(2)
    shot(f"{theme}-{index}-{name}-scrolled")
    shell("input swipe 540 700 540 1800 200", check=False)
    time.sleep(2)


def run(theme):
    SHOTS.clear()
    enter_demo(theme)
    for index, (name, labels) in enumerate(TABS, 1):
        try:
            capture_tab(theme, index, name, labels)
        except (subprocess.CalledProcessError, subprocess.TimeoutExpired, RuntimeError) as error:
            log(f"{theme}-{name}: device lost ({error}); restarting emulator and resuming")
            if not restart_emulator() or not reinstall_apk():
                raise
            enter_demo(theme)
            capture_tab(theme, index, name, labels)
    expected = {f"{theme}-0-login"} | {
        f"{theme}-{index}-{name}{suffix}"
        for index, (name, _) in enumerate(TABS, 1) for suffix in ("", "-scrolled")
    }
    if expected != SHOTS:
        raise RuntimeError(f"Missing screenshots: {sorted(expected - SHOTS)}")
    log(f"{theme}: captured {len(SHOTS)} shots")


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    apks = glob.glob("app/build/outputs/apk/debug/*.apk")
    if not apks:
        raise SystemExit("Debug APK not found; run ./gradlew assembleDebug first.")
    APK_PATH = apks[0]
    adb("install", "-r", APK_PATH)
    # Static frames: the app honours "Remove animations", and uiautomator needs an idle UI.
    for key in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        shell(f"settings put global {key} 0")
    try:
        failed_themes = []
        for theme in ("light", "dark"):
            for attempt in range(1, 4):
                try:
                    run(theme)
                    break
                except Exception as error:
                    log(f"{theme} attempt {attempt} failed: {error}")
                    if attempt == 3 or not restart_emulator():
                        failed_themes.append(theme)
                        break
                    log(f"{theme}: retrying after emulator restart")
    finally:
        with open(os.path.join(OUT, "logcat.txt"), "wb") as f:
            f.write(adb("logcat", "-d", "-t", "5000", check=False, timeout=30))
    if failed_themes:
        raise SystemExit(f"Screenshot capture failed for: {', '.join(failed_themes)}")
