#!/bin/bash
# Xcode's first build phase: `:ios`'s framework for the platform and configuration being built, and Compose's
# resources (strings, fonts, drawings) into the app.
set -euo pipefail

# Xcode opened from the Dock passes no shell environment on, so what a terminal would have set is looked for.
if [ -z "${JAVA_HOME:-}" ]; then
  for jdk in "$(/usr/libexec/java_home -v 21 2>/dev/null || true)" \
    /opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home; do
    if [ -x "$jdk/bin/java" ]; then
      export JAVA_HOME=$jdk
      break
    fi
  done
fi
if [ -z "${ANDROID_HOME:-}" ] && [ -d "$HOME/Library/Android/sdk" ]; then
  export ANDROID_HOME=$HOME/Library/Android/sdk
fi

cd "$(dirname "$0")/../android"
exec ./gradlew :ios:embedAndSignAppleFrameworkForXcode
