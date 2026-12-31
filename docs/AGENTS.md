# Plan files

> **The index of the plan files in `docs/`.** Split out of the root [`AGENTS.md`](../AGENTS.md) so
> Claude loads it only when a session works under `docs/`. Every plan opens with a banner saying
> what it is and whether it's live; the one-liners here are the index, the banner is the contract.
> The root file's rules about keeping the plan files honest apply here too.

- `docs/testing-a11y-i18n-plan.md` — executed; kept for its rationale, not as a backlog.
- `docs/watch-remote-plan.md` — **built (#552); kept for its rationale and its Wear OS 7 device
  checks.** Session controls: action buttons on the runner's ongoing notification, promoted to a Live
  Update so a Wear OS 7 watch shows them, with no watch app and no data on the watch. Decided on the
  map #540, whose tickets hold the reasoning; its "Aiming every tap" is why every button carries its
  session and step.
- `docs/native-migration-plan.md` — **M0 executed (go); M1 landed; M2 shipped (0.11.2); M3 shipped
  (0.12.0); M4 shipped (0.13.0); M5 done (0.14.0); M6 done (0.15.0); M7 done (0.16.0, map #335);
  M8's UI decided (Compose Multiplatform) and its Phase 1 done (map #397).** Moving to
  Kotlin/Compose (then iOS) inside the shipping app: the native shell hosted the not-yet-migrated RN
  screens via `expo-brownfield` until M7's first PR removed RN (#357), and each milestone ships to
  Play and deletes RN code. Its M0 spike report holds the brownfield build facts (AAR scopes, plugin
  resources, Windows CLI), history now.
- `docs/ios-plan.md` — **superseded in its mechanics by M8's Compose Multiplatform decision; not
  executed.** Shipping to the App Store, planned as an Expo build of the RN app: the code changes it
  counts as shipped went with RN at M7 (#357), and iOS is re-planned as M8 when that starts. Its
  banner says which sections are history and which reasoning carries: the background-cue, Files-app,
  localization and store decisions. Names the claims in the root `AGENTS.md`, the
  decision log and the README that stop being true the day it ships.
- `docs/import-prominence-plan.md` — executed; kept for its rationale. Closing the gap between a
  listing that led with the file-you-own wedge and an app that reached it through a header link and a
  Settings row. Four copy-and-a-link slices and one translation, plus the list of louder options
  refused and why — which is the half that still applies.
- `docs/layout-review-plan.md` — executed; kept for its rationale. Acting on an external design
  review of every screen. Half of it is the list of the review's claims that are *false*, checked
  against the code, plus the four places the plan itself was wrong on device — both so the same
  arguments aren't made again from the same screenshots.
- `docs/timed-hold-auto-end-plan.md` — executed; kept for its rationale, not as a backlog. Ending a
  `timed_hold` at the top of its range, and making `hold_sec_min` optional.
- `docs/backup-folder-plan.md` — executed; kept for its rationale, and for the device-only checks it
  leaves open. Writing the library and the log into a folder the user picks once.
- `docs/program-rest-days-plan.md` — executed; kept for its rationale. A program week that says
  "today you rest" (`rest_day: true`, no `workout`), and how it clears itself off the home screen.
- `docs/exercise-images-plan.md` — executed; kept for its rationale, not as a backlog. A bundled line
  drawing per *seeded* exercise, keyed by id, with no format change and no storage. Shipped **vector**
  rather than the raster the plan assumed, which is why the alpha and `@3x` half of it reads as moot.
  The rest is why the obvious version — a user-supplied photo per exercise — was costed and cut,
  including the two `expo-file-system` picker facts that survey turned up.
- `docs/stats-redesign-plan.md` — executed; kept for its rationale. Reworking the Stats screen: a
  four-week training calendar in place of the weekly bars, Getting stronger narrowed to what actually
  moved (fixed-length holds out, flat rows folded into one), records marked inline, and the all-time
  totals dropped. Names what is left for later (the per-exercise chart it named has since shipped, in
  Exercise detail), and the two checks still open: the site screenshot and a large-text pass on a
  device.
- `docs/up-next-plan.md` — executed; kept for its rationale, and for the device checks it leaves open.
  The runner's "Coming up" sheet: tapping the workout name
  opens a read-only timeline of what's left, with the circuit round you're in spelled out and the rest
  collapsed. Names what it deliberately doesn't do (circuit names are the follow-up, and a format
  change), plus a bug it found outside its scope, RN's runner stranding a session left by back or
  swipe, which went with that runner (#308).
- `docs/for-time-plan.md` — **built; kept for its rationale and its device checks.** The `for_time` exercise type: N rounds of the same
  work done as fast as possible and scored by the clock, plus an optional load on `for_time` and
  `amrap` alike (AMRAP's record order changing with it). Decided on the map #644, whose tickets hold
  the reasoning. Names per-round splits as its follow-on.
- `docs/load-over-distance-plan.md` — **built; kept for its rationale and its device checks.** The `loaded_distance` exercise type: a
  set distance covered under a load (sled push and pull, carries, lunges), its time logged per set,
  plus a load convention for every load key and the "Hybrid Race" pack. Decided on the map #664,
  whose tickets hold the reasoning. Names a race result view and load progression as its follow-ons.
- `docs/adaptive-layout-plan.md` — **built; kept for its rationale and its device checks.** Kettle in every window size: a rail from
  600dp, Progress side by side, Library list and detail from 840dp, a runner whose number fits the
  window and whose controls don't grow, and state kept across every resize. Decided on the map #656,
  whose tickets hold the reasoning. Names keyboard and mouse as cut, and hands iPad to M8, which added a foldable iPhone.
