# Sourced, not run: the window sizes the device scripts drive the Resizable_API_37 AVD through (#687),
# covering every size group in docs/adaptive-layout-plan.md. The caller defines `a`, its adb with the
# target already chosen.
#
# The Resizable AVD changes its display in place (`adb emu resize-display`): 0 is a phone, 1 an unfolded
# foldable, 2 a tablet. Its foldable unfolds to 841dp wide, so it is a second wide window beside the
# tablet rather than the plan's medium one; medium is the tablet upright, with its rotation locked,
# which Android 16 lets past the app's portrait lock on a large screen. A phone keeps that lock, so a
# phone on its side never happens: the short group is the phone's display cut to a split screen's
# height (`wm size`), under 480dp tall. Nothing else resizes like this, so these need that emulator.

window_sizes=(phone short foldable tablet tablet-portrait)

# Play's tablet slots (#688), which `all` leaves out: the tablet at exactly 16:9 on its side and 9:16
# upright, since Play wants one of those ratios and a 16:10 capture padded out to it showed the pad.
# Still a wide and a medium window, 1429x804 and 804x1429dp.
store_sizes=(store-10 store-7)

# The display mode and the rotation (0 natural, 1 a quarter turn) that make each size.
size_mode() {
  case "$1" in
    phone | short) echo 0 ;;
    foldable) echo 1 ;;
    tablet | tablet-portrait | store-10 | store-7) echo 2 ;;
    *) return 1 ;;
  esac
}
size_rotation() {
  case "$1" in tablet-portrait | store-7) echo 1 ;; *) echo 0 ;; esac
}

# The short group's display: the phone's 1080px width, 1150px tall, about 411x438dp at its density.
short_pixels=1080x1150
# The store sizes' display, in the tablet's natural landscape, at its 240dpi: 1429x804dp.
store_pixels=2144x1206

# The display's size in pixels, "WxH", in its current rotation.
display_px() {
  local px
  px="$(a shell dumpsys window displays | grep -o 'cur=[0-9]*x[0-9]*' | head -1 | tr -d 'cur=')"
  [ -n "$px" ] && echo "$px"
}

# The window's size in dp, "width height", as the app sees it: the current rotation's pixels over the
# density in force, the AVD's own override included.
window_dp() {
  local px density
  px="$(display_px)"
  density="$(a shell wm density | tr -d '\r' | awk '/Override/ { o = $NF } /Physical/ { p = $NF } END { print (o ? o : p) }')"
  [ -n "$px" ] && [ -n "$density" ] || return 1
  echo "$(( ${px%x*} * 160 / density )) $(( ${px#*x} * 160 / density ))"
}

# Whether a window of [width] x [height] dp is [size]'s: its group's bounds, which is all a step
# relies on.
size_fits() {
  local w="$2" h="$3"
  case "$1" in
    phone) [ "$w" -lt 600 ] && [ "$h" -ge 480 ] ;;
    short) [ "$w" -lt 600 ] && [ "$h" -lt 480 ] ;;
    foldable | tablet) [ "$w" -ge 840 ] ;;
    tablet-portrait) [ "$w" -ge 600 ] && [ "$w" -lt 840 ] && [ "$h" -gt "$w" ] ;;
    store-10) [ "$w" = 1429 ] && [ "$h" = 804 ] ;;
    store-7) [ "$w" = 804 ] && [ "$h" = 1429 ] ;;
  esac
}

# Puts the emulator in [size] and waits for the window to fit it. The display can take many seconds
# to follow the console, more so straight after another resize, so it's waited on until it fits rather
# than until it changes, which a run started just after a reset read as the old size. Fails, saying
# why, on a target that can't resize or a window that never fits.
set_window_size() {
  local mode rotation deadline resend w h
  mode="$(size_mode "$1")" || { echo "No window size '$1': one of ${window_sizes[*]} ${store_sizes[*]}." >&2; return 1; }
  rotation="$(size_rotation "$1")"
  deadline=$((SECONDS + 60))
  resend=0
  while :; do
    # Sent again until it takes: one sent while the last resize is still settling can be dropped.
    if [ "$SECONDS" -ge "$resend" ]; then
      a emu resize-display "$mode" 2>&1 | grep -q '^OK' ||
        { echo "The target can't resize: --size needs the Resizable_API_37 emulator." >&2; return 1; }
      a shell cmd window user-rotation lock "$rotation" >/dev/null
      case "$1" in
        short) a shell wm size "$short_pixels" ;;
        store-*) a shell wm size "$store_pixels" ;;
        *) a shell wm size reset ;;
      esac
      resend=$((SECONDS + 15))
    fi
    read -r w h <<<"$(window_dp)"
    size_fits "$1" "$w" "$h" && break
    [ "$SECONDS" -lt "$deadline" ] || { echo "The window never became $1: it's ${w}x$h dp." >&2; return 1; }
    sleep 1
  done
  # A moment more for the app to lay itself out at the new size.
  sleep 3
}

# The emulator as it boots: a phone at its own size, its rotation free again.
reset_window_size() {
  a emu resize-display 0 >/dev/null 2>&1
  a shell wm size reset >/dev/null 2>&1
  a shell cmd window user-rotation free >/dev/null 2>&1
}
