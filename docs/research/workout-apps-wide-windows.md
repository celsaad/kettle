# How workout apps lay out an active session on a tablet or landscape window

> Research note for [#680](https://github.com/celsaad/kettle/issues/680), feeding
> [#661](https://github.com/celsaad/kettle/issues/661) (the runner in a wide or landscape window).
> Collected 2026-12-21 on a throwaway branch; never merged. Timer, meditation and focus apps are
> [#679](https://github.com/celsaad/kettle/issues/679)'s, not this note's.

## Method and how much to trust it

- **Tablet support** comes from Apple's own data, not from marketing copy: the iTunes lookup API's
  `features` field carries `iosUniversal` only when the app ships a native iPad binary
  (`https://itunes.apple.com/lookup?id=<id>`), and the App Store page lists an "iPad — Requires
  iPadOS …" line only then. An iPhone-only app still installs on an iPad, but runs in the iPhone
  compatibility window (the phone layout, letterboxed), so "no iPad binary" means that.
- **Layout** comes from the iPad screenshots each vendor uploaded to its own App Store listing
  (Apple's `ipadPro_2018` media set), viewed directly. These are marketing frames — some are
  composited, and Liftin' magnifies a row for effect — so they show what the vendor chose to
  present, not every state. Sizes below are measured off those screenshots and are approximate.
- **Android tablets and foldables** were harder: Google Play's web page doesn't expose per-device
  screenshot sets in a parseable way, so for the Android side this note leans on vendors' help
  pages where they exist, and says so where it doesn't.
- Anything resting on a third-party review, forum post by users, or press write-up is marked
  **(3rd party)**. "Not confirmed" means I looked and couldn't establish it from a primary source.

## Comparison

| App | Group | Tablet / landscape support | Active session in a wide window | Main number vs window | Controls | Set list / notes | Propped / TV / mirror mode | Source |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Strong | Logger | No iPad binary (iPhone + Watch only); runs letterboxed on iPad. Android tablet: not confirmed | Phone layout in the compatibility window | Phone-sized | Phone layout | Phone layout | None found. Live Activity for the rest timer (6.5.0); Apple Watch app | App Store listing (id464254577), iTunes lookup |
| Hevy | Logger | Native iPad app ("iPadOS 16.4 or later"); iPad screenshots are all portrait. Landscape: not confirmed | One column stretched edge to edge: the same exercise cards and set table as the phone, set rows spanning the full width | Small: set values are table text, ~1% of the window height | "Finish" top-right, "Add Set" under each table, rest timer in the card header — all as on the phone | Full set list and the exercise note stay inline | None found | App Store listing (id1458862350), iPad screenshots |
| JEFIT | Logger | No iPad binary (iPhone, Mac, Vision, Watch) | Phone layout in the compatibility window | Phone-sized | Phone layout | Phone layout | Watch mirrors the phone's workout (release notes) | App Store listing (id449810000) |
| Fitbod | Logger | No iPad binary; Fitbod's help centre FAQ reportedly says iPad isn't supported (page refused automated fetch, so seen only through search) | Phone layout in the compatibility window | Phone-sized | Phone layout | Phone layout | None found | App Store listing (id1041517543); help.fitbod.me FAQ (not fetched directly) |
| Boostcamp | Logger | Native iPad app; screenshots portrait | One column stretched full width: exercise cards with Previous / Target / Lbs / Reps columns spread across the width | Small: ~1% of window height | Timer and "Finish" top-right; Add Set / Swap under each card | Full list inline; a session-wide "Auto Progression" note at the top | None found | App Store listing (id1529354455), iPad screenshots |
| Liftin' | Logger | Native iPad and Mac apps; release 53.0 notes "Flexible layout: … try iPhone Mirroring and resize the window". iPad landscape: not confirmed | One column, with a sidebar toggle top-left (sidebar hidden in the in-session shot). Current set is the highlighted row with a plate diagram | Current set's "5 × 70 lbs" ~2% of window height (the larger callout in the screenshot is a marketing overlay) | Close, history, edit, more along the top | Warm-up and work sets listed in full | Apple Watch can mirror the running workout; Live Activity shows the current set and rest | App Store listing (id1445041669), iPad screenshots, description, release notes |
| Setgraph | Logger | Native iPad app; screenshots are real iPad Air 13" captures in portrait | Split view: exercise list sidebar (~⅓) beside the selected exercise's sets (~⅔); a "0:46 Next Set" rest countdown in a bottom bar | Set values ~2% of window height; rest timer in the bottom bar is small | Floating "+" bottom-centre of the detail pane; "New Session" bottom-right | Per-set notes inline ("Rear delts hurt so bad") | None found | App Store listing (id1209781676), iPad screenshots |
| Apple Fitness+ (Gym Strength) | Guided | Native iPad, Apple TV; listing's iPad screenshots are **landscape** | Two regions: trainer video full-bleed, with a dark card on the right ~40% holding progress, "2 of 3", exercise name, equipment, reps and weight pickers, and "Next: Recovery 1:00" | Small. The elapsed clock (~5% of window height) and reps/weight pills (~4%) are the biggest numbers; none fill the window | One pill bottom-centre: pause, clock, next-arrow. Heart rate/calories top-centre; rings, play, list top-right | Workout list behind a button, not on screen | Apple TV app; AirPlay "with real-time personal metrics from Apple Watch"; picture-in-picture; Apple Watch shows the same step | App Store listing (id1208224953) screenshot "Gym Strength"; support.apple.com guide "Customize your experience…" |
| Peloton | Guided | Native iPad (iPadOS 18) and Apple TV; Android tablet and Fire tablet per Peloton's blog | Video-led class. In landscape, target metrics sit on the left over the video; in portrait, below it **(3rd party, PeloBuddy, Oct 2023, phones)**. iPad in-class screenshot: none in the listing | Not confirmed | Not confirmed | n/a (instructor-led) | Apple TV app, AirPlay, Chromecast (listing); Fire TV app "without the need to cast" (Peloton blog, Aug 2026) | App Store listing (id792750948); onepeloton.com blog |
| Nike Training Club | Guided | No iPad binary (listing has no iPad line or iPad screenshots) | Phone layout in the compatibility window | Phone-sized | Phone layout | n/a | AirPlay and Chromecast, or HDMI; Class-Style and Whiteboard workouts only via Apple TV; "NTC TV: train hands-free" (US only) | nike.com help "How do I display my NTC workout on my TV?"; App Store listing (id301521403) |
| Keelo | Guided | Native iPad app; screenshots portrait | Phone-proportioned video **pillarboxed** inside the iPad screen (black bars either side); clock top-centre, rep count + exercise name + "Next:" bottom-centre over the video | Clock and rep count each ~5–6% of window height | "Cancel" under the clock; a next chevron at the right edge; "Enter Weight" button above the target weight | Only the current and next step | None found | App Store listing (id1004824537), iPad screenshots |
| Freeletics | Guided | Native iPad app, but **"the app does not support landscape mode on any device"** and it isn't planned (Freeletics forum reply, Sep 2024, by a poster who appears to be staff) | Portrait card: exercise video large, "8x Dumbbell Clean and Jerks" and "Next:" in the bottom-left, thin progress bar | Rep count ~3% of window height | Not visible in the screenshot | Only current and next | None found | App Store listing (id654810212), iPad screenshots; forum.freeletics.com thread 13720 |
| Samsung Health | Guided (foldables) | Samsung lists Samsung Health among the apps that switch to Flex Mode automatically (app on the top half, a control panel on the bottom half) | Not confirmed for a workout screen specifically | Not confirmed | Flex Mode puts system controls on the bottom half | Not confirmed | Samsung pitches Flex Mode for propping the phone to film your form (Z Flip3 page) | samsung.com UK Flex Mode guide; samsung.com MY Z Flip3 wellbeing page |
| Fitbit (Google) | Guided (foldables, tablets) | Tablet and foldable layout since ~v4.30: two-column stat cards instead of one stretched card **(3rd party, 9to5Google, Nov 2024)** | Not confirmed: the redesign covers Today/stat screens, not an exercise session | Not confirmed | Not confirmed | Not confirmed | Premium workout video on phone/tablet only, no casting **(3rd party, Fitbit community forum)** | 9to5google.com; community.fitbit.com |

Not covered: an iPad multitasking or Stage Manager window for any of these, which no listing shows;
the Android-tablet layout of Strong, Hevy, JEFIT and Fitbod, which I couldn't establish from a primary
source.

## Recurring patterns

1. **Many loggers don't ship a tablet layout at all.** Strong, JEFIT and Fitbod have no iPad binary,
   so on an iPad they are the iPhone app in a letterboxed window; Nike Training Club is the same among
   the guided apps. The question this note asks — how to use a wide window mid-set — has mostly not
   been answered by the loggers, by choice.
2. **Loggers that do support tablets stretch the list, not the number.** Hevy and Boostcamp keep one
   column of exercise cards and let the set table run the full width; Liftin' keeps one column with a
   collapsible sidebar; Setgraph is the only one that splits into a sidebar plus detail. In all four
   the active session is still the set list, and set values stay list-sized (about 1–2% of the window
   height). None has a "now" view with an enlarged current set.
3. **Guided apps make the video the hero and keep numbers as overlays.** Fitness+, Keelo, Freeletics
   and (by third-party account) Peloton overlay small figures on or beside a video. The largest number
   in any of their tablet screenshots is about 5–6% of the window height (Fitness+'s clock, Keelo's
   clock and rep count). They're readable at arm's length, not across a room.
4. **When they go wide, they split into a "watch" region and an "info and act" region.** Fitness+'s
   landscape Gym Strength puts the video on the left and a card on the right with the step name,
   reps and weight pickers, and what's next; Peloton (3rd party) puts target metrics on the left over
   the video in landscape and below it in portrait. That's two columns in landscape and stacked rows
   in portrait, from the same parts.
5. **One primary control, low and central.** Fitness+ uses a single bottom-centre pill (pause, clock,
   next); Setgraph a bottom-centre "+"; Keelo a next chevron at the edge with cancel under the clock.
   The loggers keep "Finish" top-right as on the phone.
6. **Distance is delegated to another screen.** The across-the-room case is served by a TV — Apple
   TV app or AirPlay (Fitness+, Peloton, NTC), Chromecast (Peloton, NTC), Fire TV (Peloton) — and the
   at-the-bar case by the wrist (Apple Watch in Fitness+, Strong, Liftin', JEFIT) or the Lock Screen
   (Live Activities in Strong and Liftin'). No app here offers a dedicated propped-up, read-from-afar
   mode on the tablet itself.
7. **Some opt out of landscape outright.** Freeletics doesn't rotate on any device and has said it
   won't; Keelo pillarboxes a phone-shaped video inside the iPad. Foldables get system-level help
   (Samsung's Flex Mode) rather than an app-specific workout layout, as far as primary sources show.

## What this suggests for Kettle's runner

Kettle's runner, read from a couple of metres away mid-set, is asking for something these apps
mostly don't attempt: the tablet itself as the at-distance display, with numbers rather than video
as the content. So there's no established size to copy. What does carry over:

- **No precedent for fixed scale factors.** Nobody scales the phone runner up. The apps that use the
  width re-partition it (Fitness+'s video + card, Setgraph's sidebar + detail) rather than enlarge
  it. That supports #661's two-column option for landscape over a scaled single column. It also
  suggests sizing the counter or clock to the region it sits in, clamped, rather than to the phone
  size times a factor (this is inference, not something a vendor states).
- **The Fitness+ split maps onto the runner's parts.** The "watch" region becomes the big counter or
  countdown; the right-hand card holds step name and note, load stepper, effort, and what's next;
  one control bar sits low and central (Log set / Pause / Done). In portrait the same parts stack.
- **The big number should beat 5% of the window height.** The guided apps stop there because their
  video carries the session from a distance. Kettle has no video, so the number has to do that job.
  #679's timer apps are the better reference for how big.
- **Keep the set list off the runner.** Loggers that show the whole list on a tablet are arm's-length
  tools; at a distance only the current step and "next" are read, which is what Keelo, Freeletics
  and Fitness+ show.
- **Don't assume landscape is mandatory.** Two guided apps decline it, and none of the loggers'
  listings show it. Supporting it well is a differentiator, not a table stake.

## Sources

Primary:

- App Store listings, read 2026-12-21, with their iPad screenshot sets and compatibility lines:
  [Strong](https://apps.apple.com/us/app/id464254577),
  [Hevy](https://apps.apple.com/us/app/id1458862350),
  [JEFIT](https://apps.apple.com/us/app/id449810000),
  [Fitbod](https://apps.apple.com/us/app/id1041517543),
  [Boostcamp](https://apps.apple.com/us/app/id1529354455),
  [Liftin'](https://apps.apple.com/us/app/id1445041669),
  [Setgraph](https://apps.apple.com/us/app/id1209781676),
  [Apple Fitness](https://apps.apple.com/us/app/id1208224953),
  [Peloton](https://apps.apple.com/us/app/id792750948),
  [Nike Training Club](https://apps.apple.com/us/app/id301521403),
  [Keelo](https://apps.apple.com/us/app/id1004824537),
  [Freeletics](https://apps.apple.com/us/app/id654810212).
- iTunes Search/Lookup API (`features: ["iosUniversal"]`), e.g.
  `https://itunes.apple.com/lookup?id=1458862350`.
- Apple: [Customize your experience during a workout or meditation in Apple Fitness+](https://support.apple.com/guide/fitness-plus/apd12f665e17);
  [Apple Fitness+ launch, Dec 2020](https://www.apple.com/newsroom/2020/12/apple-fitness-plus-the-future-of-fitness-launches-december-14/).
- Nike: [How do I display my NTC workout on my TV?](https://www.nike.com/help/a/ntc-display-workout-tv)
- Peloton: [Peloton App on Fire TV](https://www.onepeloton.com/blog/peloton-apple-watch-fire-tv) (updated 2026-08-30).
- Freeletics forum: [Screen tilt and iPad support](https://forum.freeletics.com/t/screen-tilt-and-ipad-support/13720) — the company's reply, though staff status isn't badged on the page.
- Samsung: [What is Flex Mode](https://www.samsung.com/uk/mobile-phone-buying-guide/samsung-flex-mode/);
  [Open up your wellbeing life with Galaxy Z Flip3](https://www.samsung.com/my/members/whats-new/open-up-your-wellbeing-life-with-galaxy-z-flip3/).
- Fitbod help centre [FAQ section](https://help.fitbod.me/hc/en-us/sections/1500002458001-Frequently-Asked-Questions) — returned 403 to a direct fetch; its "doesn't support iPad" statement was seen only in a search summary.

Third party:

- PeloBuddy, [Peloton app target metrics](https://www.pelobuddy.com/app-target-metrics/) (2023-10-27).
- 9to5Google, [Fitbit app gets foldable, tablet redesign](https://9to5google.com/2024/11/19/fitbit-foldable-tablet-redesign/) (2024-11-19).
- 9to5Mac, [Apple announces Fitness+ Gym Strength](https://9to5mac.com/2026/11/03/apple-announces-fitness-gym-strength-program-with-personalized-workout-plans/) (2026-11-03), for its iPadOS 27.3 requirement only.
