#!/usr/bin/env bash
# Opens every route of the iPhone app by its kettle:// link in the simulator and checks the screen that
# shows, then leaves it by its own × or Back (#772): route-check.sh's twin. The matrix, and what it
# needs of the install, are in native/ios/KettleUITests/RouteCheck.swift. It stops at the first step
# that shows another screen, and says which.
#
# Run it by hand after touching navigation: CI runs it on an iPad on its side, and nowhere else. It only builds
# and tests com.casco.kettle.dev in the simulator, which it shuts down again if it wasn't already running. Each run
# ends a workout, and so leaves a session in that simulator's log.
#
# Usage: scripts/ios-route-check.sh [--device <simulator name or id>] [--landscape] [--smallest]
# The rail comes from 600pt wide and Library's pane from 840pt, so an iPad Pro 11-inch has one upright and both
# on its side. --landscape is for an iPad, as an iPhone stays upright, and so is --smallest, which first shrinks
# the window as far as iPadOS lets it go.
set -euo pipefail

device='iPhone 18 Pro'
landscape=''
smallest=''
while [ $# -gt 0 ]; do
  case "$1" in
    --device) device="$2"; shift ;;
    --landscape) landscape=1 ;;
    --smallest) smallest=1 ;;
    *) echo "unknown option: $1" >&2; exit 2 ;;
  esac
  shift
done

cd "$(dirname "$0")/../native/ios"
log="$(mktemp -t ios-route-check)"
# By its id, since two simulators can share a name: --device takes either, and a name is the last listed, on the
# newest iOS.
[[ "$device" =~ ^[0-9A-F-]{36}$ ]] && wanted="($device)" || wanted="    $device ("
id="$(xcrun simctl list devices available | grep -F "$wanted" | grep -oE '[0-9A-F-]{36}' | tail -1)" || true
[ -n "$id" ] || { echo "no simulator called $device" >&2; exit 2; }
running() { xcrun simctl list devices booted | grep -qF "$id"; }
was_running=yes
running || was_running=''

passed=yes
# TEST_RUNNER_ hands the variable to the test, which is skipped without it.
TEST_RUNNER_ROUTE_CHECK=1 TEST_RUNNER_LANDSCAPE="$landscape" TEST_RUNNER_SMALLEST="$smallest" \
  xcodebuild test -project Kettle.xcodeproj -scheme Kettle -derivedDataPath build \
  -destination "platform=iOS Simulator,id=$id" -only-testing:KettleUITests/RouteCheck \
  </dev/null >"$log" 2>&1 || passed=''
[ -n "$was_running" ] || xcrun simctl shutdown "$id" 2>/dev/null || true

grep '^STEP ' "$log" | sed 's/^STEP //' || true
# The count is the last thing a full run prints: without it a run that tested nothing would pass.
count="$(sed -n 's/^STEPS //p' "$log")"
if [ -z "$passed" ] || [ -z "$count" ]; then
  grep 'error:' "$log" | sort -u >&2 || true
  printf '\n\033[31mThe route check failed. Log: %s\033[0m\n' "$log" >&2
  exit 1
fi
rm -f "$log"
printf '\n\033[32mAll %s steps landed where they should.\033[0m\n' "$count"
