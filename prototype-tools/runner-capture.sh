#!/usr/bin/env bash
# runner-capture.sh <label> : each runner variant's steps into $OUT/shots-661/<label>/
set -u
OUT=${OUT:?set OUT to a scratch directory}
A=~/Library/Android/sdk/platform-tools/adb; P=com.casco.kettle.dev
R="$P/com.casco.kettle.shell.nav.NavigateReceiver"; D=4619827259835644672
out="$OUT/shots-661/$1"; mkdir -p "$out"
go() { $A shell am broadcast -n "$R" --es url "'$1'" >/dev/null; sleep 3; }
shot() { $A exec-out screencap -p -d $D > "$out/$1.png"; }
dump() { $A exec-out 'f=/sdcard/p.xml; rm -f $f; uiautomator dump $f >/dev/null 2>&1; cat $f 2>/dev/null; true'; }
tap() { local b; b="$(dump | xmllint --xpath "string((//node[@text='$1' or @content-desc='$1'])[1]/@bounds)" - 2>/dev/null)"; [ -n "$b" ] || { echo "no $1 ($out)" >&2; return 1; }; read -r x1 y1 x2 y2 <<<"$(echo "$b" | tr '[],' '   ')"; $A shell input tap $(((x1+x2)/2)) $(((y1+y2)/2)); sleep 2; }
finish() { $A shell input keyevent KEYCODE_BACK; sleep 2; tap 'Save and end'; sleep 2; tap 'Done'; sleep 2; }
$A shell am start -W -n $P/com.casco.kettle.MainActivity >/dev/null; sleep 3
for v in ${VARIANTS:-A B C}; do
  go '/session?workoutId=foundations-push'; sleep 2
  for i in 1 2 3 4 5; do dump | grep -q "text=\"$v · " && break; tap 'Next variant'; done
  sleep 1; shot "$v-1-reps"
  tap 'Log set'; sleep 1; shot "$v-2-rest"
  tap 'Skip rest'; tap 'Log set'; tap 'Skip rest'; tap 'Log set'; tap 'Skip rest'; sleep 4; shot "$v-3-hold"
  $A shell input keyevent KEYCODE_BACK; sleep 2; shot "$v-4-end-sheet"
  tap 'Save and end'; sleep 3; shot "$v-5-complete"; tap 'Done'; sleep 2
  go '/session?workoutId=emom-10'; sleep 6; shot "$v-6-interval"
  finish
done
