#!/usr/bin/env python3
"""Install the debug APK on a running emulator, enter demo mode and capture every tab."""
import glob
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PACKAGE = "by.schoolbypro.debug"
OUT = "screenshots"
TABS = [
    ("home", 0),
    ("diary", 1),
    ("report", 2),
    ("subjects", 3),
    ("profile", 4),
]


DEADLINE = time.time() + 20 * 60


def log(message):
    line = time.strftime("%H:%M:%S ") + message
    print(line, flush=True)
    with open(os.path.join(OUT, "progress.txt"), "a") as f:
        f.write(line + "\n")


def adb(*args, check=True, timeout=90):
    if time.time() > DEADLINE:
        raise SystemExit("Out of time")
    try:
        return subprocess.run(["adb", *args], check=check, capture_output=True, timeout=timeout).stdout
    except subprocess.TimeoutExpired:
        log("adb timed out: " + " ".join(args))
        if check:
            raise
        return b""


def shell(command, check=True):
    return adb("shell", command, check=check)


def shot(name):
    log("shot " + name)
    with open(os.path.join(OUT, name + ".png"), "wb") as f:
        f.write(adb("exec-out", "screencap", "-p"))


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


def tap_navigation_slot(slot):
    centers = (108, 324, 540, 756, 972)
    if slot not in range(len(centers)):
        return False
    shell(f"input tap {centers[slot]} 2260")
    log(f"tapped navigation slot {slot} at {centers[slot]},2260")
    time.sleep(4)
    return True


def run(theme):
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
    for index, (name, slot) in enumerate(TABS, 1):
        if not tap_navigation_slot(slot):
            raise RuntimeError(f"Tab was not found: {name}")
        time.sleep(2)
        shell("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml", check=False)
        raw = shell("cat /sdcard/ui.xml", check=False)
        try:
            nodes = list(ET.fromstring(raw).iter("node"))
            app_nodes = [node for node in nodes if node.get("package") == PACKAGE]
        except ET.ParseError:
            app_nodes = []
        if not app_nodes:
            raise RuntimeError(f"App UI was not visible after tab: {name}")
        shot(f"{theme}-{index}-{name}")
        shell("input swipe 540 1800 540 700 400")
        time.sleep(2)
        shot(f"{theme}-{index}-{name}-scrolled")
        shell("input swipe 540 700 540 1800 200")
        time.sleep(2)


os.makedirs(OUT, exist_ok=True)
apks = glob.glob("app/build/outputs/apk/debug/*.apk")
if not apks:
    raise SystemExit("Debug APK not found; run ./gradlew assembleDebug first.")
adb("install", "-r", apks[0])
# Static frames: the app honours "Remove animations", and uiautomator needs an idle UI.
for key in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    shell(f"settings put global {key} 0")
try:
    failed_themes = []
    for theme in ("light", "dark"):
        try:
            run(theme)
        except Exception as error:
            log(f"{theme} failed: {error}")
            failed_themes.append(theme)
finally:
    with open(os.path.join(OUT, "logcat.txt"), "wb") as f:
        f.write(adb("logcat", "-d", "-t", "5000", check=False))
if failed_themes:
    raise SystemExit(f"Screenshot capture failed for: {', '.join(failed_themes)}")
