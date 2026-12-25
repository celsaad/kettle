# Sourced, not run: reading and tapping the screen, shared by route-check.sh and layout-shots.sh
# (#687). The caller defines `a`, its adb with the target already chosen, and sources window-sizes.sh
# first, for display_px.

# A uiautomator dump of the screen. One that fails (it gives up on a screen that isn't idle for a
# second) writes nothing, so without the rm the last call's file would be read as this one's, and
# pass on a text both screens share. A failed dump is taken again, up to three tries, since a tap
# would read it as its target missing; one that never succeeds prints nothing, which shows nothing.
screen() {
  local xml tries=0
  while [ "$tries" -lt 3 ]; do
    xml="$(a exec-out 'f=/sdcard/kettle-ui.xml; rm -f $f; uiautomator dump $f >/dev/null 2>&1; cat $f 2>/dev/null; true')"
    case "$xml" in *"<hierarchy"*) printf '%s\n' "$xml"; return ;; esac
    tries=$((tries + 1))
    sleep 0.5
  done
}

# XPath through xmllint rather than a regex over the dump, so entities and attribute order don't
# matter. No text the scripts look for holds a single quote, which is what would break the literal.
xpath() { xmllint --xpath "$1" - 2>/dev/null || true; }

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

# Taps the centre of the first element whose text, or description, is $1: an unselected tab shows no
# label, and its icon names it. One off screen, as Program detail's Start is below the fold in the
# short window, is scrolled to: up to three swipes up the middle of the screen, then six down, since a
# tab keeps its scroll and a header can be above the fold as an earlier step left it, as Today's gear
# was in the foldable window. Fails, saying nothing, when nothing reads $1 after them, or as adb fails.
tap() {
  local px w h centre x y from to swipes=0 deadline=$((SECONDS + 3))
  px="$(display_px)" || return 1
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
