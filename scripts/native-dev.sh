#!/usr/bin/env bash
# The native app's dev loop on macOS/Linux: build the debug app, install it on a phone, launch it.
#
# Installs com.casco.kettle.dev only, which sits beside the Play install; nothing here can touch
# com.casco.kettle.
#
# Usage: scripts/native-dev.sh [--device <adb serial or ip:port>]
#   --device  the adb serial to use when more than one device is attached. Wireless debugging works
#             too, and outlasts a flaky cable: pair once (`adb pair`), `adb connect`, then pass its
#             ip:port here.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"

# Per call, not ANDROID_SERIAL, which would outlive the script in the caller's terminal.
target=()
while [ $# -gt 0 ]; do
  case "$1" in
    --device) target=(-s "$2"); shift ;;
    *) echo "unknown option: $1" >&2; exit 2 ;;
  esac
  shift
done

step() { printf '\n\033[36m== %s\033[0m\n' "$1"; }

step 'Build the app'
"$root/native/android/gradlew" -p "$root/native/android" :app:assembleDebug

# Not Gradle's installDebug: it streams the APK into the installer, and on a Galaxy S21 (Android 15)
# the debug APK, which is large, arrived failing its v2 signature digest while a plain copy of the
# same file matched byte for byte. That USB link also kept dropping, so the streaming may not be the
# whole cause; --no-streaming, which copies first and then installs, worked every time.
step 'Install the app (com.casco.kettle.dev)'
adb ${target[@]+"${target[@]}"} install -r --no-streaming \
  "$root/native/android/app/build/outputs/apk/debug/app-debug.apk"

step 'Launch'
adb ${target[@]+"${target[@]}"} shell am start -n com.casco.kettle.dev/com.casco.kettle.MainActivity
