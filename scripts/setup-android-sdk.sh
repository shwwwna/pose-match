#!/usr/bin/env bash
# Installs the Android SDK pieces this project needs and points Gradle at them. Linux only; safe to re-run.
# Usage: scripts/setup-android-sdk.sh [sdk-folder]   (default: $ANDROID_HOME, then ~/android-sdk)
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
sdk="${1:-${ANDROID_HOME:-$HOME/android-sdk}}"
manager="$sdk/cmdline-tools/latest/bin/sdkmanager"

if [ ! -x "$manager" ]; then
  tmp="$(mktemp -d)"
  trap 'rm -rf "$tmp"' EXIT
  zip="$(curl -fsSL https://dl.google.com/android/repository/repository2-3.xml |
    grep -oE 'commandlinetools-linux-[0-9]+_latest\.zip' | sort -t- -k3 -V | tail -1)"
  curl -fsSL -o "$tmp/tools.zip" "https://dl.google.com/android/repository/$zip"
  unzip -q "$tmp/tools.zip" -d "$tmp"
  mkdir -p "$sdk/cmdline-tools"
  mv "$tmp/cmdline-tools" "$sdk/cmdline-tools/latest"
fi

(yes || true) | "$manager" --sdk_root="$sdk" --licenses >/dev/null
"$manager" --sdk_root="$sdk" "platform-tools" "platforms;android-36" "build-tools;35.0.0" >/dev/null
echo "sdk.dir=$sdk" > "$root/local.properties"
echo "Android SDK ready in $sdk"
