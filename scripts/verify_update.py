"""Check a signed Scholar update against the previous public APK, offline."""

import argparse
from dataclasses import dataclass
import re
import shutil
import subprocess
from typing import FrozenSet, Optional


# Public signing certificate of Scholar v1.0.0-beta34 (also used by beta20–26).
SCHOLAR_CERTIFICATE = "b0d69f65facaca43e71cac8275bf139fb33a5dcf254b0f8e0f31ec7003920b5a"


@dataclass(frozen=True)
class Release:
    version: str
    code: int
    min_sdk: int
    certificate: str
    abis: FrozenSet[str]


def parse_release(badging: str, certificates: str) -> Release:
    package = re.search(
        r"^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", badging, re.M
    )
    sdk = re.search(r"^(?:minSdkVersion|sdkVersion):'(\d+)'", badging, re.M)
    if not package or not sdk:
        raise ValueError("Missing APK version or minimum SDK in aapt2 output")
    if package[1] != "by.schoolbypro" or "application-debuggable" in badging.splitlines():
        raise ValueError("Expected a non-debuggable by.schoolbypro APK")

    # Build Tools 37 labels the v2 signer by scheme instead of index. Check the
    # signer count independently and never substitute a public-key digest.
    counts = re.findall(r"^Number of signers: (.*)$", certificates, re.M)
    lines = [line for line in certificates.splitlines() if "certificate SHA-256 digest:" in line]
    if counts != ["1"] or len(lines) != 1:
        raise ValueError("Expected exactly one APK signing certificate")
    signer = re.fullmatch(r"(?:Signer #1|V2 Signer:) certificate SHA-256 digest: ([0-9a-fA-F]{64})", lines[0])
    if not signer:
        raise ValueError("Unexpected APK signing certificate format")
    if "CN=Android Debug" in certificates:
        raise ValueError("APK signed with the Android debug key")
    # Scholar ships native AndroidX libraries in a single universal APK.
    native = re.search(r"^native-code:(.*)$", badging, re.M)
    abis = frozenset(re.findall(r"'([^']+)'", native[1])) if native else frozenset()
    if not abis:
        raise ValueError("Missing native ABIs in aapt2 output")
    return Release(package[3], int(package[2]), int(sdk[1]), signer[1].lower(), abis)


def inspect_apk(path: str, *, check_alignment: bool = False) -> Release:
    def run(tool, *args):
        executable = shutil.which(tool)
        if not executable:
            raise ValueError(f"Add Android SDK build-tools to PATH: missing {tool}")
        return subprocess.check_output([executable, *args, path], encoding="utf-8")

    certificates = run("apksigner", "verify", "--verbose", "--print-certs")
    release = parse_release(run("aapt2", "dump", "badging"), certificates)
    if check_alignment:
        # Check the final signed file without changing any bytes.
        run("zipalign", "-c", "-P", "16", "4")
    return release


def version_key(version: str) -> tuple:
    # Match UpdateChecker: a higher versionCode alone won't trigger an in-app update.
    match = re.fullmatch(r"([0-9]+)\.([0-9]+)\.([0-9]+)(?:-(alpha|beta|rc)([0-9]+))?", version)
    if not match:
        raise ValueError(f"Unsupported Scholar version: {version}")
    major, minor, patch, phase, number = match.groups()
    key = (int(major), int(minor), int(patch), ("alpha", "beta", "rc", None).index(phase), int(number or 0))
    if max(key) > 2**31 - 1:
        raise ValueError(f"Version component exceeds Android Int range: {version}")
    return key


def verify_update(previous: Release, candidate: Release, tag: str, previous_tag: Optional[str] = None) -> None:
    if previous_tag is not None and previous_tag != f"v{previous.version}":
        raise ValueError(f"Expected {previous_tag}, previous APK contains {previous.version}")
    if tag != f"v{candidate.version}":
        raise ValueError(f"Expected {tag}, APK contains {candidate.version}")
    if candidate.certificate != previous.certificate:
        raise ValueError(f"Signing certificate differs from {previous.version}")
    if previous.certificate != SCHOLAR_CERTIFICATE:
        raise ValueError("Both APKs must use the official Scholar signing certificate")
    if candidate.code <= previous.code:
        raise ValueError(f"versionCode must exceed {previous.code} ({previous.version})")
    if version_key(candidate.version) <= version_key(previous.version):
        raise ValueError(f"versionName must be newer than {previous.version}")
    if candidate.min_sdk > previous.min_sdk:
        raise ValueError(f"Minimum SDK increased from {previous.min_sdk} to {candidate.min_sdk}")
    missing = previous.abis - candidate.abis
    if missing:
        raise ValueError(f"APK dropped supported ABIs: {', '.join(sorted(missing))}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("previous_apk")
    parser.add_argument("candidate_apk")
    parser.add_argument("tag", help="e.g. v1.0.0-rc1")
    parser.add_argument("--previous-tag", help="tag used to download the previous APK")
    args = parser.parse_args()
    try:
        old = inspect_apk(args.previous_apk)
        new = inspect_apk(args.candidate_apk, check_alignment=True)
        verify_update(old, new, args.tag, args.previous_tag)
    except (ValueError, OSError, subprocess.CalledProcessError) as error:
        parser.error(str(error))
    print(f"{old.version} ({old.code}) -> {new.version} ({new.code}), minSdk {new.min_sdk}")
    print(f"Native ABIs: {', '.join(sorted(new.abis))}; APK alignment verified (16 KiB)")
    print(f"Signing certificate SHA-256: {new.certificate}")
