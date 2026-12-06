#!/usr/bin/env python3
"""Autonomous daily Android developer script powered by Gemini API + Telegram Inbox."""

import json
import os
import re
import subprocess
import sys
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
GRADLE_FILE = ROOT / "app" / "build.gradle.kts"
DEFAULT_MODELS = [
    "antigravity",
    "gemini-4-hydrogen",
    "gemini-3.8-flash",
    "gemini-3.6-flash",
    "gemini-3-flash",
    "gemini-3.5-flash-lite",
]
ENV_MODEL = os.environ.get("GEMINI_MODEL", "").strip()
MODELS = ([ENV_MODEL] if ENV_MODEL else []) + [m for m in DEFAULT_MODELS if m != ENV_MODEL]
API_KEY = os.environ.get("GEMINI_API_KEY", "").strip()
TG_TOKEN = os.environ.get("TELEGRAM_BOT_TOKEN", "").strip()
TG_CHAT_ID = os.environ.get("TELEGRAM_CHAT_ID", "").strip()


def run(cmd: list[str], check: bool = True) -> subprocess.CompletedProcess:
    return subprocess.run(cmd, cwd=ROOT, text=True, capture_output=True, check=check)


def tg_request(method: str, params: dict | None = None) -> dict | None:
    if not TG_TOKEN or not TG_CHAT_ID:
        return None
    url = f"https://api.telegram.org/bot{TG_TOKEN}/{method}"
    data = urllib.parse.urlencode(params or {}).encode("utf-8")
    req = urllib.request.Request(url, data=data, method="POST")
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except Exception as e:
        print(f"Telegram {method} error: {e}")
        return None


def fetch_telegram_feedback() -> list[str]:
    """Read new user messages (bugs/suggestions/advice) from Telegram bot."""
    res = tg_request("getUpdates", {"timeout": 1})
    if not res or not res.get("ok"):
        return []

    updates = res.get("result", [])
    if not updates:
        return []

    messages: list[str] = []
    max_update_id = 0
    for upd in updates:
        upd_id = upd.get("update_id", 0)
        if upd_id > max_update_id:
            max_update_id = upd_id
        msg = upd.get("message") or {}
        chat_id = str((msg.get("chat") or {}).get("id", ""))
        text = (msg.get("text") or "").strip()
        if chat_id == TG_CHAT_ID and text and not text.startswith("/start"):
            messages.append(text)

    if max_update_id > 0:
        # Acknowledge updates so they aren't re-read on the next run
        tg_request("getUpdates", {"offset": max_update_id + 1, "timeout": 1})

    if messages:
        preview = "\n".join(f"• {m}" for m in messages[:5])
        tg_request(
            "sendMessage",
            {
                "chat_id": TG_CHAT_ID,
                "text": f"📥 Принял ваши запросы ({len(messages)} шт.), беру в работу:\n{preview}",
            },
        )
    return messages


def call_gemini(prompt: str) -> dict:
    payload = {
        "contents": [{"parts": [{"text": prompt}]}],
        "generationConfig": {
            "responseMimeType": "application/json",
            "temperature": 0.3,
        },
    }
    last_error = None
    for model in MODELS:
        url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent?key={API_KEY}"
        req = urllib.request.Request(
            url,
            data=json.dumps(payload).encode("utf-8"),
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        try:
            with urllib.request.urlopen(req, timeout=120) as resp:
                data = json.loads(resp.read().decode("utf-8"))
            print(f"Using model: {model}")
            text = data["candidates"][0]["content"]["parts"][0]["text"]
            return json.loads(text)
        except urllib.error.HTTPError as e:
            body = e.read().decode("utf-8", errors="replace")
            last_error = f"Model {model} HTTP {e.code}: {body}"
            print(last_error)
            if e.code in (404, 429, 503):
                continue
            raise RuntimeError(last_error) from e
    raise RuntimeError(f"All Gemini models failed. Last error: {last_error}")


def list_kotlin_files() -> list[str]:
    src = ROOT / "app" / "src"
    return sorted(p.relative_to(ROOT).as_posix() for p in src.rglob("*.kt"))


def bump_version() -> str:
    content = GRADLE_FILE.read_text(encoding="utf-8")

    code_match = re.search(r"versionCode\s*=\s*(\d+)", content)
    name_match = re.search(r'versionName\s*=\s*"([^"]+)"', content)
    if not code_match or not name_match:
        raise RuntimeError("Could not find versionCode or versionName in app/build.gradle.kts")

    new_code = int(code_match.group(1)) + 1
    old_name = name_match.group(1)

    beta_match = re.match(r"^(.*-beta)(\d+)$", old_name)
    if beta_match:
        prefix, num_str = beta_match.groups()
        new_name = f"{prefix}{int(num_str) + 1:0{len(num_str)}d}"
    else:
        new_name = f"{old_name}-b{new_code}"

    content = re.sub(r"versionCode\s*=\s*\d+", f"versionCode = {new_code}", content, count=1)
    content = re.sub(r'versionName\s*=\s*"[^"]+"', f'versionName = "{new_name}"', content, count=1)
    GRADLE_FILE.write_text(content, encoding="utf-8")
    return new_name


def write_outputs(version: str, summary: str, changed: bool) -> None:
    gh_out = os.environ.get("GITHUB_OUTPUT")
    if gh_out:
        with open(gh_out, "a", encoding="utf-8") as f:
            f.write(f"version={version}\n")
            f.write(f"changed={'true' if changed else 'false'}\n")
            f.write(f"summary={summary.replace(chr(10), ' ')}\n")


def main() -> int:
    user_requests = fetch_telegram_feedback()

    if not API_KEY:
        print("GEMINI_API_KEY is not set; skipping AI edits.")
        name_match = re.search(r'versionName\s*=\s*"([^"]+)"', GRADLE_FILE.read_text(encoding="utf-8"))
        version = name_match.group(1) if name_match else "unknown"
        write_outputs(version, "Scheduled build without GEMINI_API_KEY", False)
        return 0

    files = list_kotlin_files()
    git_log = run(["git", "log", "-n", "10", "--oneline"], check=False).stdout.strip()

    requests_block = ""
    if user_requests:
        joined = "\n".join(f"- {r}" for r in user_requests)
        requests_block = f"\nHIGH-PRIORITY USER REQUESTS / BUG REPORTS / ADVICE FROM TELEGRAM:\n{joined}\nPrioritize addressing these user requests first!\n"

    # Step 1: Ask Gemini which 1-3 files to inspect
    plan_prompt = f"""You are an expert Android (Kotlin + Jetpack Compose) engineer working on 'Shkolyar' (SchoolsBy Design client).
{requests_block}
Recent commits:
{git_log}

Available Kotlin files:
{chr(10).join(files)}

Pick 1 to 3 files to inspect for a high-impact improvement today (addressing any Telegram user requests first, otherwise bug fix, crash/error handling, compiler warning, UI/UX polish, or performance optimization).
Avoid repeating the exact same area from recent commits.
Return JSON: {{"files": ["relative/path.kt"], "goal": "short description"}}"""

    plan = call_gemini(plan_prompt)
    selected_files = [f for f in plan.get("files", []) if f in files][:3]
    if not selected_files:
        print("No valid files selected by Gemini.")
        return 1

    file_contents = {rel: (ROOT / rel).read_text(encoding="utf-8") for rel in selected_files}

    # Step 2: Ask Gemini for exact search/replace edits
    edit_prompt = f"""You are implementing a focused improvement in the Android project 'Shkolyar'.
Goal: {plan.get('goal', '')}
{requests_block}
Here are the exact current contents of the selected files:
{json.dumps(file_contents, ensure_ascii=False, indent=2)}

Return JSON with exact, minimal search-and-replace edits that compile cleanly with Kotlin/Compose:
{{
  "summary": "Short 1-sentence summary in Russian of what was improved",
  "edits": [
    {{
      "path": "relative/path.kt",
      "old_text": "exact existing substring from the file",
      "new_text": "replacement substring"
    }}
  ]
}}
Rules:
- old_text MUST match the file content verbatim.
- Make 1-3 safe, high-quality edits. Do not break existing tests."""

    result = call_gemini(edit_prompt)
    edits = result.get("edits", [])
    summary = result.get("summary", "Улучшение кода и оптимизация")

    applied = 0
    for edit in edits:
        rel = edit.get("path", "")
        old_text = edit.get("old_text", "")
        new_text = edit.get("new_text", "")
        if rel not in file_contents or not old_text or old_text == new_text:
            continue
        p = ROOT / rel
        text = p.read_text(encoding="utf-8")
        if old_text in text:
            p.write_text(text.replace(old_text, new_text, 1), encoding="utf-8")
            applied += 1
        else:
            print(f"Warning: old_text not found in {rel}")

    if applied == 0:
        print("No edits could be applied; reverting.")
        run(["git", "checkout", "--", "."], check=False)
        name_match = re.search(r'versionName\s*=\s*"([^"]+)"', GRADLE_FILE.read_text(encoding="utf-8"))
        version = name_match.group(1) if name_match else "unknown"
        write_outputs(version, "No edits applied", False)
        return 0

    # Step 3: Verify unit tests pass
    test_res = run(["./gradlew", "testDebugUnitTest", "--console=plain"], check=False)
    if test_res.returncode != 0:
        print("Unit tests failed after edits! Reverting changes.")
        print(test_res.stdout[-2000:])
        print(test_res.stderr[-2000:])
        run(["git", "checkout", "--", "."], check=False)
        name_match = re.search(r'versionName\s*=\s*"([^"]+)"', GRADLE_FILE.read_text(encoding="utf-8"))
        version = name_match.group(1) if name_match else "unknown"
        write_outputs(version, "Edits reverted because unit tests failed", False)
        return 0

    new_version = bump_version()
    print(f"Applied {applied} edits, tests passed, bumped version to {new_version}")
    write_outputs(new_version, summary, True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
