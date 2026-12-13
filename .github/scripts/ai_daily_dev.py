#!/usr/bin/env python3
"""Autonomous multi-agent Android developer script with multimodal Telegram inbox."""

from __future__ import annotations

import base64
import json
import mimetypes
import os
import re
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
GRADLE_FILE = ROOT / "app" / "build.gradle.kts"
API_KEY = os.environ.get("GEMINI_API_KEY", "").strip()
TG_TOKEN = os.environ.get("TELEGRAM_BOT_TOKEN", "").strip()
TG_CHAT_ID = os.environ.get("TELEGRAM_CHAT_ID", "").strip()

# Role-based Gemini API model chains (checked via /v1beta/models fallback if unavailable)
PLANNER_MODELS = [
    "gemini-2.5-flash",
    "gemini-2.5-flash-lite",
    "gemini-2.0-flash",
]

CODER_MODELS = [
    "gemini-2.5-pro",
    "gemini-2.5-flash",
    "gemini-2.0-flash",
]

REVIEWER_MODELS = [
    "gemini-2.5-flash",
    "gemini-2.5-flash-lite",
    "gemini-2.0-flash",
]

TEXT_DOC_EXTS = {
    ".txt", ".md", ".log", ".kt", ".kts", ".java",
    ".xml", ".json", ".csv", ".yml", ".yaml", ".properties", ".pro",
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
PROJECT_INCLUDE_EXTS = {
    ".kt", ".kts", ".xml", ".pro", ".yml", ".yaml", ".py", ".properties",
}
EXCLUDED_DIR_PARTS = {
    ".git", ".gradle", "build", "RedragonRGBSync", "__pycache__", ".idea",
}
PROTECTED_PATHS = {
    "debug.keystore",
    "debug.keystore.base64",
    "local.properties",
    "metadata.json",
}
MAX_MEDIA_BYTES = 15 * 1024 * 1024  # 15 MB inline limit
MAX_SELECTED_FILES = 5
MAX_FILE_LIST_IN_PROMPT = 160

_DISCOVERED_MODELS_CACHE: list[str] | None = None


def run(cmd: list[str], check: bool = True) -> subprocess.CompletedProcess:
    return subprocess.run(cmd, cwd=ROOT, text=True, capture_output=True, check=check)


def current_version_name() -> str:
    try:
        content = GRADLE_FILE.read_text(encoding="utf-8")
        match = re.search(r'versionName\s*=\s*"([^"]+)"', content)
        return match.group(1) if match else "unknown"
    except Exception:
        return "unknown"


def tg_request(method: str, params: dict | None = None) -> tuple[dict | None, int | None]:
    if not TG_TOKEN or not TG_CHAT_ID:
        return None, None
    url = f"https://api.telegram.org/bot{TG_TOKEN}/{method}"
    data = urllib.parse.urlencode(params or {}).encode("utf-8")
    req = urllib.request.Request(url, data=data, method="POST")
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            return json.loads(resp.read().decode("utf-8")), resp.status
    except urllib.error.HTTPError as e:
        body = e.read().decode("utf-8", errors="replace")
        print(f"Telegram {method} HTTP {e.code}: {body[:300]}")
        return None, e.code
    except Exception as e:
        print(f"Telegram {method} error: {e}")
        return None, None


def send_tg_message(text: str) -> None:
    if not TG_TOKEN or not TG_CHAT_ID:
        return
    tg_request(
        "sendMessage",
        {
            "chat_id": TG_CHAT_ID,
            "text": text[:4000],
        },
    )


def acknowledge_telegram_updates(max_update_id: int) -> None:
    if max_update_id <= 0:
        return
    res, _ = tg_request("getUpdates", {"offset": max_update_id + 1, "timeout": 1})
    if res and res.get("ok"):
        print(f"Committed Telegram offset -> {max_update_id + 1}")
    else:
        print(f"Warning: failed to commit Telegram offset {max_update_id + 1}")


def download_tg_file(file_id: str, fallback_ext: str = "", default_mime: str = "") -> tuple[bytes, str, str] | None:
    info, _ = tg_request("getFile", {"file_id": file_id})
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


def _collect_message_content(
    msg: dict,
    text_requests: list[str],
    media_parts: list[dict],
    prefix: str = "",
) -> None:
    if not msg:
        return
    text = (msg.get("text") or msg.get("caption") or "").strip()
    if text and not text.startswith("/start"):
        label_text = f"{prefix}{text}" if prefix else text
        text_requests.append(label_text)

    candidates: list[tuple[str, str, str, str]] = []
    if msg.get("photo"):
        largest = msg["photo"][-1]
        candidates.append((largest["file_id"], ".jpg", "image/jpeg", f"{prefix}Photo/Screenshot"))
    if msg.get("voice"):
        candidates.append((msg["voice"]["file_id"], ".ogg", msg["voice"].get("mime_type", "audio/ogg"), f"{prefix}Voice message"))
    if msg.get("audio"):
        candidates.append((msg["audio"]["file_id"], ".mp3", msg["audio"].get("mime_type", "audio/mpeg"), f"{prefix}Audio"))
    if msg.get("video"):
        candidates.append((msg["video"]["file_id"], ".mp4", msg["video"].get("mime_type", "video/mp4"), f"{prefix}Video"))
    if msg.get("document"):
        doc = msg["document"]
        doc_name = doc.get("file_name", "file")
        ext = Path(doc_name).suffix.lower()
        candidates.append((doc["file_id"], ext, doc.get("mime_type", ""), f"{prefix}Document ({doc_name})"))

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


def fetch_telegram_feedback() -> tuple[list[str], list[dict], int]:
    """Read text, replies, edits, images, voice/audio, video, and files without committing offset early."""
    if not TG_TOKEN or not TG_CHAT_ID:
        return [], [], 0

    res, status = tg_request("getUpdates", {"timeout": 1})
    if status == 409:
        print("Telegram webhook active (409 Conflict); deleting webhook without dropping updates.")
        tg_request("deleteWebhook", {"drop_pending_updates": "false"})
        res, status = tg_request("getUpdates", {"timeout": 1})

    if not res or not res.get("ok"):
        return [], [], 0

    updates = res.get("result", [])
    if not updates:
        return [], [], 0

    text_requests: list[str] = []
    media_parts: list[dict] = []
    max_update_id = 0

    for upd in updates:
        upd_id = int(upd.get("update_id", 0) or 0)
        if upd_id > max_update_id:
            max_update_id = upd_id

        msg = upd.get("message") or upd.get("edited_message") or {}
        chat_id = str((msg.get("chat") or {}).get("id", ""))
        if chat_id != TG_CHAT_ID:
            continue

        reply = msg.get("reply_to_message")
        if isinstance(reply, dict):
            _collect_message_content(reply, text_requests, media_parts, prefix="[Replied context] ")

        is_edited = "edited_message" in upd
        _collect_message_content(msg, text_requests, media_parts, prefix="[Edited] " if is_edited else "")

    return text_requests, media_parts, max_update_id


def discover_generate_content_models() -> list[str]:
    """Fetch available Gemini models from Google AI Studio API as a dynamic fallback."""
    global _DISCOVERED_MODELS_CACHE
    if _DISCOVERED_MODELS_CACHE is not None:
        return _DISCOVERED_MODELS_CACHE

    if not API_KEY:
        _DISCOVERED_MODELS_CACHE = []
        return []

    url = "https://generativelanguage.googleapis.com/v1beta/models"
    req = urllib.request.Request(
        url,
        headers={"x-goog-api-key": API_KEY},
        method="GET",
    )
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            data = json.loads(resp.read().decode("utf-8"))
        candidates: list[str] = []
        for m in data.get("models", []):
            name = m.get("name", "")
            short = name.removeprefix("models/")
            methods = m.get("supportedGenerationMethods", [])
            if "generateContent" not in methods:
                continue
            if not short.startswith("gemini-"):
                continue
            lower = short.lower()
            if any(skip in lower for skip in ("embedding", "imagen", "veo", "tts", "audio", "robotics", "computer-use")):
                continue
            candidates.append(short)

        def rank(model_name: str) -> tuple[int, int, str]:
            is_latest = 0 if "2.5" in model_name else (1 if "2.0" in model_name else 2)
            is_pro = 0 if "pro" in model_name else (1 if "flash" in model_name and "lite" not in model_name else 2)
            return (is_latest, is_pro, model_name)

        _DISCOVERED_MODELS_CACHE = sorted(candidates, key=rank)
        print(f"Discovered Gemini models: {_DISCOVERED_MODELS_CACHE[:8]}")
        return _DISCOVERED_MODELS_CACHE
    except Exception as e:
        print(f"Failed listing Gemini models: {e}")
        _DISCOVERED_MODELS_CACHE = []
        return []


def extract_json_payload(raw_text: str) -> dict:
    cleaned = raw_text.strip()
    if cleaned.startswith("```"):
        cleaned = re.sub(r"^```(?:json)?\s*", "", cleaned, flags=re.IGNORECASE)
        cleaned = re.sub(r"\s*```$", "", cleaned)
        cleaned = cleaned.strip()
    try:
        return json.loads(cleaned)
    except json.JSONDecodeError:
        start = cleaned.find("{")
        end = cleaned.rfind("}")
        if start != -1 and end > start:
            return json.loads(cleaned[start:end + 1])
        raise


def extract_response_text(data: dict) -> str:
    candidates = data.get("candidates") or []
    if not candidates:
        block_reason = (data.get("promptFeedback") or {}).get("blockReason")
        raise RuntimeError(f"Empty Gemini candidates (blockReason={block_reason})")
    candidate = candidates[0]
    parts = ((candidate.get("content") or {}).get("parts")) or []
    text_chunks = [
        p["text"]
        for p in parts
        if isinstance(p, dict) and not p.get("thought") and isinstance(p.get("text"), str)
    ]
    joined = "\n".join(text_chunks).strip()
    if not joined:
        finish_reason = candidate.get("finishReason")
        raise RuntimeError(f"Empty text in Gemini response (finishReason={finish_reason})")
    return joined


def call_agent(
    role: str,
    models: list[str],
    prompt: str,
    media_parts: list[dict] | None = None,
    temperature: float = 0.25,
) -> dict:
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
    body_bytes = json.dumps(payload).encode("utf-8")

    # Build deduplicated candidate chain (static priority list + discovered models fallback)
    candidate_models = list(dict.fromkeys(models))
    discovered_added = False
    last_error = None
    idx = 0

    while idx < len(candidate_models):
        model = candidate_models[idx]
        idx += 1
        url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"

        for attempt in range(3):
            req = urllib.request.Request(
                url,
                data=body_bytes,
                headers={
                    "Content-Type": "application/json",
                    "x-goog-api-key": API_KEY,
                },
                method="POST",
            )
            try:
                with urllib.request.urlopen(req, timeout=180) as resp:
                    data = json.loads(resp.read().decode("utf-8"))
                print(f"[{role}] Using model: {model}")
                raw_text = extract_response_text(data)
                return extract_json_payload(raw_text)
            except urllib.error.HTTPError as e:
                err_body = e.read().decode("utf-8", errors="replace")
                last_error = f"[{role}] Model {model} HTTP {e.code}: {err_body[:400]}"
                print(last_error)
                if e.code in (429, 500, 502, 503, 504) and attempt < 2:
                    delay = 4 * (attempt + 1)
                    print(f"[{role}] Transient HTTP {e.code}; retrying in {delay}s...")
                    time.sleep(delay)
                    continue
                if e.code in (400, 404, 429, 500, 502, 503, 504):
                    if e.code == 404 and not discovered_added:
                        discovered_added = True
                        for dm in discover_generate_content_models():
                            if dm not in candidate_models:
                                candidate_models.append(dm)
                    break
                raise RuntimeError(last_error) from e
            except (urllib.error.URLError, TimeoutError, json.JSONDecodeError, RuntimeError) as e:
                last_error = f"[{role}] Model {model} attempt {attempt + 1} failed: {e}"
                print(last_error)
                if attempt < 2:
                    time.sleep(3 * (attempt + 1))
                    continue
                break

    raise RuntimeError(f"[{role}] All models failed. Last error: {last_error}")


def list_project_files() -> list[str]:
    """List relevant Android & CI project files while strictly excluding RedragonRGBSync and binaries."""
    candidates: list[str] = []
    scan_roots = [
        ROOT / "app" / "src",
        ROOT / ".github",
    ]
    explicit_files = [
        ROOT / "app" / "build.gradle.kts",
        ROOT / "app" / "proguard-rules.pro",
        ROOT / "build.gradle.kts",
        ROOT / "settings.gradle.kts",
    ]

    for p in explicit_files:
        if p.is_file():
            candidates.append(p.relative_to(ROOT).as_posix())

    for root_dir in scan_roots:
        if not root_dir.exists():
            continue
        for p in root_dir.rglob("*"):
            if not p.is_file():
                continue
            rel_parts = p.relative_to(ROOT).parts
            if any(part in EXCLUDED_DIR_PARTS for part in rel_parts):
                continue
            rel = p.relative_to(ROOT).as_posix()
            if rel in PROTECTED_PATHS:
                continue
            if p.suffix.lower() in PROJECT_INCLUDE_EXTS:
                candidates.append(rel)

    deduped = sorted(set(candidates))

    def priority(path: str) -> tuple[int, str]:
        if path.endswith(".kt") and "app/src/main/" in path:
            return (0, path)
        if path.endswith(".kt") and "app/src/test/" in path:
            return (1, path)
        if path in ("app/build.gradle.kts", "app/proguard-rules.pro") or path.endswith("AndroidManifest.xml") or path.endswith("strings.xml") or path.endswith("network_security_config.xml"):
            return (2, path)
        return (3, path)

    return [p for p in sorted(deduped, key=priority)[:MAX_FILE_LIST_IN_PROMPT]]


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
        clean_summary = " ".join(summary.splitlines()).strip()
        with open(gh_out, "a", encoding="utf-8") as f:
            f.write(f"version={version}\n")
            f.write(f"changed={'true' if changed else 'false'}\n")
            f.write(f"summary={clean_summary}\n")


def apply_edits(edits: list[dict], allowed_files: set[str]) -> tuple[int, list[str]]:
    applied = 0
    errors: list[str] = []
    for edit in edits:
        rel = (edit.get("path") or "").strip()
        old_text = edit.get("old_text") or ""
        new_text = edit.get("new_text")
        if rel not in allowed_files or rel in PROTECTED_PATHS:
            errors.append(f"Skipped disallowed path: {rel}")
            continue
        if not old_text or new_text is None or old_text == new_text:
            errors.append(f"Skipped empty/no-op edit for {rel}")
            continue
        p = ROOT / rel
        if not p.is_file():
            errors.append(f"File does not exist: {rel}")
            continue
        text = p.read_text(encoding="utf-8")
        if old_text in text:
            p.write_text(text.replace(old_text, new_text, 1), encoding="utf-8")
            applied += 1
        else:
            msg = f"old_text not found verbatim in {rel}"
            print(f"Warning: {msg}")
            errors.append(msg)
    return applied, errors


def run_unit_tests() -> tuple[bool, str]:
    gradle_cmd = ["bash", "./gradlew", "testDebugUnitTest", "--console=plain"]
    java_home = os.environ.get("JAVA_HOME", "").strip()
    if java_home:
        gradle_cmd.append(f"-Dorg.gradle.java.home={java_home}")
    test_res = run(gradle_cmd, check=False)
    if test_res.returncode == 0:
        return True, ""
    tail = "\n".join([
        test_res.stdout[-2500:],
        test_res.stderr[-2500:],
    ]).strip()
    return False, tail


def main() -> int:
    version = current_version_name()
    summary = "No changes made"
    changed = False
    user_requests: list[str] = []
    media_parts: list[dict] = []
    max_update_id = 0
    should_ack_updates = False

    try:
        user_requests, media_parts, max_update_id = fetch_telegram_feedback()

        if user_requests:
            preview = "\n".join(f"• {m[:140]}" for m in user_requests[:5])
            send_tg_message(
                f"📥 Принял запросы/файлы ({len(user_requests)} шт.), запускаю AI-агентов:\n{preview}"
            )

        if not API_KEY:
            print("GEMINI_API_KEY is not set; skipping AI edits.")
            summary = "Scheduled build without GEMINI_API_KEY"
            if user_requests:
                send_tg_message("⚠️ GEMINI_API_KEY не задан в Secrets репозитория. Сообщения оставлены в очереди.")
            elif max_update_id > 0:
                should_ack_updates = True
            return 0

        files = list_project_files()
        git_log = run(["git", "log", "-n", "10", "--oneline"], check=False).stdout.strip()

        requests_block = ""
        if user_requests:
            joined = "\n".join(f"- {r}" for r in user_requests)
            requests_block = (
                "\nHIGH-PRIORITY USER REQUESTS / BUG REPORTS / MEDIA FROM TELEGRAM:\n"
                f"{joined}\nAnalyze any attached images, voice/audio, video, or logs carefully and prioritize them!\n"
            )

        # Agent 1: Planner / Triage Agent
        plan_prompt = f"""You are the Triage & Planner Agent for the Android app 'Scholar' (Kotlin + Jetpack Compose, package by.schoolbypro).
{requests_block}
Recent commits:
{git_log}

Available project files:
{chr(10).join(files)}

Pick 1 to {MAX_SELECTED_FILES} files to inspect for today's highest-impact improvement (Telegram requests/media first, otherwise bug fix, crash/error handling, UI/UX polish, or unit test improvement).
Avoid modifying RedragonRGBSync or keystores. Avoid repeating the exact same area from recent commits unless requested.
Return JSON: {{"category": "bugfix|ui|perf|feature|test", "files": ["relative/path"], "goal": "clear engineering goal"}}"""

        plan = call_agent("PlannerAgent", PLANNER_MODELS, plan_prompt, media_parts=media_parts)
        selected_files = [f for f in plan.get("files", []) if f in files][:MAX_SELECTED_FILES]
        if not selected_files:
            print("PlannerAgent selected no valid files.")
            summary = "PlannerAgent selected no valid files"
            if user_requests:
                send_tg_message("⚠️ AI-планировщик не смог выбрать файлы под запрос. Запросы сохранены в очереди.")
            elif max_update_id > 0:
                should_ack_updates = True
            return 0

        allowed_set = set(selected_files)
        last_feedback = ""

        # Agent 2 + Agent 3 + Unit Tests with 1x self-healing retry
        for attempt in range(2):
            file_contents = {
                rel: (ROOT / rel).read_text(encoding="utf-8")
                for rel in selected_files
                if (ROOT / rel).is_file()
            }
            feedback_block = ""
            if last_feedback:
                feedback_block = (
                    "\nPREVIOUS ATTEMPT FAILED. FIX EVERY ISSUE BELOW:\n"
                    f"{last_feedback}\n"
                )

            edit_prompt = f"""You are the Senior Android Implementer Agent for 'Scholar' (Kotlin + Jetpack Compose, package by.schoolbypro).
Category: {plan.get('category', 'bugfix')}
Goal: {plan.get('goal', '')}
{requests_block}{feedback_block}
Exact current contents of the selected files:
{json.dumps(file_contents, ensure_ascii=False, indent=2)}

Return JSON with exact, minimal search-and-replace edits that compile cleanly with Kotlin/Compose:
{{
  "summary": "Short 1-sentence summary in Russian of what was improved",
  "edits": [
    {{
      "path": "relative/path",
      "old_text": "exact existing substring from the file",
      "new_text": "replacement substring"
    }}
  ]
}}
Rules:
- old_text MUST match the file content verbatim.
- Ensure every newly referenced symbol/function/resource is imported and exists.
- Make 1-5 safe, high-quality edits. Do not break existing tests."""

            result = call_agent("ImplementerAgent", CODER_MODELS, edit_prompt, media_parts=media_parts)
            edits = result.get("edits") or []
            candidate_summary = (result.get("summary") or "Улучшение кода и оптимизация").strip()

            if not edits:
                last_feedback = "ImplementerAgent returned empty edits list."
                print(last_feedback)
                continue

            review_prompt = f"""You are the Code Reviewer Agent for 'Scholar' (Kotlin + Jetpack Compose).
Goal: {plan.get('goal', '')}
Proposed summary: {candidate_summary}
Proposed edits:
{json.dumps(edits, ensure_ascii=False, indent=2)}

Check for syntax errors, missing imports, unresolved references, broken Compose state, or regressions.
Return JSON: {{"approved": true/false, "reason": "short explanation"}}"""

            review = call_agent("ReviewerAgent", REVIEWER_MODELS, review_prompt, temperature=0.1)
            if not review.get("approved", True):
                reason = review.get("reason", "Rejected without details")
                print(f"ReviewerAgent rejected edits (attempt {attempt + 1}): {reason}")
                last_feedback = f"ReviewerAgent rejected previous edits: {reason}"
                continue

            applied, apply_errors = apply_edits(edits, allowed_set)
            if applied == 0:
                run(["git", "checkout", "--", "."], check=False)
                last_feedback = "Could not apply edits: " + "; ".join(apply_errors)
                print(last_feedback)
                continue

            tests_ok, test_tail = run_unit_tests()
            if not tests_ok:
                print(f"Unit tests failed (attempt {attempt + 1})! Reverting before retry/exit.")
                print(test_tail)
                run(["git", "checkout", "--", "."], check=False)
                last_feedback = f"Gradle unit tests failed:\n{test_tail}"
                continue

            # Success!
            summary = candidate_summary
            version = bump_version()
            changed = True
            should_ack_updates = True
            print(f"Applied {applied} edits, tests passed, bumped version to {version}")
            return 0

        # Both attempts failed
        run(["git", "checkout", "--", "."], check=False)
        summary = "Edits reverted after failed review or unit tests"
        if user_requests:
            send_tg_message(
                f"❌ Не удалось применить изменения (тесты или проверка кода не прошли):\n{last_feedback[-600:]}\n"
                "Сообщения оставлены в очереди."
            )
        return 0

    except Exception as e:
        print(f"Fatal error in ai_daily_dev.py: {e}")
        run(["git", "checkout", "--", "."], check=False)
        summary = f"Bot error: {str(e)[:120]}"
        if user_requests:
            send_tg_message(f"❌ Ошибка AI-бота: {str(e)[:500]}\nСообщения оставлены в очереди.")
        return 1
    finally:
        if should_ack_updates and max_update_id > 0:
            acknowledge_telegram_updates(max_update_id)
        write_outputs(version, summary, changed)


if __name__ == "__main__":
    sys.exit(main())
