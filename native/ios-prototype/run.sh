#!/bin/bash
# PROTOTYPE for #763. Builds the simulator app and opens it: native/ios-prototype/run.sh ["iPhone 17"]
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); android=$here/../android; repo=$here/../..
phone=${1:-iPhone 17}
export JAVA_HOME=${KETTLE_JAVA_HOME:-/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home}
export ANDROID_HOME=${ANDROID_HOME:-$HOME/Library/Android/sdk}
(cd "$android" && ./gradlew -q :ui:linkDebugFrameworkIosSimulatorArm64 :ui:assembleIosSimulatorArm64MainResources 2>&1 | { grep -vE '^w: |^$' || true; })
fw=$android/ui/build/bin/iosSimulatorArm64/debugFramework
app=$here/build/KettleProto.app
rm -rf "$app"; mkdir -p "$app/compose-resources"
xcrun -sdk iphonesimulator swiftc -module-name ProtoApp -parse-as-library -target arm64-apple-ios17.0-simulator \
  -F "$fw" -framework KettleProto -lsqlite3 "$here/App.swift" -o "$app/KettleProto"
cp "$here/Info.plist" "$app/"
cp -R "$repo/content" "$app/content"
cp -R "$android/ui/build/generated/compose/resourceGenerator/assembledResources/iosSimulatorArm64Main/." "$app/compose-resources/"
codesign -s - --force "$app" >/dev/null 2>&1
xcrun simctl boot "$phone" 2>/dev/null || true
open "$(xcode-select -p)/../Applications/DeviceHub.app" 2>/dev/null || open -a Simulator
xcrun simctl bootstatus "$phone" >/dev/null
xcrun simctl install "$phone" "$app"
xcrun simctl launch --terminate-running-process "$phone" com.casco.kettle.proto
