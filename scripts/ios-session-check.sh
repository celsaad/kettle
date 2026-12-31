#!/usr/bin/env bash
# Runs the iPhone runner's repeatable checks in the simulator, unattended (#776): session-check.sh's twin.
# Leaving the count-in, the cues' cadence, sounds off, process death on a set and on a rest with Resume and
# with Finish, a rest that runs out while the app is away, the alerts iOS shows for a workout left alone, and a
# forgotten one ending past its limit (seconds, by a debug-only launch argument), the app closed too. Each check
# prints PASS or FAIL. The sessions are driven, and their files read, by native/ios/KettleUITests/SessionCheck.swift;
# the cues are read here, from the lines a debug build logs for each.
#
# Run it by hand after touching the runner or its iPhone host; CI skips it. It only touches
# com.casco.kettle.dev in the simulator: its data is put back after, a failing run included, and the simulator
# is shut down again if it wasn't already running.
#
# What a simulator can't show is by hand on a phone: it never freezes an app that is off screen, so the time
# asleep, a call, the ringer on silent, the haptic and an alert's own sound are not checked here. The alerts need
# Kettle's permission in that simulator: the run answers iOS's question with Allow, but can't undo an earlier No.
#
# About four minutes, most of them the workouts' own time. Nothing heavy alongside: it times the cues.
#
# Usage: scripts/ios-session-check.sh [--device <simulator name>]
# Not -e: a check that fails says so and the run goes on; the setup's steps exit themselves.
set -uo pipefail

device='iPhone 18 Pro'
while [ $# -gt 0 ]; do
  case "$1" in
    --device) device="$2"; shift ;;
    *) echo "unknown option: $1" >&2; exit 2 ;;
  esac
  shift
done

package=com.casco.kettle.dev
library="$(cd "$(dirname "$0")" && pwd)/session-check-library.yaml"
cd "$(dirname "$0")/../native/ios" || exit 1
work="$(mktemp -d)"
log="$work/xcodebuild.log"
xcode() {
  xcodebuild "$@" -project Kettle.xcodeproj -scheme Kettle -derivedDataPath build \
    -destination "platform=iOS Simulator,name=$device" </dev/null >>"$log" 2>&1
}
# Asked each time: installing the app can move its folder. Asked again too, since a look-up can fail once, and
# fails outright rather than say nothing: what it names is deleted from.
data() {
  local folder
  for _ in 1 2 3 4 5; do
    folder="$(xcrun simctl get_app_container "$device" "$package" data 2>/dev/null)"
    if [ -n "$folder" ] && [ -d "$folder/Documents" ]; then echo "$folder"; return 0; fi
    sleep 1
  done
  echo "Couldn't find the app's folder in the simulator." >&2
  return 1
}

passed=0
failed=0
check() {
  # check <name> <0 for a pass> [what was seen instead]
  if [ "$2" = 0 ]; then
    passed=$((passed + 1)); printf '\033[32mPASS\033[0m %s\n' "$1"
  else
    failed=$((failed + 1)); printf '\033[31mFAIL\033[0m %s%s\n' "$1" "${3:+ ($3)}"
  fi
}

was_running=''
xcrun simctl list devices booted | grep -qF "    $device (" && was_running=yes
# What the app held before: nothing touched yet, some data (its backup is in $work), or none.
before=untouched
restore() {
  local code=$? home
  trap - EXIT
  trap '' INT TERM HUP
  if [ "$before" != untouched ]; then
    # The test's half first, after an interrupted run: it would go on clearing sessions.
    xcrun simctl terminate "$device" com.casco.kettle.uitests.xctrunner 2>/dev/null
    xcrun simctl terminate "$device" "$package" 2>/dev/null
    if ! home="$(data)"; then
      echo 'The app still holds the check library: nothing was put back.' >&2; code=1
    else
      rm -rf "$home/Library/Application Support/runner" "$home/Documents/exercise-tracker"
      if [ "$before" = none ]; then
        echo 'The app had no data, and has none again.'
      elif cp -Rp "$work/exercise-tracker" "$home/Documents/" &&
        diff -r "$work/exercise-tracker" "$home/Documents/exercise-tracker"; then
        echo "The app's data is as it was."
      else
        echo "The app's data differs from its backup." >&2; code=1
      fi
    fi
  fi
  [ -n "$was_running" ] || xcrun simctl shutdown "$device" 2>/dev/null
  if [ "$code" = 0 ]; then
    rm -rf "$work"
  else
    [ "$before" = some ] && kept=", the app's data with it"
    echo "Kept $work for a look${kept:-}." >&2
  fi
  exit "$code"
}
trap restore EXIT
trap 'exit 130' INT TERM HUP

echo 'Building'
xcode build-for-testing || { grep 'error:' "$log" | sort -u >&2; exit 1; }
if [ -z "$was_running" ]; then
  xcrun simctl boot "$device" && xcrun simctl bootstatus "$device" >/dev/null || exit 1
fi
xcrun simctl install "$device" build/Build/Products/Debug-iphonesimulator/Kettle.app || exit 1
home="$(data)" || exit 1
if [ -n "$(find "$home/Library/Application Support/runner" -name '*.json' 2>/dev/null)" ]; then
  echo 'A session is running or waiting to be recovered: finish it first.' >&2; exit 1
fi
xcrun simctl terminate "$device" "$package" 2>/dev/null
if [ -d "$home/Documents/exercise-tracker" ]; then
  cp -Rp "$home/Documents/exercise-tracker" "$work/" &&
    diff -r "$home/Documents/exercise-tracker" "$work/exercise-tracker" || exit 1
  before=some
else
  before=none
fi
rm -rf "$home/Documents/exercise-tracker"
mkdir -p "$home/Documents/exercise-tracker"
cp "$library" "$home/Documents/exercise-tracker/exercises.yaml"

echo 'Running sessions'
began="$(date '+%Y-%m-%d %H:%M:%S')"
# TEST_RUNNER_ hands the variable to the test, which is skipped without it.
TEST_RUNNER_SESSION_CHECK=1 xcode test-without-building -only-testing:KettleUITests/SessionCheck
status=$?
while IFS= read -r line; do
  case "$line" in PASS*) check "${line#PASS }" 0 ;; *) check "${line#FAIL }" 1 ;; esac
done < <(grep -E '^(PASS|FAIL) ' "$log")
# A test that stopped short of its checks printed none of them.
[ "$status" = 0 ]; check 'every session ran to its end' $? "$(grep -m1 'error:' "$log" | sed 's/.*error: //')"

# --- The cues -------------------------------------------------------------------------------------

# One a line: epoch ms, played or skipped, which.
xcrun simctl spawn "$device" log show --start "$began" --style ndjson \
  --predicate 'process == "Kettle" AND eventMessage BEGINSWITH "Cue "' 2>/dev/null |
  python3 -c '
import datetime, json, sys
for line in sys.stdin:
    entry = json.loads(line)
    if not entry.get("eventMessage", "").startswith("Cue "): continue
    at = datetime.datetime.strptime(entry["timestamp"], "%Y-%m-%d %H:%M:%S.%f%z")
    print(round(at.timestamp() * 1000), *entry["eventMessage"].split()[1:3])
' > "$work/cues"
mark() { sed -n "s/^MARK $1 //p" "$log" | tail -1; }
# cues <from ms> <to ms> [played or skipped]
cues() { awk -v lo="${1:-0}" -v hi="${2:-0}" -v kind="${3:-}" '$1 >= lo && $1 <= hi && (kind == "" || $2 == kind)' "$work/cues"; }

# Each cue's time after the first step's start, as the engine is meant to sound it, and how late it was.
start="$(mark cues)"
cat > "$work/expected" <<'CUES'
-3000 TICK
-2000 TICK
-1000 TICK
0 EXERCISE_CHANGE
5000 MILESTONE
7000 TICK
8000 TICK
9000 TICK
10000 EXERCISE_CHANGE
11000 TICK
12000 TICK
13000 MILESTONE
13000 TICK
14000 EXERCISE_CHANGE
16000 TICK
17000 TICK
18000 TICK
CUES
cues "$((${start:-0} - 3500))" "$(mark cues-end)" played | awk -v start="${start:-0}" '{ print $1 - start, $3 }' > "$work/heard"
timing="$(paste -d' ' "$work/expected" "$work/heard" | awk '
  $2 != $4 { wrong = wrong " " $1 ":" $2 "/" $4 }
  { late = $3 - $1; if (late < 0) late = -late; if (late > worst) worst = late }
  END { print (wrong == "" && worst <= 100 ? "ok" : "bad"), worst " ms at worst" wrong }')"
[ "${timing%% *}" = ok ]; check "every cue of a workout, each within 100 ms of its second (${timing#* })" $? "$(tr '\n' ',' < "$work/heard")"

quiet="$(cues "$(mark quiet)" "$(mark quiet-end)" | wc -l | tr -d ' ')"
[ -n "$(mark quiet)" ] && [ "$quiet" = 0 ]; check 'with sounds off, no cue is tried' $? "$quiet"
away="$(cues "$(mark away)" "$(mark away-end)" played | wc -l | tr -d ' ')"
[ -n "$(mark away)" ] && [ "$away" = 0 ]; check 'nothing sounds while away, nor for what passed' $? "$away"
back="$(cues "$(mark back)" "$(mark back-end)" | awk '{ print $2, $3 }' | sort | uniq -c | xargs)"
[ "$back" = '3 played TICK' ]; check "after a return, a rest's last seconds are heard" $? "$back"
printf '\n%s passed, %s failed\n' "$passed" "$failed"
[ "$failed" = 0 ]
