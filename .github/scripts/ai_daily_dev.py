#!/usr/bin/env python3
"""Autonomous multi-agent Android developer script with multimodal Telegram inbox."""

import base64
import json
import mimetypes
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
API_KEY = os.environ.get("GEMINI_API_KEY", "").strip()
TG_TOKEN = os.environ.get("TELEGRAM_BOT_TOKEN", "").strip()
TG_CHAT_ID = os.environ.get("TELEGRAM_CHAT_ID", "").strip()

# Role-based model chains matched to available quotas
PLANNER_MODELS = [
    "gemini-3.5-flash-lite",
    "gemini-3.1-flash-lite",
    "gemini-3.8-flash",
    "gemini-4-hydrogen",
]

CODER_MODELS = [
    "gemini-4-hydrogen",
    "gemini-3.8-flash",
    "gemini-3.6-flash",
    "gemini-3-flash",
    "gemini-3.5-flash-lite",
]

REVIEWER_MODELS = [
    "gemini-3.8-flash",
    "gemini-3.6-flash",
    "gemini-3-flash",
    "gemini-3.5-flash-lite",
]

TEXT_DOC_EXTS = {
    ".txt", ".md", ".log", ".kt", ".kts", ".java",
    ".xml", ".json", ".csv", ".yml", ".yaml", ".properties",
}
MEDIA_EXT_MIME = {
    ".jpg": "image/jpeg",
    ".jpeg": "image/jpeg",
    ".png": "image/png",
    ".webp": "image/webp",
    ".ogg": "audio/ogg",
    ".oga": "audio/ogg",
    ".mp3": "audio/mpeg",
    ".wav": "audio/wav",
    ".m4a": "audio/mp4",
    ".mp4": "video/mp4",
    ".webm": "video/webm",
    ".pdf": "application/pdf",
}
MAX_MEDIA_BYTES = 15 * 1024 * 1024  # 15 MB inline limit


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


def download_tg_file(file_id: str, fallback_ext: str = "", default_mime: str = "") -> tuple[bytes, str, str] | None:
    info = tg_request("getFile", {"file_id": file_id})
    if not info or not info.get("ok"):
        return None
    file_path = info["result"].get("file_path", "")
    if not file_path:
        return None
    ext = Path(file_path).suffix.lower() or fallback_ext
    mime = default_mime or MEDIA_EXT_MIME.get(ext) or mimetypes.guess_type(file_path)[0] or "application/octet-stream"
    url = f"https://api.telegram.org/file/bot{TG_TOKEN}/{file_path}"
    try:
        with urllib.request.urlopen(url, timeout=60) as resp:
            raw = resp.read()
        return raw, ext, mime
    except Exception as e:
        print(f"Failed downloading Telegram file {file_path}: {e}")
        return None


def fetch_telegram_feedback() -> tuple[list[str], list[dict]]:
    """Read text, images, voice/audio, video, and document files from Telegram bot."""
    res = tg_request("getUpdates", {"timeout": 1})
    if not res or not res.get("ok"):
        return [], []

    updates = res.get("result", [])
    if not updates:
        return [], []

    text_requests: list[str] = []
    media_parts: list[dict] = []
    max_update_id = 0

    for upd in updates:
        upd_id = upd.get("update_id", 0)
        if upd_id > max_update_id:
            max_update_id = upd_id
        msg = upd.get("message") or {}
        chat_id = str((msg.get("chat") or {}).get("id", ""))
        if chat_id != TG_CHAT_ID:
            continue

        text = (msg.get("text") or msg.get("caption") or "").strip()
        if text and not text.startswith("/start"):
            text_requests.append(text)

        # Collect attached media or files
        candidates: list[tuple[str, str, str, str]] = []
        if msg.get("photo"):
            largest = msg["photo"][-1]
            candidates.append((largest["file_id"], ".jpg", "image/jpeg", "Photo/Screenshot"))
        if msg.get("voice"):
            candidates.append((msg["voice"]["file_id"], ".ogg", msg["voice"].get("mime_type", "audio/ogg"), "Voice message"))
        if msg.get("audio"):
            candidates.append((msg["audio"]["file_id"], ".mp3", msg["audio"].get("mime_type", "audio/mpeg"), "Audio"))
        if msg.get("video"):
            candidates.append((msg["video"]["file_id"], ".mp4", msg["video"].get("mime_type", "video/mp4"), "Video"))
        if msg.get("document"):
            doc = msg["document"]
            doc_name = doc.get("file_name", "file")
            ext = Path(doc_name).suffix.lower()
            candidates.append((doc["file_id"], ext, doc.get("mime_type", ""), f"Document ({doc_name})"))

        for file_id, fallback_ext, default_mime, label in candidates:
            downloaded = download_tg_file(file_id, fallback_ext, default_mime)
            if not downloaded:
                continue
            raw, ext, mime = downloaded
            if ext in TEXT_DOC_EXTS or mime.startswith("text/"):
                decoded = raw.decode("utf-8", errors="replace")[:30000]
                text_requests.append(f"[{label} content]:\n{decoded}")
            elif len(raw) <= MAX_MEDIA_BYTES and (
                mime.startswith(("image/", "audio/", "video/")) or mime == "application/pdf"
            ):
                media_parts.append({
                    "inlineData": {
                        "mimeType": mime,
                        "data": base64.b64encode(raw).decode("ascii"),
                    }
                })
                text_requests.append(f"[Attached {label} ({mime}) included for multimodal inspection]")
            else:
                text_requests.append(f"[Attached {label} skipped: unsupported type {mime} or size > 15MB]")

    if max_update_id > 0:
        tg_request("getUpdates", {"offset": max_update_id + 1, "timeout": 1})

    if text_requests:
        preview = "\n".join(f"• {m[:140]}" for m in text_requests[:5])
        tg_request(
            "sendMessage",
            {
                "chat_id": TG_CHAT_ID,
                "text": f"📥 Принял ваши запросы/файлы ({len(text_requests)} шт.), передаю агентам:\n{preview}",
            },
        )
    return text_requests, media_parts


def call_agent(role: str, models: list[str], prompt: str, media_parts: list[dict] | None = None, temperature: float = 0.25) -> dict:
    parts: list[dict] = [{"text": prompt}]
    if media_parts:
        parts.extend(media_parts)

    payload = {
        "contents": [{"parts": parts}],
        "generationConfig": {
            "responseMimeType": "application/json",
            "temperature": temperature,
        },
    }
    last_error = None
    for model in models:
        url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent?key={API_KEY}"
        req = urllib.request.Request(
            url,
            data=json.dumps(payload).encode("utf-8"),
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        try:
            with urllib.request.urlopen(req, timeout=150) as resp:
                data = json.loads(resp.read().decode("utf-8"))
            print(f"[{role}] Using model: {model}")
            text = data["candidates"][0]["content"]["parts"][0]["text"]
            return json.loads(text)
        except urllib.error.HTTPError as e:
            body = e.read().decode("utf-8", errors="replace")
            last_error = f"[{role}] Model {model} HTTP {e.code}: {body}"
            print(last_error)
            if e.code in (400, 404, 429, 503):
                continue
            raise RuntimeError(last_error) from e
    raise RuntimeError(f"[{role}] All models failed. Last error: {last_error}")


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
    user_requests, media_parts = fetch_telegram_feedback()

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
        requests_block = (
            "\nHIGH-PRIORITY USER REQUESTS / BUG REPORTS / MEDIA FROM TELEGRAM:\n"
            f"{joined}\nAnalyze any attached images, voice/audio, video, or logs carefully and prioritize them!\n"
        )

    # Agent 1: Planner / Triage Agent (fast + multimodal)
    plan_prompt = f"""You are the Triage & Planner Agent for the Android app 'Shkolyar' (Kotlin + Jetpack Compose).
{requests_block}
Recent commits:
{git_log}

Available Kotlin files:
{chr(10).join(files)}

Pick 1 to 3 files to inspect for today's highest-impact improvement (Telegram requests/media first, otherwise bug fix, crash/error handling, UI/UX polish, or performance optimization).
Avoid repeating the exact same area from recent commits.
Return JSON: {{"category": "bugfix|ui|perf|feature", "files": ["relative/path.kt"], "goal": "clear engineering goal"}}"""

    plan = call_agent("PlannerAgent", PLANNER_MODELS, plan_prompt, media_parts=media_parts)
    selected_files = [f for f in plan.get("files", []) if f in files][:3]
    if not selected_files:
        print("PlannerAgent selected no valid files.")
        return 1

    file_contents = {rel: (ROOT / rel).read_text(encoding="utf-8") for rel in selected_files}

    # Agent 2: Code Architect / Implementer Agent (strongest reasoning model)
    edit_prompt = f"""You are the Senior Android Implementer Agent for 'Shkolyar'.
Category: {plan.get('category', 'bugfix')}
Goal: {plan.get('goal', '')}
{requests_block}
Exact current contents of the selected files:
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

    result = call_agent("ImplementerAgent", CODER_MODELS, edit_prompt, media_parts=media_parts)
    edits = result.get("edits", [])
    summary = result.get("summary", "Улучшение кода и оптимизация")

    # Agent 3: Code Reviewer Agent (sanity check before applying)
    if edits:
        review_prompt = f"""You are the Code Reviewer Agent for 'Shkolyar' (Kotlin + Jetpack Compose).
Proposed summary: {summary}
Proposed edits:
{json.dumps(edits, ensure_ascii=False, indent=2)}

Check for syntax errors, missing imports, broken Compose state, or obvious regressions.
Return JSON: {{"approved": true/false, "reason": "short explanation"}}"""
        review = call_agent("ReviewerAgent", REVIEWER_MODELS, review_prompt, temperature=0.1)
        if not review.get("approved", True):
            print(f"ReviewerAgent rejected edits: {review.get('reason', '')}")
            name_match = re.search(r'versionName\s*=\s*"([^"]+)"', GRADLE_FILE.read_text(encoding="utf-8"))
            version = name_match.group(1) if name_match else "unknown"
            write_outputs(version, "Edits rejected by ReviewerAgent", False)
            return 0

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

    # Verify unit tests pass
    gradle_cmd = ["bash", "./gradlew", "testDebugUnitTest", "--console=plain"]
    java_home = os.environ.get("JAVA_HOME", "").strip()
    if java_home:
        gradle_cmd.append(f"-Dorg.gradle.java.home={java_home}")
    test_res = run(gradle_cmd, check=False)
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
