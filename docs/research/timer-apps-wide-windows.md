# Research: how clock-first apps use a tablet or landscape window

> **Throwaway research note** for #679 (map #656, adaptive layouts for every window size), feeding
> #661 (the runner in a wide or landscape window). It lives only on the
> `research/timer-apps-wide-windows` branch and is never merged. It records facts, each with its
> source, and what they suggest; #661's prototype makes the decision. Gathered 2026-12-21 against
> `master` at `1c1489b4`. No app was installed or run on a device.

**How facts were read.** Platform guidance comes from Apple's Human Interface Guidelines (read
through developer.apple.com's JSON data endpoints, since the pages render in JavaScript), Apple
Support, WWDC session pages, and developer.android.com. App behaviour comes from each vendor's own
words: its App Store listing description and release notes, its help centre, or its site. **Store
screenshots were not inspected**: the fetch tooling returns text, not images. So a listing that says
nothing about landscape is recorded as "not confirmed", never as "doesn't support it". Where the
only source is a third-party review, the row says so.

---

## 1. The answer in brief

- **Apps built to be read from across a room scale the number to the window; they don't keep phone
  type and add margins.** Every workout timer that describes its display at all says the same thing:
  full-screen, "read from across the room", landscape for "even bigger" / "large, clear numbers"
  (Seconds, SmartWOD, Intervals by RGB). Apple's own guidance for StandBy, the one first-party
  "propped up at a distance" mode, is to scale up: Live Activities are shown "scaled up by 2x to
  fill the screen", widgets are "scaled up so they fill the Lock Screen", and developers are told to
  "make use of the additional space by scaling up and rearranging text so people can glance at the
  widget content from a greater distance".
- **None of the confirmed products splits a running clock into columns of peers.** Where a large
  layout is two columns, the second column is *supporting* material for the clock, not a rival to
  it: Google Clock's tablet stopwatch puts lap splits on the left and the counter on the right, and
  its tablet timer keeps the countdown centred with the controls pushed toward the right (2022
  third-party write-up; no first-party description found).
- **The distance view sheds detail.** Apple's visionOS widget guidance is the most explicit
  statement anywhere: at a distance, "display a simplified version… fewer details… a larger type
  size, and remove interactive elements"; up close, more detail and smaller type, keeping the
  shared elements across both. StandBy says the same in its own words ("Limit usage of rich images
  or color", larger text), and Always On says to dim secondary content.
- **Colour, not text, carries state at a distance.** Seconds ("color-coded display"), Intervals by
  RGB ("The entire screen shifts — green for work, red for rest") and StandBy's Night Mode red tint
  all lean on whole-field colour, which is legible long before a step name is.
- **Propped-up modes are a platform feature, triggered by posture and charging, not a setting
  inside the app.** StandBy (iPhone on its side, charging, still), Pixel Tablet's docked screen
  saver with a full-screen clock (only while charging), and Android's tabletop posture
  (content above the fold, controls below) are all entered by how the device sits.
- **Meditation and focus apps mostly don't have a wide-window design worth copying.** Calm turns
  landscape into a chrome-free "Zen Mode" (help-centre text seen only through a search index);
  Forest, Headspace, Insight Timer, Session, Be Focused and Tide state nothing about landscape on
  their own pages, and one Forest App Store review complains it has no iPad landscape at all.

---

## 2. Platform guidance

### Apple

| Source | What it says |
|---|---|
| HIG, Live Activities, "StandBy" | "When someone taps it, it transitions to the Lock Screen presentation, scaled up by 2x to fill the screen." "Update your layout for StandBy. Make sure assets look great at the larger scale, and consider creating a custom layout that makes use of the extra space." "Verify your design in Night Mode… the system applies a red tint." |
| HIG, Live Activities, general | "Use large, heavier-weight text — a medium weight or higher. Use small text sparingly and make sure key information is legible at a glance." "Focus on important information that people need to see at a glance… When a person wants to learn more, they can tap." Lists "stopwatch or timer controls" as interactive elements. Animate layout changes such as expanding to StandBy by moving existing elements "rather than removing and animating them back in". |
| HIG, Widgets, "StandBy and CarPlay" | "On iPhone in StandBy, the system displays two small system family widgets side-by-side, scaled up so they fill the Lock Screen." "Limit usage of rich images or color to convey meaning in StandBy. Instead, make use of the additional space by scaling up and rearranging text so people can glance at the widget content from a greater distance." |
| HIG, Widgets, visionOS thresholds | "When a person views the widget at a distance, display a simplified version of your widget that shows fewer details and has a larger type size, and remove interactive elements like buttons or toggles. When a person views the widget from nearby, show more details and use a smaller type size… maintain shared elements across both distance thresholds." Also: "Avoid expanding a smaller widget's content to simply fill a larger area." |
| HIG, Always On | "Keep important content legible and dim nonessential content. You can increase dimming on secondary text, images, and color fills to give more prominence to the information that's important." |
| HIG, Designing for iPadOS | People "might also set it on a surface or place it on a stand… people are typically within about 3 feet of the device." "Use viewing distance and input mode to help you determine the size and density of the onscreen content you display." |
| HIG, Layout | "Determine layout based on size classes, not device type or orientation." "Keep functionality the same as size classes change… you can change the amount of functionality that's visible onscreen." For visionOS windows: "prefer to keep content horizontally centered at very large sizes." |
| WWDC23 "Bring widgets to new places" (10027) | StandBy enlarges a widget's important elements so it reads from further away; the example enlarges the hero name and switches layout automatically. |
| Apple Support, "Use StandBy" | Entered by charging iPhone and setting it "on its side, keeping it stationary"; "a display for viewing widgets or Live Activities in full screen"; "In low light, the screen dims and shows items with a red tint." |

### Android and Material 3

| Source | What it says |
|---|---|
| Window size classes | Compact < 600dp, medium 600–840, expanded 840–1200, large 1200–1600, extra-large ≥ 1600dp; compact height < 480dp is "99.78% of phones in landscape". "Consider the height window size class for… phones or open flippables in landscape… in which case two pane layouts are not practical." Size classes "are not intended for isTablet-type logic." |
| Canonical layouts | Three: list-detail, feed, supporting pane. Supporting pane: the primary area takes "typically about two thirds"; secondary content is "meaningful only in relation to the primary content"; at expanded width "give 70% of the space to the main content, 30% to the supporting content", at medium "split… equally". None is aimed at a single focal readout. |
| Adaptive app quality, Tier 2 | "Buttons are not full width on large screens"; bottom sheets get "a maximum width to avoid stretching"; touch targets at least 48dp. Spacebar plays and pauses media; Esc exits full-screen modes. |
| Make your app fold aware, tabletop posture | "Tabletop posture offers users the convenience of operating their phones without holding the phone in their hands." For media: "placing the playback above the fold and positioning controls and supplementary content just following for a hands-free viewing or listening experience"; the camera codelab puts "the viewfinder on the top half… and the controls on the bottom half." |
| Pixel Tablet help, screen saver | A "Full-screen clock" screen saver with "dynamic clock faces"; "Your screen saver will only start when your tablet is charging", optionally only when docked. |

Material 3's own m3.material.io pages render in JavaScript and weren't readable; the Android
pages above cite them and were used instead. **Not found in either guideline set:** any guidance
specific to a running timer or countdown in a large window, or a recommended type size for reading
at a stated distance.

---

## 3. The apps

"Clock scales?" means whether the running number grows with the window, as the vendor states it.
Seconds' row, for example, rests on "On iPad it uses the whole screen" plus "read from across the
room", not on a measured size.

| App | Category | Clock scales with window? | Split or centred? | Controls placement | Secondary info | Distance / propped mode | Source |
|---|---|---|---|---|---|---|---|
| Seconds / Seconds Pro (Runloop) | Interval timer | Yes, as stated: "A full-screen, color-coded display… in portrait or landscape"; "On iPad it uses the whole screen." | Not confirmed | Not confirmed | Not confirmed; each interval is colour-coded "so you know what is coming before the beep" | Distance is the stated design goal ("read from across the room"); no separate mode | [App Store](https://apps.apple.com/app/seconds-interval-timer/id475816966) |
| SmartWOD Timer | WOD / interval timer | Yes in landscape: "landscape mode with large, clear numbers" | Not confirmed | Not confirmed; a user review mentions double-tapping to count rounds | Round counter | "read the clock from across the box"; casts to a TV over Chromecast, where long workouts "turn page by page instead of crawling" | [App Store](https://apps.apple.com/us/app/smartwod-timer-wod-clock/id1248966041) |
| Intervals (RGB Consulting) | Interval timer | Not stated; "A large countdown ring fills as each phase progresses" | Not confirmed | Not confirmed | Phase shown by colour: "The entire screen shifts — green for work, red for rest" | "at a glance from across the room"; keeps the screen awake | [App Store](https://apps.apple.com/lb/app/intervals/id521504000) |
| Intervals Pro | Interval timer | Not confirmed (listing says only "an updated experience on the iPad and Mac") | Not confirmed | Not confirmed | Not confirmed | Not confirmed | [App Store](https://apps.apple.com/us/app/interval-timer-intervals-pro/id957586938) |
| Tabata-style timers (Squall, IntervalTimer, TimerFlex, Coach Clock, Gymboss) | Interval timers | Stated by each: "big landscape gym clock", "readable from 10+ feet", "landscape mode with huge numbers", an iPad "stage mode" | Not confirmed | Not confirmed | Not confirmed | Each describes across-the-room reading; Squall mentions a stand or tripod | Store listings, read only through search-result summaries, not opened |
| Google Clock (tablet) | System clock | Not confirmed | Tablet portrait: stopwatch **split**, laps left and counter right; timer **centred** with controls toward the right | Timer controls toward the right; navigation rail on the left | Laps in their own column | Pixel Tablet docked screen saver is a full-screen clock (a separate system feature) | [9to5Google, 2022](https://9to5google.com/2022/06/02/google-clock-tablet/) (**third-party only**); [Pixel Tablet help](https://support.google.com/googlepixeltablet/answer/13555748?hl=en) |
| Apple Clock (iPad) | System clock | Not confirmed | Not confirmed for landscape; the stopwatch shows elapsed time with laps listed below | Start, Lap, Stop, Reset (positions not described) | Laps below the counter | Not confirmed in-app; StandBy covers the iPhone (next row) | [iPad User Guide](https://support.apple.com/guide/ipad/use-the-timer-or-stopwatch-ipad2f9067d6/ipados) |
| iPhone StandBy (with Clock's timer Live Activity) | System distance mode | Yes: the Live Activity is shown "scaled up by 2x to fill the screen" | Centred, full screen; two widgets side by side in the widget view | Live Activities can carry "stopwatch or timer controls" | Reduced; Night Mode tints everything red | It *is* the propped mode: charging, on its side, still | [HIG Live Activities](https://developer.apple.com/design/human-interface-guidelines/live-activities), [Apple Support](https://support.apple.com/guide/iphone/use-standby-iph878d77632/ios) |
| Headspace | Meditation | Not confirmed | Not confirmed | Not confirmed | Not confirmed | Not confirmed | [App Store](https://apps.apple.com/app/id493145008); nothing found in its help centre |
| Calm | Meditation | Not confirmed | Landscape becomes "Zen Mode", which hides the app's menus and shows the scene alone | Hidden in Zen Mode | Hidden | Landscape itself is the trigger: "rotating your phone horizontally into landscape mode" | Calm help centre ("How to use Zen Mode"), **seen only through a search-index snippet**; the page itself is behind a bot challenge |
| Insight Timer | Meditation | Not confirmed | Not confirmed | Not confirmed | Not confirmed | Help centre has a landscape article, but for live events, not the timer | [Help centre](https://insight-timer.freshdesk.com/support/solutions/articles/67000691279-how-can-i-find-the-timer-) |
| Forest | Focus | Not confirmed | Not confirmed; one App Store review (seen through a search summary) says iPad has no landscape | Not confirmed | Not confirmed | Not confirmed | [App Store](https://apps.apple.com/us/app/id866450515) |
| Session | Focus | Not confirmed | Not confirmed | Not confirmed | Not confirmed | Not confirmed | [stayinsession.com](https://www.stayinsession.com/) |
| Be Focused | Focus | Not confirmed | Not confirmed | Not confirmed | Not confirmed | Live Activities for the Lock Screen and Dynamic Island | [App Store](https://apps.apple.com/gb/app/be-focused-pomodoro-timer/id973130201) |
| Tide / Tide Lite (Moreless) | Focus | Not confirmed | Not confirmed; Tide Lite "Adapts Split View and Split Over of iPad" | Not confirmed | Not confirmed | Not confirmed | [App Store, Tide Lite](https://apps.apple.com/app/id1342124199) |

---

## 4. Patterns that recur

1. **The number grows to the window.** A clock meant to be read at a distance is sized from the
   space it has, not from phone type with margins around it. *Seconds, SmartWOD, the Tabata-style
   timers; StandBy (2x, "fill the screen"); HIG Widgets ("scaling up… from a greater distance").*
2. **One focal readout, centred; a second column only for material that belongs to it.** The clock
   is never one of two equal panes. A split appears when there's a list that hangs off the clock
   (laps), and it maps onto Android's supporting-pane shape (primary about two-thirds or 70%),
   not list-detail. *Google Clock tablet (timer centred, stopwatch with laps beside it); Android
   canonical layouts; HIG visionOS "keep content horizontally centered at very large sizes".*
3. **Less on screen at a distance, more up close, with the shared elements kept.** Secondary text is
   dimmed, shortened or dropped as the view gets further away. *HIG visionOS distance thresholds,
   StandBy ("Limit usage of rich images"), Always On ("dim nonessential content"), Live Activities
   ("Focus on important information… they can tap" for more); Calm's Zen Mode at the extreme.*
4. **State is carried by colour over the whole field.** Work versus rest is told by the screen's
   colour, read before any word is. *Seconds, Intervals by RGB, Gymboss (moving background colours);
   StandBy Night Mode's red tint is the inverse case, colour removed for the dark.*
5. **Controls go to an edge or the lower half, sized for a hand, not scaled with the number.**
   Buttons don't stretch full width; in a propped posture they sit on the surface half, under the
   content. *Google Clock tablet timer (controls toward the right); Android tabletop posture (content
   above the fold, controls below); Tier 2 "Buttons are not full width"; Apple's visionOS widget
   drops controls entirely at a distance.*
6. **"Propped up" is detected, not chosen.** The distance mode starts from posture and power:
   charging and on its side, docked and charging, half-folded. *StandBy, Pixel Tablet screen saver,
   Android tabletop posture.*
7. **Bold weight, big numerals, and one change at a time.** *HIG Live Activities ("large,
   heavier-weight text"), StandBy enlarging the hero element (WWDC23), SmartWOD on a TV turning
   "page by page instead of crawling".*

### What this suggests for a workout runner read from a couple of metres away

- Scale the counter or clock from the window, not from a fixed sp: let it take most of the shorter
  dimension in landscape (StandBy's 2x is the order of magnitude, and Seconds' "whole screen" the
  stated intent). The first prototype's phone-sized type with margins is the layout no
  distance-first product ships.
- Keep one column with the clock as the focal point. A second column is justified only for
  something that belongs to the clock (the analogue of laps: the set list or what's next), and then
  in a supporting-pane ratio, not 50/50. Effort and Log set are controls, which pattern 5 places
  along an edge rather than in a peer column.
- Shed secondary text as the clock grows: the step name stays, short and large; notes shrink,
  collapse or go behind a tap. Keep the same elements at every size so the layout reads as the
  same screen (Apple's "maintain shared elements").
- Let the step's colour carry state across the whole field. The runner's field already follows the
  step's clock (`RunnerColors`), which is what the distance-first timers do.
- Keep buttons at hand size (48dp or larger, as now) along the bottom or the trailing edge, and
  don't scale them with the numerals. In tabletop posture, put the clock above the fold and the
  controls below.
- Height matters as much as width: in compact height (< 480dp, a phone in landscape) two panes are
  "not practical" per Android's own guidance, so a split, if there is one, belongs only to expanded
  width.

---

## 5. What could not be confirmed from a primary source

- **Every app's landscape layout geometry** (split or centred, where the controls sit) except where
  stated above. No store screenshots were inspected, and no listing describes button positions.
- **Google Clock's tablet layout** rests only on 9to5Google's 2022 write-up, which describes tablet
  *portrait*; its landscape layout, and whether the 2025 Material 3 Expressive redesign changed it,
  were not found anywhere.
- **Apple Clock on iPad in landscape**: Apple's guide covers only portrait (the digital/analogue
  stopwatch swipe).
- **Calm's Zen Mode** text was read through a search-index snippet of Calm's own help article; the
  page is behind a bot challenge.
- **Forest's missing iPad landscape** comes from a user review, seen through a search summary.
- **Squall, IntervalTimer, TimerFlex, Coach Clock and Gymboss** claims come from search-result
  summaries of their listings; those listings weren't opened.
- **Headspace, Insight Timer, Session, Be Focused, Tide, Intervals Pro**: nothing on their own pages
  describes a landscape or large-window timer layout.
