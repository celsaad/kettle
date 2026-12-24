#!/usr/bin/env bash
# Steers the running shell through every route by navigate message and checks what each step leaves
# on screen, back included (#152 in docs/native-migration-plan.md, M3).
#
# Each step sends a route to the shell, presses back or taps a button, then waits for an exact text
# to be on screen, read from a uiautomator dump. It stops at the first step that doesn't get there.
# The messages go through NavigateReceiver, which the debug and benchmark builds have, so this needs
# com.casco.kettle.dev from native-dev.sh, running and already past its splash, or with --package the
# release-built com.casco.kettle.bench2 (`gradlew :app:installBenchmark`).
#
# The expected texts are English UI strings plus names from the seed library, so the phone has to be
# in English and the install has to still hold the seed's exercises, workouts and program. The
# runner's steps finish real sessions, which join the .dev history (#306). It never touches
# com.casco.kettle.
#
# What the matrix pins: tabs in any order, every modal and back from it, a message sent from a modal
# (which must not stack a second copy of the tabs, since back would then walk through stale screens),
# and a message over a running session, which the runner drops without asking (#302).
#
# The matrix describes today's routes. Tab steps check which tab the shell's bar has selected, since
# a tab's label is on screen whichever tab is showing, so the text alone proves nothing; back between
# tabs is the shell's. When a route is added or changes how it presents, update the matrix in the same
# PR, rather than deleting a step that starts failing.
#
# A start opens the native runner, in every build since the flip release (#308), and is waited on
# past its count-in, by its Swap: End is in the header from the count-in on, and a back sent during
# the count-in leaves without asking, so waiting on End raced the count-in (#367). Swap shows on a
# running set that has something to swap to, which the seed's Foundations Push opens on: a seed edit
# that took that away would fail here as if navigation had. Every route is the same in debug and
# release, and routing is native's in both since #309.
#
# A tap the app swallowed is tapped once more (see the loop), and the run ends by counting the steps
# that needed it. ROUTE_CHECK_STRICT=1 fails the run on any, so a scrim that keeps eating taps can't
# hide behind the retry.
#
# --size runs the matrix in one of window-sizes.sh's window sizes, or `all` of them in turn, on the
# Resizable_API_37 emulator (#687), and leaves it a phone again. From 840dp wide the steps add Library's
# pane (#686): a row opens beside the list, another replaces it, and one back empties the pane. Every
# other step reads the same with a rail as with a bar, since a tab's selected node carries its label
# either way.
#
# Usage: [ROUTE_CHECK_STRICT=1] scripts/route-check.sh [--device <adb serial>]
#   [--package com.casco.kettle.bench2] [--size phone|short|foldable|tablet|tablet-portrait|all]
set -euo pipefail

package='com.casco.kettle.dev'
sizes=()

# Per call, not ANDROID_SERIAL, which would outlive the script in the caller's terminal.
target=()
while [ $# -gt 0 ]; do
  case "$1" in
    --device) target=(-s "$2"); shift ;;
    --package)
      case "$2" in
        com.casco.kettle.dev | com.casco.kettle.bench2) package="$2" ;;
        *) echo "--package is com.casco.kettle.dev or com.casco.kettle.bench2" >&2; exit 2 ;;
      esac
      shift
      ;;
    --size)
      if [ "$2" = all ]; then sizes=(all); else sizes=("$2"); fi
      shift
      ;;
    *) echo "unknown option: $1" >&2; exit 2 ;;
  esac
  shift
done
a() { adb ${target[@]+"${target[@]}"} "$@"; }
# shellcheck source=window-sizes.sh
. "$(dirname "$0")/window-sizes.sh"
if [ "${sizes[*]-}" = all ]; then sizes=("${window_sizes[@]}"); fi
receiver="$package/com.casco.kettle.shell.nav.NavigateReceiver"

# action|expect. A route: send it. 'back': press back. 'tap:X': tap the element whose text is X.
# 'front': bring the app to the front. Expect is an exact on-screen text, 'tab:X' for the shell's
# tab X being the selected one, or 'desc:X' for an element described as X, such as a button with no
# text of its own; empty means the app is not in front.
steps=(
  # Tabs, out of order and repeated, and the four-tab shell's paths, each landing on the tab and section
  # that now holds its screen (#411). A section is checked as a tab is: its segment is the selected node.
  '/progress|tab:Progress' '/library|tab:Library' '/|tab:Today' '/history|tab:Sessions'
  '/programs|tab:Programs' '/analytics|tab:Overview' '/library?section=exercises|tab:Exercises'
  '/progress|tab:Progress'
  # The shell's own bar and back stack: Today first, then out of the app. A tab keeps its section.
  'tap:Library|tab:Exercises' 'tap:Programs|tab:Programs' 'tap:Progress|tab:Progress'
  'tap:Library|tab:Programs' 'back|tab:Today' 'back|' 'front|tab:Today' 'tap:Progress|tab:Progress'
  # Every modal from a tab, back to that tab after each.
  '/settings|Settings' 'back|tab:Progress' '/support|Support Kettle' 'back|tab:Progress'
  '/import|Import library' 'back|tab:Progress' '/exercise-editor|New exercise' 'back|tab:Progress'
  '/exercise-editor?id=pushups|Edit exercise' 'back|tab:Progress' '/workout-editor|New workout'
  'back|tab:Progress' '/workout-editor?id=foundations-push|Edit workout' 'back|tab:Progress'
  '/workout-preview?workoutId=foundations-push|Next up' 'back|tab:Progress'
  '/workout-preview?programId=foundations&week=1&day=Day%201|Foundations · 4 Weeks · No Equipment · Week 1 · Day 1'
  'back|tab:Progress' '/program-detail?programId=foundations|Weeks' 'back|tab:Progress'
  '/program-editor|New program' 'back|tab:Progress' '/program-editor?id=foundations|Edit program'
  'back|tab:Progress' '/program-guide|Writing a program by hand' 'back|tab:Progress'
  '/session-editor|Edit session' 'back|tab:Progress'
  '/your-file|Have an assistant write your training' 'back|tab:Progress'
  '/library-yaml?id=pushups|As YAML' 'back|tab:Progress'
  '/exercise?id=pushups|YAML' 'back|tab:Progress'
  # A section's row opens its native sheet over the tab (#197, #233), and back returns to it.
  'tap:Library|tab:Programs' 'tap:Foundations · 4 Weeks · No Equipment|Weeks'
  # Over that native sheet, the native editor and the native runner each come back to it (#155, #233).
  # Back over a running session asks first, End early's sheet (#417), and completion's Done leaves (#297, #306).
  # Done is checked by the day's Start, as Weeks may be above the fold: the short window scrolled to Start.
  'tap:Edit program|Edit program' 'back|Weeks' 'tap:Start Week 1 · Day 1|Swap'
  'back|End the session early?' 'tap:Save and end|Edit log' 'tap:Done|desc:Start Week 1 · Day 1'
  'back|tab:Programs'
  # Library's Exercises: a row opens its detail, and Edit the form over that; the header's + opens the
  # form directly. Back returns through each (#234, #413).
  'tap:Exercises|tab:Exercises' 'tap:Push-ups|YAML' 'tap:Edit|Edit exercise' 'back|YAML'
  'back|tab:Exercises'
  'tap:New exercise|New exercise' 'back|tab:Exercises'
  # Import & export under Library's title opens the file sheet; Paste YAML opens its own sheet over it,
  # and back returns through it (#413).
  'tap:Import & export|Have an assistant write your training'
  'tap:Paste YAML|Import library'
  'back|Have an assistant write your training' 'back|tab:Exercises'
  # Today's gear pushes native Settings over it, and back returns (#235); a sheet over Settings closes
  # back onto it (#489), which is its Import & export row: Settings keeps its scroll, and in the short
  # window reaching that row scrolled its title away (#687). All workouts opens Library's Workouts
  # (#412), whose New workout opens the native editor over it (#238).
  'tap:Today|tab:Today' 'tap:Settings|Settings' 'tap:Import & export|Have an assistant write your training'
  'back|Import & export' 'back|tab:Today' 'tap:All workouts|tab:Workouts'
  'tap:New workout|New workout' 'back|tab:Workouts'
  # From a modal: to a tab, and to another modal. Either way back reaches Today and then leaves.
  '/library|tab:Library' '/settings|Settings' '/progress|tab:Progress' 'back|tab:Today'
  '/library|tab:Library' '/settings|Settings' '/support|Support Kettle' 'back|tab:Library'
  'back|tab:Today' 'back|'
  # Sent while in the background, it lands, and shows once the app is in front again.
  '/progress|' 'front|tab:Progress'
  # Over the runner, a message is dropped with no question asked, and Done pops its slot (#302, #309).
  '/session?workoutId=foundations-push|Swap' '/library|Swap' 'back|End the session early?'
  'tap:Keep going|End' 'back|End the session early?' 'tap:Save and end|Edit log'
  'tap:Done|tab:Progress' 'back|tab:Today' 'back|'
)

# From 840dp: Library's pane (#686). Each section opens on its empty pane; a row opens into it and
# another row takes its place, so the one back after them empties it rather than showing the first.
pane_steps=(
  'front|tab:Today' '/library?section=exercises|Choose an exercise to see it here.'
  'tap:Push-ups|YAML' 'tap:Plank|YAML' 'back|Choose an exercise to see it here.'
  'tap:Programs|Choose a program to see it here.' 'tap:Foundations · 4 Weeks · No Equipment|Weeks'
  'back|Choose a program to see it here.' 'back|tab:Today' 'back|'
)

# A dump that fails (it gives up on a screen that isn't idle for a second) writes nothing, so without
# the rm the last step's file would be read as this one's, and pass on a text both screens share.
# A failed dump is taken again, up to three tries, since a tap would read it as its target missing;
# one that never succeeds prints nothing, which shows nothing.
screen() {
  local xml tries=0
  while [ "$tries" -lt 3 ]; do
    xml="$(a exec-out 'f=/sdcard/route-check.xml; rm -f $f; uiautomator dump $f >/dev/null 2>&1; cat $f 2>/dev/null; true')"
    case "$xml" in *"<hierarchy"*) printf '%s\n' "$xml"; return ;; esac
    tries=$((tries + 1))
    sleep 0.5
  done
}

# XPath through xmllint rather than a regex over the dump, so entities and attribute order don't
# matter. No step's text holds a single quote, which is what would break the literal.
xpath() { xmllint --xpath "$1" - 2>/dev/null || true; }

# 'tab:X' is a selected node with the label X inside it: the dump lists Compose's nodes unmerged, so
# a tab's selected state is on the item and its label is a TextView under it. A section's segment
# (#411) is selectable without being a Tab, which Compose reports as checked rather than selected.
shows() {
  if [ "${1#desc:}" != "$1" ]; then
    [ "$(screen | xpath "boolean(//node[@content-desc='${1#desc:}'])")" = true ]
  elif [ "${1#tab:}" != "$1" ]; then
    [ "$(screen | xpath "boolean(//node[@selected='true' or @checked='true'][.//node[@text='${1#tab:}']])")" = true ]
  else
    [ "$(screen | xpath "boolean(//node[@text='$1'])")" = true ]
  fi
}

# The launcher activity, started as the launcher would. Not monkey, which the Resizable AVD fails
# (exit 251, "SYS_KEYS has no physical keys") after it has launched, and which -e then takes for a stop.
start_app() {
  local activity
  activity="$(a shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER "$package" | tr -d '\r' | tail -1)"
  a shell am start -n "$activity" -c android.intent.category.LAUNCHER -a android.intent.action.MAIN >/dev/null 2>&1
}

# Quoted for the device's shell, which would otherwise read the ? and & in a query string.
send_route() { a shell am broadcast -n "$receiver" --es url "'$1'" >/dev/null; }

# topResumedActivity from Android 10; below it, only mResumedActivity names the top (#364). From 10 on
# mResumedActivity is per task, so it's read only when there's no topResumedActivity.
in_front() {
  local dump top
  dump="$(a shell dumpsys activity activities)"
  top="$(grep -m1 topResumedActivity <<<"$dump" || grep -m1 mResumedActivity <<<"$dump" || true)"
  grep -qF "$package" <<<"$top"
}

# Whether a step's expect holds now: its text, or with none, the app out of front.
landed() {
  if [ -z "$1" ]; then ! in_front; else shows "$1"; fi
}

# Polls rather than sleeping a fixed time. A dump takes about a second on the S25+, which sets the
# pace, and 8 s covers a modal's animation plus the runner's first render with room to spare.
wait_for() {
  local deadline=$((SECONDS + 8))
  while [ "$SECONDS" -lt "$deadline" ]; do
    sleep 0.5
    landed "$1" && return 0
  done
  return 1
}

# Taps the centre of the first element whose text, or description, is $1: an unselected tab shows no
# label, and its icon names it. One off screen, as Program detail's Start is below the fold in the
# short window (#687), is scrolled to: up to three swipes up the middle of the screen, then six down,
# since a tab keeps its scroll and a header can be above the fold as an earlier step left it, as
# Today's gear was in the foldable window. Fails when nothing reads $1 after them, or as adb fails.
tap() {
  local px w h centre x y from to swipes=0 deadline=$((SECONDS + 3))
  px="$(a shell dumpsys window displays | grep -o 'cur=[0-9]*x[0-9]*' | head -1 | tr -d 'cur=')"
  w="${px%x*}" h="${px#*x}"
  # Waited for before any swipe, since a tab is selected before its screen is drawn.
  while :; do
    centre="$(on_display "$1" "$w" "$h")"
    [ -z "$centre" ] && [ "$SECONDS" -lt "$deadline" ] || break
    sleep 0.5
  done
  while [ -z "$centre" ] && [ "$swipes" -lt 9 ]; do
    if [ "$swipes" -lt 3 ]; then from=7 to=3; else from=3 to=7; fi
    a shell input swipe $((w / 2)) $((h * from / 10)) $((w / 2)) $((h * to / 10)) 300
    swipes=$((swipes + 1))
    sleep 0.5
    centre="$(on_display "$1" "$w" "$h")"
  done
  [ -n "$centre" ] || return 1
  read -r x y <<<"$centre"
  a shell input tap "$x" "$y"
}

# The centre, "x y", of the first element whose text or description is $1 and whose centre is on the
# [width] x [height] display; nothing if there's none. A list composes rows just past its edge, and the
# dump lists them, so being in the dump isn't being on screen.
on_display() {
  local bounds x1 y1 x2 y2
  while read -r bounds; do
    [ -n "$bounds" ] || continue
    # [x1,y1][x2,y2] -> the centre.
    read -r x1 y1 x2 y2 <<<"$(echo "$bounds" | tr '[],' '   ')"
    if [ $(((y1 + y2) / 2)) -lt "$3" ] && [ $(((x1 + x2) / 2)) -lt "$2" ]; then
      echo "$(((x1 + x2) / 2)) $(((y1 + y2) / 2))"
      return
    fi
  done <<<"$(screen | xpath "//node[@text='$1' or @content-desc='$1']/@bounds" | grep -o '\[[0-9,]*\]\[[0-9,]*\]')"
}

# The runner asks for it on its first start, and the prompt would sit over every later step. Only from
# Android 13, which added it: below that the grant fails, and minSdk is 26 (#364).
if [ "$(a shell getprop ro.build.version.sdk | tr -d '\r')" -ge 33 ] 2>/dev/null; then
  a shell pm grant "$package" android.permission.POST_NOTIFICATIONS
fi
# One run of the matrix in the window as it is, with the pane's steps where the window is wide.
run_matrix() {
  start_app
  # From wherever the last run or the user left it.
  send_route '/'
  wait_for 'tab:Today' || { echo "$package isn't showing Home. Start it first." >&2; exit 1; }

  local run=("${steps[@]}") width i
  width="$(window_dp | cut -d' ' -f1)"
  # From 600dp, Progress shows Overview and Sessions side by side (#685), each under its heading, so a
  # section is its heading on screen rather than a selected segment. That holds at the default text
  # size the matrix assumes; large text keeps the segments.
  if [ "${width:-0}" -ge 600 ]; then
    for i in "${!run[@]}"; do
      case "${run[$i]}" in *'|tab:Sessions' | *'|tab:Overview') run[$i]="${run[$i]/|tab:/|}" ;; esac
    done
  fi
  if [ "${width:-0}" -ge 840 ]; then run+=("${pane_steps[@]}"); fi
  for step in "${run[@]}"; do
    n=$((n + 1))
    action="${step%%|*}"
    expect="${step#*|}"
    case "$action" in
      back) a shell input keyevent KEYCODE_BACK ;;
      front) start_app ;;
      tap:*) tap "${action#tap:}" || { echo "Step $n: nothing on screen reads '${action#tap:}'" >&2; exit 1; } ;;
      *) send_route "$action" ;;
    esac
    shown="${expect:-(left the app)}"
    retried=''
    if ! wait_for "$expect"; then
      # A tap that lands while a sheet is still leaving goes to its scrim, which takes touches until the
      # close ends, so under host load it can be swallowed (#569's step 55, Start under the program
      # editor's Close). The control doesn't move, so its bounds can't say when the close is over; one
      # more tap, only if it's still there, is cheaper than a settle check before every tap. The screen
      # can also land just past the deadline, so it's looked at once more before a second tap, and again
      # before failing: a late screen isn't a retry, and the second tap would act on it.
      if landed "$expect"; then
        :
      elif [ "${action#tap:}" != "$action" ] && tap "${action#tap:}"; then
        retries=$((retries + 1))
        retried='  (tapped twice)'
        wait_for "$expect" || landed "$expect" ||
          { echo "Step $n: '$action' should show '$shown', and didn't" >&2; exit 1; }
      else
        echo "Step $n: '$action' should show '$shown', and didn't" >&2
        exit 1
      fi
    fi
    printf '%3d  %-42s %s%s\n' "$n" "$action" "$shown" "$retried"
  done
}

n=0
retries=0
if [ ${#sizes[@]} -eq 0 ]; then
  run_matrix
else
  trap reset_window_size EXIT
  for size in "${sizes[@]}"; do
    set_window_size "$size" || exit 1
    printf '\n\033[1m%s, %s dp\033[0m\n' "$size" "$(window_dp | tr ' ' 'x')"
    run_matrix
  done
fi
if [ "$retries" -eq 1 ]; then noun='step'; else noun='steps'; fi
if [ "$retries" -gt 0 ] && [ "${ROUTE_CHECK_STRICT:-}" = 1 ]; then
  printf '\n\033[31m%d %s needed a second tap, which ROUTE_CHECK_STRICT fails.\033[0m\n' "$retries" "$noun" >&2
  exit 1
fi
printf '\n\033[32mAll %d steps landed where they should. %d %s needed a second tap.\033[0m\n' \
  "$n" "$retries" "$noun"
