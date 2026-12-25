#!/usr/bin/env bash
# Installs the Android SDK pieces this project needs into a PERSISTENT location.
#
# Why $HOME and not /tmp: GitHub Codespaces wipes /tmp on stop/restart, while the
# home directory and workspace persist. A $HOME/android-sdk survives idle stops,
# so builds resume without a multi-GB reinstall after every restart.
#
# Usage:
#   scripts/bootstrap-android-sdk.sh            # installs into $HOME/.android-sdk
#   ANDROID_SDK_ROOT=/some/path scripts/bootstrap-android-sdk.sh
set -euo pipefail

SDK_ROOT="${ANDROID_SDK_ROOT:-$HOME/.android-sdk}"
CMDLINE_DIR="$SDK_ROOT/cmdline-tools/latest"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

if [ -x "$CMDLINE_DIR/bin/sdkmanager" ]; then
    SDK_COMPLETE=true
    for package in \
        platform-tools \
        platforms/android-35 \
        platforms/android-36 \
        platforms/android-37 \
        build-tools/35.0.0 \
        build-tools/36.0.0 \
        build-tools/37.0.0 \
        emulator \
        system-images/android-35/default/x86_64; do
        if [ ! -d "$SDK_ROOT/$package" ]; then
            SDK_COMPLETE=false
            break
        fi
    done
    if [ "$SDK_COMPLETE" = true ]; then
        echo "Android SDK already present at $SDK_ROOT"
        exit 0
    fi
fi

mkdir -p "$SDK_ROOT/cmdline-tools"
TMP_ZIP="$TMP_DIR/cmdtools.zip"
echo "Downloading command line tools..."
curl -fsSL -o "$TMP_ZIP" \
    https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
unzip -q -o "$TMP_ZIP" -d "$SDK_ROOT/cmdline-tools"
mv "$SDK_ROOT/cmdline-tools/cmdline-tools" "$CMDLINE_DIR"

yes | "$CMDLINE_DIR/bin/sdkmanager" --sdk_root="$SDK_ROOT" --licenses >/dev/null 2>&1 || true

echo "Installing SDK packages into $SDK_ROOT ..."
"$CMDLINE_DIR/bin/sdkmanager" --sdk_root="$SDK_ROOT" \
    "platform-tools" \
    "platforms;android-35" \
    "platforms;android-36" \
    "platforms;android-37" \
    "build-tools;35.0.0" \
    "build-tools;36.0.0" \
    "build-tools;37.0.0" \
    "emulator" \
    "system-images;android-35;default;x86_64"

echo "Done. Export before building:"
echo "  export ANDROID_HOME=$SDK_ROOT ANDROID_SDK_ROOT=$SDK_ROOT"
