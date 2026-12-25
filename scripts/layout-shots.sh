#!/usr/bin/env bash
# Screenshots of com.casco.kettle.dev in every window size group (#687), and one contact sheet per
# group, for a person to look over: layout is checked by eye on a device, and this repeats that look at
# each size docs/adaptive-layout-plan.md adds. It compares nothing; it names any shot it couldn't
# reach, carries on, and fails at the end if there was one.
#
# Drives the Resizable_API_37 emulator through window-sizes.sh's sizes (a phone, a phone's display cut
# to a split screen's height, an unfolded foldable, a tablet both ways), and in each takes Today, Library's three sections, an
# exercise and a program, Progress, a sheet, and the runner's steps: a set, a rest, the End early sheet,
# the completion and an interval. From 840dp the exercise and the program open in Library's pane.
#
# Needs the .dev APK installed (scripts/native-dev.sh), the emulator booted and unlocked with no session
# running, the device in English, and the seed library, whose names and ids the steps use. The runner's
# steps finish real sessions, so the .dev data folder is backed up first and put back after, byte for
# byte (checked), a failing or interrupted run included; the emulator is left a phone with its rotation
# free. It never touches com.casco.kettle.
#
# The pictures stay on this machine, in --out (a new temp folder by default, kept and named at the
# end): screenshots of a person's own data are theirs, and none of this is committed or uploaded.
# --data runs the shots on a data folder in place of .dev's own, laid out as files/exercise-tracker
# is, which is how the store's tablet captures are taken (#688, store/capture-log.js writes it);
# .dev's own is put back after all the same. The contact sheets are built with contact-sheet.swift on
# macOS, or ImageMagick's montage where there is one; with neither, the screenshots are left as they
# are.
#
# Usage: scripts/layout-shots.sh [--device <adb serial>] [--out <folder>] [--data <folder>]
#   [--size <size>]...
set -u

root="$(cd "$(dirname "$0")/.." && pwd)"
package=com.casco.kettle.dev
data="/data/data/$package"
receiver="$package/com.casco.kettle.shell.nav.NavigateReceiver"

target=()
out=''
data_in=''
sizes=()
while [ $# -gt 0 ]; do
  case "$1" in
    --device) target=(-s "$2"); shift ;;
    --out) out="$2"; shift ;;
    --data) data_in="$2"; shift ;;
    --size) sizes+=("$2"); shift ;;
    *) echo "unknown option: $1" >&2; exit 2 ;;
  esac
  shift
done
[ -z "$data_in" ] || [ -f "$data_in/exercises.yaml" ] ||
  { echo "--data wants a folder laid out as files/exercise-tracker is, with exercises.yaml in it." >&2; exit 2; }
a() { adb ${target[@]+"${target[@]}"} "$@"; }
# shellcheck source=window-sizes.sh
. "$root/scripts/window-sizes.sh"
# shellcheck source=device-ui.sh
. "$root/scripts/device-ui.sh"
[ ${#sizes[@]} -gt 0 ] || sizes=("${window_sizes[@]}")
out="${out:-$(mktemp -d "${TMPDIR:-/tmp}/kettle-layout.XXXXXX")}"
mkdir -p "$out"
work="$(mktemp -d "${TMPDIR:-/tmp}/kettle-layout-work.XXXXXX")"

as_app() { a exec-out run-as "$package" "$@"; }
checksums() { as_app sh -c "cd $data/files/exercise-tracker && find . -type f -exec md5sum {} + | sort -k2"; }

# Set once the run starts touching the app: a refusal before then leaves a running session, the
# window and the app as they were, since force-stopping would kill the runner's service mid-session.
started=0
backed_up=0
restore() {
  local code=$?
  # A second Ctrl-C mid-restore could land between the rm and the tar and leave the folder empty.
  trap '' INT TERM
  set +e
  [ "$started" = 1 ] || { rm -rf "$work"; exit "$code"; }
  reset_window_size
  a shell am force-stop "$package"
  if [ "$backed_up" = 1 ]; then
    # Synced before anything reads it back: an emulator killed soon after a restore that wasn't came
    # back with every file present and empty (#333).
    a shell "run-as $package sh -c 'rm -rf $data/no_backup/runner; [ -s /data/local/tmp/layout-shots.tar ] && cd $data && rm -rf files/exercise-tracker && tar -xf /data/local/tmp/layout-shots.tar; sync'"
    a shell rm -f /data/local/tmp/layout-shots.tar /data/local/tmp/layout-shots-in.tar
    if [ "$(checksums)" = "$(cat "$work/checksums")" ]; then
      echo "The .dev data folder is byte for byte as it was."
      rm -rf "$work"
    else
      echo "The .dev data folder differs from its backup: it's in $work/data.tar." >&2
      code=1
    fi
  else
    # Nothing was backed up, so nothing of the data was touched either.
    rm -rf "$work"
  fi
  exit "$code"
}
trap restore EXIT
trap 'exit 130' INT TERM

shows() { [ "$(screen | xpath "boolean(//node[@text='$1' or @content-desc='$1'])")" = true ]; }
wait_for() {
  local deadline=$((SECONDS + ${2:-10}))
  while [ "$SECONDS" -lt "$deadline" ]; do
    shows "$1" && return 0
    sleep 0.5
  done
  echo "  never showed '$1'" >&2
  return 1
}
tap_on() { tap "$1" || { echo "  nothing on screen reads '$1'" >&2; return 1; }; }
go() { a shell am broadcast -n "$receiver" --es url "'$1'" >/dev/null; }

# The display to capture: the Resizable AVD names it, and screencap warns without one.
display="$(a shell dumpsys SurfaceFlinger --display-id 2>/dev/null | awk '/^Display/ { print $2; exit }')"
shot() {
  # A moment for a transition to finish and the frame to settle, since nothing on screen says so.
  sleep 1.5
  a exec-out screencap -p ${display:+-d "$display"} > "$dir/$1.png"
  echo "  $1"
}
# A shot a step couldn't reach: named, and the run fails at the end.
missed=0
miss() { echo "  missed $1" >&2; missed=1; }

# A session is left unfinished only if a step fails: Back, End early's Save and end, then Done.
finish_session() {
  a shell input keyevent KEYCODE_BACK
  wait_for 'Save and end' && tap_on 'Save and end' && wait_for 'Done' && tap_on 'Done'
  sleep 1
}

shots_in() {
  go '/'
  wait_for 'Today' || return 1
  shot 01-today
  go '/library?section=workouts'; shot 02-library-workouts
  go '/library?section=programs'; shot 03-library-programs
  go '/library?section=exercises'; shot 04-library-exercises
  # Over Library, so from 840dp each opens in its pane, and narrower pushed over the list. Dumbbell
  # Strength's, as the runner's below, since it is the program store/capture-log.js logs, and these
  # shots are the store's too (#688): on that log each carries a history.
  { tap_on 'Dumbbell Goblet Squat' && wait_for 'YAML' && shot 05-exercise; } || miss 05-exercise
  go '/library?section=programs'
  { tap_on 'Dumbbell Strength · 4 Weeks' && wait_for 'Weeks' && shot 06-program; } || miss 06-program
  go '/progress'; shot 07-progress
  go '/history'; shot 08-sessions
  go '/workout-preview?workoutId=db-full-body-a'
  { wait_for 'Next up' && shot 09-sheet; } || miss 09-sheet
  a shell input keyevent KEYCODE_BACK
  # The runner, past its count-in: Swap shows on the running set (see route-check.sh). Started as
  # the program's Week 3 Day 5, the day capture-log.js leaves next, so it runs that day's fourth sets
  # as Today beside it says.
  go '/session?programId=dumbbell-strength&week=3&day=Day%205'
  if wait_for 'Swap' 15; then
    shot 10-runner-set
    { tap_on 'Log set' && wait_for 'Skip rest' && shot 11-runner-rest; } || miss 11-runner-rest
    a shell input keyevent KEYCODE_BACK
    { wait_for 'Save and end' && shot 12-runner-end-early; } || miss 12-runner-end-early
    { tap_on 'Save and end' && wait_for 'Done' && shot 13-runner-complete; } || miss 13-runner-complete
    tap_on 'Done'
    sleep 1
  else
    miss '10 to 13, the runner never started'
  fi
  go '/session?workoutId=emom-10'
  # The count-in, then the interval's first minute.
  sleep 7
  shot 14-runner-interval
  finish_session
}

# Rows of four, each tile 900px tall, so a group's sheet stays one image to scroll. Says why when
# there is none.
contact_sheet() {
  local sheet="$out/$1.png" tool="$work/contact-sheet"
  ls "$dir"/*.png >/dev/null 2>&1 || { echo "  no contact sheet: no shots" >&2; return 1; }
  if command -v swiftc >/dev/null 2>&1 && [ "$(uname)" = Darwin ]; then
    [ -x "$tool" ] || swiftc -O "$root/scripts/contact-sheet.swift" -o "$tool" ||
      { echo "  no contact sheet: contact-sheet.swift didn't compile" >&2; return 1; }
    "$tool" "$sheet" 900 4 "$dir"/*.png
  elif command -v montage >/dev/null 2>&1; then
    montage "$dir"/*.png -geometry x900+16+16 -tile 4x -background grey50 "$sheet"
  else
    echo "  no contact sheet: no swiftc or montage" >&2
    return 1
  fi
}

a wait-for-device
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard >/dev/null 2>&1
# The ls's own error is silenced on the device: exec-out carries it as output, and the folder is gone
# after any restore, so the next run would read "No such file" as a session.
[ -z "$(as_app sh -c "ls $data/no_backup/runner 2>/dev/null" | tr -d '\r')" ] ||
  { echo 'A session is running or waiting to be recovered: finish it first.' >&2; exit 1; }
started=1
as_app tar -cf - files/exercise-tracker > "$work/data.tar"
checksums > "$work/checksums"
[ -s "$work/data.tar" ] && [ -s "$work/checksums" ] || { echo "Couldn't back up .dev's data folder." >&2; exit 1; }
a push "$work/data.tar" /data/local/tmp/layout-shots.tar >/dev/null 2>&1 &&
  [ "$(a shell stat -c %s /data/local/tmp/layout-shots.tar | tr -d '\r')" = "$(wc -c < "$work/data.tar" | tr -d ' ')" ] ||
  { echo "Couldn't copy the backup to the device." >&2; exit 1; }
backed_up=1
if [ -n "$data_in" ]; then
  # Packed with its path, so it unpacks over the folder as the backup does.
  mkdir -p "$work/in/files/exercise-tracker"
  cp -R "$data_in"/. "$work/in/files/exercise-tracker/"
  # macOS's tar would otherwise pack its ._ metadata files beside each one.
  COPYFILE_DISABLE=1 tar -C "$work/in" -cf "$work/in.tar" files
  a push "$work/in.tar" /data/local/tmp/layout-shots-in.tar >/dev/null 2>&1 ||
    { echo "Couldn't copy $data_in to the device." >&2; exit 1; }
fi
# --data's folder, put in place of the app's with the app stopped. Again before each size, since the
# runner's shots log sessions, and a size's Progress would otherwise show the last size's.
load_data() {
  a shell am force-stop "$package"
  a shell "run-as $package sh -c 'rm -rf $data/no_backup/runner; cd $data && rm -rf files/exercise-tracker && tar -xf /data/local/tmp/layout-shots-in.tar && sync'" ||
    { echo "Couldn't load $data_in onto the device." >&2; return 1; }
  a shell am start -n "$package/com.casco.kettle.MainActivity" >/dev/null 2>&1
}
# The runner asks for it on its first start (Android 13 on), and the prompt would sit over the shots.
a shell pm grant "$package" android.permission.POST_NOTIFICATIONS 2>/dev/null
a shell am start -n "$package/com.casco.kettle.MainActivity" >/dev/null 2>&1

for size in "${sizes[@]}"; do
  set_window_size "$size" || exit 1
  [ -z "$data_in" ] || load_data || exit 1
  dir="$out/$size"
  mkdir -p "$dir"
  echo "$size, $(window_dp | tr ' ' 'x') dp"
  shots_in || { missed=1; echo "  stopped early: the shots in $dir are as far as it got" >&2; }
  if contact_sheet "$size"; then echo "  sheet: $out/$size.png"; fi
done
echo "Screenshots in $out"
exit "$missed"
