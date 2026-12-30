# Decision log

> **Reference, not a plan.** Nothing here is open work — this is why things ended up the way they
> did. It lived inside `implementation-plan.md` until it was 411 of that file's 869 lines, while
> eight source files and `AGENTS.md` cited "the decision log" by name and none by path. Open work is
> in [`open-work.md`](open-work.md); shipped write-ups are in [`history.md`](history.md).

Why things ended up the way they did, for decisions that span more than one commit. Named "What's
genuinely left" until it had grown to ~210 lines of *completed* work under a backlog heading — the
label had stopped being true, which is how it grew without anyone noticing.

**Adding to this file:** don't log a shipped feature here just because it shipped. The commit message
is the record — it has the root cause, the alternatives, and correct attribution, and `git log -S` can
find it. Add an entry only when the reasoning **isn't discoverable from a single commit**: a
constraint that shapes future work, something deliberately rejected (so it isn't re-proposed), or a
decision assembled across several commits. Open work belongs in the sections at the bottom, not here.

- ✅ **A card is for one privileged object; a list of peers is rows.** Every list in the app drew its
  items as a filled surface with a 1px border and a 16px radius — Workouts, Library, Programs, History
  and Settings each held a byte-identical copy of that style — so twenty-six workouts meant twenty-six
  frames competing with the twenty-six names inside them. They are hairline-separated rows now, in
  `components/list-row.tsx` then and native's `shell/list/ListRow.kt` since the library flip (#245),
  which exists as much to stop the five copies reappearing as to change them. Three things worth
  knowing before adding a sixth list:

  - **The metrics are exported** (`ListRowMinHeight`, `ListRowVerticalPadding`) because two screens
    need a row that is *not* `ListRow`: History's expands in place, so it is a vertical container with
    a pressable header inside, and Settings' are conditionally-rendered siblings in a section rather
    than `FlatList` children. Share the numbers; don't retype them.
  - **Rows carry no horizontal padding.** The card's own padding used to sit on top of the screen's,
    indenting every name 30px while the title and search box above sat at 16px.
  - **A list needs a drawn top edge** (`ListHeaderRule`). Without a fill on the rows the search box
    just stops and names begin, so the first row reads as more header.

  The rule has one apparent exception that isn't one: History's rows still *expand*, which is a
  disclosure rather than a peer row — but the surface went anyway, because keeping it made History the
  one tab whose list looked boxed while the other three did not. Sibling lists that look subtly unlike
  each other read as a bug rather than as a distinction, which is the same failure the runner's two
  progress indicators had at the same time.

  **The runner's Coming up sheet is the one real exception, and it is deliberate.** Its list is a
  timeline, with nodes on a rail and no hairlines, because it isn't a list of peers. It's a sequence
  with a now, a next and an end, and showing position is the reason it exists. It lives inside the
  always-dark runner with its own vocabulary, so it can't read as a subtly different copy of
  `ListRow`. The reasoning, and the two row-based layouts drawn and rejected, are in
  [`up-next-plan.md`](up-next-plan.md). Don't restyle it into rows.

  **Home's workout preview (#280) shares that exception, and is the only other place that may.** It
  is the same object, one session's sequence to its end, before it starts rather than partway. The two
  shared a component until Coming up became a subway map with a rail of its own (#415); the preview kept
  the plain timeline (`shell/timeline`). What licenses it is that it shows a
  *session*, not that it is read-only or on a sheet: a list of workouts, programs or logged sessions is
  peers, and stays rows.

- ✅ **List sorting was built, collapsed, and then deleted. Don't rebuild it.** Workouts, Library and
  Programs had a three-option order control (`custom` / A–Z / `recent`) in a permanent row of pills.
  A design review called it chrome — "sorting a list you search is chrome" — and was right twice over:
  the control cost each of those screens a permanent line to display two options nobody had chosen,
  and on Library it sat directly under the type-filter row, so the screen opened with two
  near-identical rows of pills doing unrelated things. An intermediate version collapsing it to a
  header trigger that opened a bottom sheet was built and rejected on sight, for turning a control you
  could read at a glance into one you had to open.

  Every list now renders in **library file order**, which was already the shipped default on all three
  and is the only order a hand-written, hand-shared file can be said to have an opinion about.

  **One exception, and it isn't a sort (#488).** The program Today runs leads Programs, and the
  workouts it trains lead Workouts, in the order it first trains them; everything else stays in file
  order, and a search's ranking still beats the lead. That's one privileged object surfacing, with no
  control and nothing persisted. An A–Z Exercises was turned down on this entry's grounds.

  **One hazard outlives the feature.** `listSort` was a real persisted preference, so every
  `preferences.json` in the field still carries it — it was removed from the app, not from anyone's
  disk. Zod objects strip unknown keys rather than rejecting them, which is the only reason those
  files still load; a `.strict()` on the preferences schema would turn every existing install into a
  failed parse and silently reset the preferences they *did* set. `preferences-file.test.ts` pins
  exactly that, and the same applies to any preference dropped in future.

- ✅ **`entryBest` is the single definition of "doing more".** It decides which entry types compete
  for a record and on what — a loaded exercise on load, a bodyweight one on reps, a hold on seconds, a
  loaded distance on distance, then load, then time —
  for the completion screen's records and its "Against last time" (`againstLastTime`), the runner's
  live best-marker, Sessions' PR badge, and the Stats screen's per-exercise trend. It is exported for
  those rather than restated, because parts of the app disagreeing about whether a session was an
  improvement is a bug no test would catch. Two local additions, on the receipt only: at a weight that
  held, "Against last time" also compares the most reps at that weight (`repsAt`), and for a loaded
  distance the time at that weight ("152 kg, 3 s faster", `timeChange`). Neither is something
  `entryBest`'s ranking can say, and its goldens hold as is.

  **Its omissions are inherited, not re-decided.** `hiit` rounds and `emom` minutes are bounded by the
  exercise's own config, so a rise there reports that the *workout* was edited; `cardio` has real
  records, but comparing distance across two routes needs rules the app doesn't have. A
  `loaded_distance` exercise does compete, because it is one lane by convention: another sled or gym is
  a second exercise (map #664). That is why the
  Stats screen covers strength work and holds and says so, rather than appearing to cover everything.

  **The Stats trend drops one more thing, and deliberately not through `entryBest`:** a `timed_hold`
  with a single target — `hold_sec_min` and no `hold_sec_max`, or a `hold_sec_max` equal to it, which
  the schema and `validateConfig` both accept. The runner ends it at that target and clamps the logged
  time to it, so its number is its config rather than a measurement — the `hiit`/`emom` argument
  exactly, and on a mobility-heavy log it was most of the screen. The rule sits in `exerciseProgress`,
  which has the library, because records and the runner's live marker can't fire on a fixed hold
  anyway: nothing beats a full hold, and a tie is not a record. Putting it in `entryBest` would thread
  the library into the runner for no change in behaviour. It judges the **current** config, since the
  log doesn't record the one a session ran under.

- ✅ **The Stats screen deliberately does *not* inherit History's search.** `open-work.md` predicted the
  opposite: History's stat tiles narrow to the visible subset and relabel themselves "N of M", so
  charting an unfiltered set after arriving from a filtered list looked like it would break the same
  expectation. It doesn't, because the premise differs — those tiles sat *above the filtered list* and
  had to describe it. Stats is not looking at a list. It always reports the whole log, which is also
  the only reading under which "this week" and a day streak mean anything: a streak scoped to a name
  search is not a streak.

- ✅ **A program's weeks run in the order they are written, and `day` is never interpreted.**
  Home's rotation (`rotation` in native `domain/NextUp.kt`, `sortedProgramWeeks` in RN's
  `next-up.ts` until #235) sorts on `week` alone and leans on a stable sort to leave one week number's
  days in file order. It used to break
  ties on `day.localeCompare`, and the failure is worth recording because **the workaround outlived
  the discovery of the bug**: labelling a calendar week `Monday`…`Sunday` — the obvious way to write
  one — ran it *Friday → Monday → Saturday → Sunday → Thursday → Tuesday → Wednesday*, and numbered
  labels broke past `Day 9` (`Day 10` sorts before `Day 2`). Three things follow, and the middle one is
  the reason this is an entry rather than a commit:

  - **The seed library's `Day 1`…`Day 7` labels were the workaround, not a convention.** They were
    chosen so the labels would sort into training order, and that constraint was written into
    the seed's code, its translation table and this file — three places pinning a *symptom*. The
    labels are now free text; the entries' order is what matters. Don't reintroduce a rule about what
    days may be called.
  - **It was only ever wrong on one of the two screens.** `program-detail.tsx` sorts by week number
    alone and so always listed the honest file order, so a program displayed Monday-first and *ran*
    Friday-first with nothing on screen admitting the disagreement. A bug that contradicts a
    neighbouring screen is invisible in tests that only ever ask one of them.
  - **The old cases couldn't catch it.** Every `next-up.test.ts` case used `Day 1`/`Day 2`/`Day 3`
    written in order, which sorts identically under both comparators — a fixture chosen to dodge the
    bug, so the suite passed either way. The replacements pin weekday names, ten numbered days, and
    sort stability directly.

  The comparator now has no tiebreak on purpose. Adding one back is the bug.

- ✅ **A slot's identity is its `(week, day)`, with no id behind it, and only the editor rewrites the
  log.** Decided on #461. A week of two or more slots labels every one, differently, so the pair a
  session records names one slot; the editor's Save moves the log when it moves a slot, and unplaces
  (week and day cleared, program kept) the sessions of a slot it removes. Three alternatives were
  weighed and rejected, so they aren't re-proposed:

  - **A stable slot `id`.** It would survive every edit, but it is a field every hand-written and
    assistant-written file would have to invent and keep unique, for an identity the pair already
    gives once the labels are unique.
  - **A positional index** (the session records "slot 4"). Any insert, duplicate or reorder silently
    re-points every later session, which is the bug this replaced, moved somewhere less visible.
  - **An import rewriting the log.** An import can't tell a renamed slot from one replaced by a new
    one, and a wrong guess rewrites history the user can't see changed. The editor knows which entry
    became which (each draft entry keeps its key), so only it carries the log along.

- ✅ **The four list screens are `FlatList`s, and their chrome is a `ListHeaderComponent` *element*.**
  Build, Programs, Library and History all rendered every row into a plain `ScrollView` + `.map`, so
  any state change on the screen re-rendered every card that existed — fine at seed-library size, and
  the reason a search box was going to feel bad on a real log. Two rules come out of it, and only the
  first is obvious from reading the code:

  - **Never `ListHeaderComponent={() => <Header/>}`.** An inline arrow is a new component *type* on
    every render, so React unmounts and remounts the whole header rather than reconciling it. Today
    that costs nothing visible; the moment a `TextInput` lives up there it silently eats every
    keystroke, because the remounted input has no focus. Passing an element (or a stable module-level
    component) is what makes the search work planned below possible at all. Library and History
    already have a search box in that header, so this is load-bearing now, not a precaution.
  - **A row's props have to be comparable for `memo` to do anything.** Every card navigates or calls a
    shared `useCallback` rather than taking a lambda built per row per render, which is what keeps the
    prop set down to values that actually compare equal. History is the one where this is tested
    directly (`history.test.tsx`): the cards take `expanded` as a prop now instead of each reading
    `expandedId`, and a comparator that ignored it would leave the wrong card open — three of those
    tests fail against exactly that bug.

- ✅ **Formatting is oxfmt's, and it deliberately does not own the docs.** The repo went a long time
  with no formatter, which cost real time: reaching for `pnpm dlx prettier` ad hoc reformats a file to
  Prettier's defaults and fights the whole codebase's style, and a subagent has no way to infer an
  unwritten convention. oxfmt was chosen over Prettier because the repo already lints with **oxlint,
  which is the same Oxc toolchain** — so the two agree instead of needing a compatibility shim. Vite+
  was considered first and rejected: it is commercial, and this app is free with a tip jar that only
  covers the Play developer fee, so a per-seat tool can't be justified here. It also couldn't have
  replaced Metro, which bundled the RN app until M7 (#357), and couldn't be allowed to drag the test
  runner with it: `jest-expo` was what made the RN preset and the native-module mocks work then.

  Two exclusions in `.oxfmtrc.json` that are decisions, not oversights, and shouldn't be "fixed":

  - **Markdown.** oxfmt rewrites prose emphasis (`*raw*` → `_raw_`) and dropped the indent on a
    wrapped list continuation in AGENTS.md, which changes how it renders. The docs are hand-wrapped;
    that's a regression, not a normalization.
  - **`package.json`.** The package manager rewrites its key order on install, so two tools owning it
    means a dirty tree after every install.

  `printWidth` is 125 because that's where the code already sat — 92 lines exceeded it against 145 at
  120, so it rewraps what is genuinely long rather than relitigating lines that were fine.

- ✅ **The tip jar is the whole monetization story, and nothing is gated behind it.** Kettle ships to
  Google Play only for now ($25 one-time); the App Store's $99/yr is deferred until the app shows
  traction, so the bar to clear is deliberately low. The app is backend-free, so marginal cost per
  user is zero — which is why there is no subscription (nothing recurring is delivered) and no ads.

  Two constraints this places on future work, neither discoverable from the commit that added the
  screen:

  - **No third-party purchase or analytics SDK.** RevenueCat was the obvious choice and was rejected:
    it transmits app user IDs, device identifiers and purchase events to its own servers, which would
    force a Play **Data Safety** declaration. "No data collected / no data shared" is currently true,
    it is printed on the store listing, and it is the thing that distinguishes Kettle from Hevy,
    Strong and Fitbod. Play Billing keeps the transaction inside Google Play, where payment data never
    reaches app code. RevenueCat's real advantage is cross-platform entitlements, which is exactly
    what's deferred with iOS. **Adding EAS Update, Sentry, or any analytics would break the same
    claim** — treat zero declarations as a product constraint, not an accident.

    "Inside Google Play" turned out to be incomplete (#339, settled in #347). Since PBL 6.0 the
    library logs its own usage ("API usage … and service connection issues") through `datatransport`
    to `firebaselogging.googleapis.com`, with device context attached (model, build fingerprint,
    locale, country, MCC/MNC, network type, time zone; no advertising or Android ID). It starts once a
    `BillingClient` exists, which in Kettle is only the Support screen. That was checked on an
    emulator: no traffic from the app's UID across every other screen, then an upload job and a
    socket to `firebaselogging` within seconds of opening Support. The form stays "no data
    collected": we read these logs as part of "Google Play's billing system", which Play exempts when
    the app never accesses the data, and Kettle never does. Google has not ruled on it either way, and
    no support ticket was filed. Kettle's own copy (privacy page, site, listing description) says
    "no network requests *of its own*" and names this exception, so it never claims more than the
    code does. Two consequences:

    - **Any PBL bump means a re-check.** Read its release notes for logging changes, and re-run
      #339's `:app:dependencies --configuration releaseRuntimeClasspath` diff for a new transmitting
      artifact or permission. The release notes are the only first-party record of what the logger
      sends; its proto is obfuscated.
    - **Building a `BillingClient` anywhere but Support moves the disclosure.** Deferring it to the
      tip tap was considered and refused: the buttons would lose Play's localized prices, and
      recovering an unconsumed purchase would wait for a tap.

    emoji2's launch-time font query was looked at too and doesn't count: it is IPC to Play services,
    and the fetch and its logging are Play services' own, not the app's or an SDK's.
  - **Tips must stay in-app.** Linking out to Ko-fi/PayPal violates the Play Payments policy for
    non-nonprofit developers. This is the policy risk, not the Data Safety form.

  Shape: three **consumable** tiers (`tip_small`/`tip_medium`/`tip_large`), so a repeat tip is
  possible — consuming each purchase is load-bearing (`consumeAsync` in the native shell since M4,
  `finishTransaction({ isConsumable: true })` under expo-iap before it), since without it Play treats
  the SKU as owned and refuses every later purchase of that tier, and refunds it after three days.
  **Consume, then record** (native, #198), the reverse of RN's order: a tip can then be counted only
  once, since a sweep finds only what was never consumed, where recording first let a failed consume
  be counted again. The cost is a tip consumed but not yet recorded when the app dies between the
  two, which is lost to the count; that's the side to err on for a thank-you counter. For the same
  reason a consume is never given up on: Play finishes it whether or not anyone is waiting.
  Consumables aren't restorable from Play, so "has tipped" can only live locally: `supporter.json`,
  app-owned JSON deliberately outside the hand-editable YAML library. There is no receipt verification
  because there is no backend to verify against; the downside is a contrived free tip, which costs
  nothing that was ever owed.
  `useTipStore` is **not** in `_layout.tsx`'s startup gate — the root layout renders `null` until every
  store it awaits is ready, and cold start shouldn't wait on a file almost nobody has. *(RN's read of
  the file went with RN Settings in the preferences flip, #238; native reads it alone.)*

  The paywall line, if a Pro tier is ever revisited: **export stays free** regardless. Gating it would
  contradict the data-ownership pitch that the whole product rests on.

- ✅ **Full program CRUD, including override editing.** Drag-to-reorder blocks and exercise delete
  exist too (`deleteExercise` in the library store, wired to a "Delete exercise" button in
  `exercise-editor.tsx` with the same confirm-dialog/in-use-guard pattern as workout delete — blocked
  if a workout block or circuit member still references it) — library CRUD (exercises + workouts) is
  complete. `src/app/program-editor.tsx` does name / add-remove-week / per-week week-number-stepper+
  day+workout-picker+notes / delete-program, via the already-existing `saveProgram` plus a new
  `deleteProgram` (mirrors `deleteWorkout`/`deleteExercise`'s shape exactly; no in-use guard needed
  since nothing in the domain model references a program by id — a past session's `program` field is
  already denormalized, same as everything else in `sessions/`). Reachable from a FAB on
  `programs.tsx` (create) and a pencil icon on `program-detail.tsx` (edit). One thing this pass
  deliberately did *not* do: reuse `ReorderableList` for the weeks list, even though it was built with
  reuse in mind — a program week's display order is driven entirely by its `week` number field
  (everything that reads it, `program-detail.tsx` and `src/domain/program.ts`'s
  `findProgramWeek`/`programWeekNumbers`, sorts/looks up by that number, not array position), so
  dragging rows around wouldn't actually change anything.

  **Override editing** (initially deferred as a fast-follow, now shipped): a week's `overrides` — the
  per-exercise/per-circuit config patches — are editable via a new `src/components/
  program-override-editor.tsx`, embedded per-week in `program-editor.tsx`. The genuinely hard part was
  the snake_case/camelCase mismatch: `ProgramOverride.config` is a partial *raw* (snake_case) patch
  (per `applyExerciseOverride`/`applyBlockOverride`), but every in-app config form works in camelCase
  domain values. Solved with two new exported inverses in `yaml-mapping.ts`,
  `diffExerciseOverride`/`diffBlockOverride`, which round-trip a base and an edited value through the
  same private `exerciseToRaw`/`workoutBlockToRaw` used internally by `applyExerciseOverride` and
  return only the raw keys that actually changed — so the override editor can just reuse
  `exercise-editor.tsx`'s existing `CONFIG_FIELDS`/`configToStrings`/`buildExercise` (now exported) as
  an ordinary camelCase form and never has to know about snake_case itself. Editing an *existing*
  override pre-fills the form from the base value with that override already applied (via
  `applyExerciseOverride`/`applyBlockOverride`, so it shows what's actually in effect, not the
  unmodified base), rather than resetting to defaults. The "add override" target picker is scoped to
  what the week's selected workout actually contains: exercises referenced by its blocks/circuit
  members, and circuit blocks that have their own `id` set (an id-less circuit can't be a block-override
  target, matching the documented rule in the program guide, `programGuide.overrides.body`). Deliberately unhandled: an override
  isn't re-validated or cleared if the week's workout is later changed to something that no longer
  contains its target — matches the existing looseness elsewhere (`merge.ts` doesn't validate override
  targets either); a stale/unresolvable override still renders (read-only, no edit tap) with its
  remove control intact.
- ✅ **Per-exercise progression, including a volume chart.** `src/app/exercise-editor.tsx` shows a
  "Recent" section (only when editing an existing exercise, and only if it's actually been logged)
  listing the last few times it was done, newest first, via `exerciseHistory(sessions, exerciseId,
  limit)` in `src/state/selectors.ts` (also exports the existing `sessionEntrySummary`, previously
  private, as the per-type formatter — "8 · 7 · 5 reps", "20s · 18s · 15s", etc.). Above that list sits
  a new `src/components/volume-chart.tsx` — a small `react-native-svg`-based bar chart (that dependency
  was already installed, unused until now) built by following the `dataviz` skill's procedure: one
  consistent numeric "volume" per exercise type (`entryVolume` in `selectors.ts`, next to
  `sessionEntrySummary` — Σreps×weight for `reps` (or Σreps if bodyweight), Σhold-seconds for
  `timed_hold`, `roundsCompleted` for `hiit`/`amrap`, Σreps for `emom`, distance-or-duration for
  `cardio`), one flat accent-colored bar per session (single series, no legend needed), rounded-top/
  flat-baseline bars via a custom `Path` (`Rect`'s `rx` rounds all four corners, which isn't what a
  bar-anchored-to-a-baseline should look like), and — a deliberate, explicitly-reasoned deviation from
  the skill's "always ship a hover/tap tooltip" default — direct value labels on each bar instead of
  interactive tooltips, since touch has no hover, the chart is a small embedded sparkline (axes
  intentionally omitted, per Tufte's original definition) sitting directly above a list that already
  spells out every exact value as text, and the skill itself names direct labels as the sanctioned
  alternative for exactly this case. The chart reads oldest→newest left-to-right (natural
  progress-over-time reading order) while the list below it stays newest-first — a deliberate, called-
  out inversion between the two, not an inconsistency. Verified by actually driving two real sessions
  to completion (6 reps/set, then 9 reps/set) and looking at the rendered output, per the skill's
  final "render it and look at it" step, not just trusting the code: two bars, correctly ordered,
  correct heights (24 vs 36), correct labels.

  Also deliberately *not* done: no "last time" hint live inside the session runner while performing a
  set — that's a separate, larger feature (touches the timer-critical `use-session-runner.ts`), flagged
  as a follow-up rather than folded in here; and no chart interactivity beyond the direct labels (see
  above), since a tap tooltip would just repeat what the list below already shows.
- ✅ **Quick-add a new exercise from the workout builder.** New `src/components/new-exercise-form.tsx`
  — a mini version of `exercise-editor.tsx`'s own form (name, type pills, per-type `CONFIG_FIELDS`
  grid, notes), reusing its now-exported `buildExercise`/`CONFIG_FIELDS`/`TYPE_OPTIONS` — embedded
  inline in both of `workout-editor.tsx`'s pickers behind a "+ New exercise" row, rather than a
  navigate-to-`exercise-editor`-and-back flow (the workout draft being edited is unpersisted local
  state; navigating away would need real plumbing to avoid losing it). On create, the new exercise is
  persisted via the existing `saveExercise` and then dropped into whichever picker triggered it: the
  plain block picker calls `addBlock` (closes the picker, same as picking an existing exercise); the
  circuit picker calls `toggleCircuitMember` and **stays open**, since building a circuit means
  picking several exercises, not just the one just created. It originally carried its own local
  `slugify` copy — the 4th, following the then-precedent of small per-screen copies — which is what
  finally made the duplication worth removing: all four now import `domain/slug.ts`.
- ✅ **kg/lb is a display preference, and there is now a preferences store to hold it.** Two things
  here shape future work and neither is visible from the commit that added the toggle.

  **Storage stays metric, unconditionally.** `exercises.yaml` is a file users hand-edit, export and
  share, so `target_weight: 60` has to mean the same thing wherever it's opened — a library whose
  numbers changed meaning with the reader's settings would be unshareable, which is most of the
  product's pitch. `:shared`'s `Units.kt` is the only converter (`domain/units.ts` until #353), and the
  preference is read for display only. A pound value must never reach disk.

  **The lossy direction is solved by not converting, not by rounding.** Pounds display at 0.1 and
  kilograms store at 0.01, which is what makes a *pound-authored* value survive the trip (135 → 61.23
  kg → 135.0); showing pounds at two decimals instead would put the quantisation on screen as 134.99,
  in front of the person who just typed 135. The reverse trip can't be fixed the same way, because
  0.1 lb is coarser than 0.01 kg: 100 kg shows as 220.5 lb and converts back to 100.02. So
  `buildExercise` takes `previousWeightKg` and keeps the stored value when the field wasn't edited.
  Without it, opening an exercise in pounds and saving an unrelated change quietly moves its weight —
  a little further on each save — and in the override editor invents an override nobody asked for.
  Any future editor of a stored weight has to pass it too.

  Two smaller calls: the −/+ step is 5 lb rather than a converted 2.5 kg, because 5.51 lb matches no
  plate or rack anyone owns and the stepper exists to move in increments the equipment has; and
  `measurementSystem: 'uk'` maps to **metric**, since British gyms load kilo plates however the UK
  weighs people.

  **`preferences.json` now exists**, app-owned JSON next to `supporter.json` and deliberately outside
  the library — and the appearance preference has since migrated onto it, closing the reset-on-relaunch
  bug. Unlike the tip store it *is* in `_layout.tsx`'s startup gate (and since the preferences flip,
  #238, it only reads: native Settings writes the file): it decides how every weight
  renders and what color the app is, so arriving after first paint would swap both under the user.
  `loadPreferences` returns `null` rather than a default, so "never chosen" reaches the store, which is
  the only layer that can answer it with the device's own measurement system.

  **Every field added here after the first release must be `.default()`ed, not required.** A missing
  key fails `safeParse`, and `loadPreferences` answers a failed parse with `null` — so a required new
  field would silently reset every *other* preference in the file for existing users. `themePreference`
  is the worked example.
- ✅ **A11y is complete, and two constraints from finishing it shape anything that touches it next.**
  The pass now covers every interactive control; what isn't visible from the commits is why two
  things are shaped the way they are.

  **The reorder handle carries the screen-reader path, not the row.** `ReorderableList` was
  gesture-only, and a drag has no non-visual equivalent, so the handle also takes
  `accessibilityRole="adjustable"` plus `increment`/`decrement` actions. The obvious alternative —
  putting the actions on the row wrapper — is wrong and shouldn't be re-proposed: making the wrapper
  `accessible` collapses the row into one element and *hides* the remove button and the circuit's
  text fields inside it, trading a reorder path for several controls. The labels are a required prop
  (`labelsFor`) rather than defaulted, because the component has no locale bundle of its own and an
  English default would be a hardcoded string no `pt` test could catch.

  **`react-native-web` drops `accessibilityActions` and `accessibilityValue` entirely** — it maps
  role and label only, so in a browser the handle is a named `role="slider"` with no actions and no
  position. Verified by reading the rendered attributes, not assumed. So the non-gesture reorder is
  **native-only, and a browser check cannot see it**; the jest tests cover the wiring, and TalkBack on
  a device is the only thing that can confirm the rest. (The web build ended in M6, #298, so there are
  no web actions left to fix; only TalkBack can still confirm the rest.)

- ✅ **Backups go into a folder the user nominates, not into anyone's cloud.** The gap this closes is
  that a lost phone loses the entire training log, and "export anytime" is a manual ritual nobody
  performs. Three options were on the table and two were rejected on the same constraint:

  - **A cloud backend** — rejected. It is the one thing the app has never had, and adding it means an
    account, a server to run, and a **Data Safety** declaration that ends "no data collected / no data
    shared". That claim is printed on the store listing and is what distinguishes Kettle from Hevy,
    Strong and Fitbod (see the tip-jar entry, which rejected RevenueCat on exactly this ground).
  - **Android's platform auto-backup** — rejected, and this is the one worth recording because it
    looks free. It is opaque to the user, it restores only onto a *fresh install of the same signing
    identity*, there is no way to see whether it ran, and it silently does nothing for anyone with
    backup switched off. A backup a user cannot see, verify or read is not the reassurance the gap
    needs. It also interacts badly with the APK-vs-Play signing split recorded below.
    **Rejected as *the* backup, and left on as a safety net behind it** (#640). Turning it off (#627)
    bought nothing the zero-data claim needed: the app transmits nothing, the copy goes to the user's
    own Google account under their own setting, and since Android 9, with a screen lock set, it is
    encrypted with it, unreadable to Google and to us. What turning it off cost was real: no restore
    on a new phone, and on Android 12+ no phone-to-phone transfer on most makers' phones either. So
    both copies carry everything, and `:repo-checks`' `BackupRulesTest` fails the build on a rule that
    would drop the library or log from either, a rule file unwired or shadowed, or a backup agent.
    None of this changes the entry's conclusion: the copy may still never be what the app points a
    user at, since they can't see it ran, and Export or the folder below stays the sure way.
  - **A folder the user picks, written by us** — taken. The user's own filesystem, so no SDK, no
    network call, and nothing to declare: the zero-data-collected claim is untouched. The files land
    where whatever sync client they already run can see them, which means the choice of *where* stays
    theirs, matching the data-ownership pitch the whole product rests on.

  Three consequences that outlive the commit:

  - **It is Android-only, and that is a platform fact rather than a scope cut.** Android takes a
    persistable URI permission on the picked tree; iOS grants access for the app session only and
    stores no bookmark. "SAF: what the backup folder relies on", below, has the evidence. A folder chosen on iOS would look
    set and quietly stop being written to, so the section is hidden there rather than greyed out.

    **That stays true about folder *picking*, and iOS has a different answer to the same question.**
    `UIFileSharingEnabled` and `LSSupportsOpeningDocumentsInPlace` put the app's own Documents folder
    in the Files app, where the user's iCloud Drive, Dropbox or Working Copy can already reach it. It
    is a better fit for the ownership pitch than the SAF dance rather than a consolation prize: the
    user doesn't nominate a folder, they *have* one, there is no second copy to drift, no grant to
    expire, and Kettle keeps writing where it always wrote. Two Info.plist keys and a paragraph of
    Settings copy, no code that runs. The three consequences below are unaffected — in particular the
    copy still may never say "restore", and it matters more there, since files sitting in the Files
    app look like a backup already.
  - **The copy may never say "restore".** Nothing imports a session log back (see "The session log is
    export-only" below), so a backed-up `kettle-history.yaml` preserves the data in a readable form
    and cannot be reloaded. The library can be re-imported; the log cannot. Session-restore is a
    separate, larger job — the honest copy is what makes it a follow-up rather than a blocker.
  - **The chosen folder is app-owned state and lives in `preferences.json`.** Never in the YAML
    library, which is a file users export and share: a recipient has no business inheriting a path
    into someone else's phone, and every backup would otherwise rewrite the file they hand-edit.
  - **"Forget this folder" cannot give the folder back, and the copy is worded around that.** SDK 57
    exposes `takePersistableUriPermission` — implicitly, inside the picker — but no
    `releasePersistableUriPermission`, so the grant taken at pick time outlives the URI being dropped
    from `preferences.json`. The app keeps write access to a folder the user has told it to forget,
    and each fresh pick adds another grant against Android's per-app persisted-URI cap. Nothing here
    can undo that, which is uncomfortable for a feature whose whole argument is about not holding
    anything the user didn't hand over. So the row says what it actually does — Kettle stops writing
    there and forgets where it was — and does not claim to hand the permission back. If the module
    ever exposes a release call, this is the entry that says why to wire it up.

- **SAF: what the backup folder relies on.** The facts `SafBackupFolder.kt` and `:shared`'s
  `Backup.kt` are built on, found while the folder was RN's (on `expo-file-system` 57, read out of its
  installed native sources) and carried into the native adapter at #238. Kept here because the code
  cites them and the SDK notes they first lived in went with RN at M7 (#357).

  - **The grant persists on Android and not on iOS.** On Android the `OPEN_DOCUMENT_TREE` result is
    kept with `takePersistableUriPermission`, masked to the result's own read/write flags, which is
    the platform's grant that outlives the process and a reboot (`keepGrant`). iOS's picker grants
    access for the app session only, and RN's never wrote a security-scoped bookmark, so a folder
    chosen there would look set and quietly stop being written to. M8 meets the same question on
    Swift's side: a bookmark, or the Files-app folder in the entry above. **The pick, kill and
    relaunch test has not been run on a device**, so treat the Android half as strongly evidenced
    rather than observed.
  - **A `content://` document is not a `file://` path, and these differences fail silently:**
    1. **A child isn't addressed by joining a name onto the tree URI.** That produces
       `…/tree/primary%3ADocs/name.yaml`, where a document URI is
       `…/tree/primary%3ADocs/document/primary%3ADocs%2Fname.yaml`. Children come from a query of the
       tree's children or from `createDocument`, which is why `list()` builds each URI with
       `buildDocumentUriUsingTree`. Built that way, the URIs match the ones RN's `list()` recorded,
       so a `backup-targets.json` an RN backup left still finds its files.
    2. **A directory can't be made with a path's `mkdirs`**; a tree is created through the provider
       or not at all.
    3. **`createDocument` on a name that exists makes a duplicate, not an overwrite.** The provider
       uniquifies it (`kettle-library (1).yaml`), so every write is find-then-write against the
       listing. `BackupTest` pins this one: unguarded, it turns a backup folder into one file per
       session.
    4. **Opened `"w"`, a document is overwritten from offset zero and not truncated**, so a write
       shorter than the last leaves the old tail behind: a `kettle-library.yaml` that won't parse, or
       parses into something wrong, and only when the library shrank. `"wt"` truncates. Delete and
       recreate also works and is worse, since it leaves a moment with no backup at all.
    5. **The descriptor has to be closed for the provider to see the write finish.** RN's
       `FileHandle` kept only the channel and never closed its `ParcelFileDescriptor`
       (expo/expo#47176, patched in until M7), and backups landed as files that existed and were
       empty. Native's `use {}` on the stream closes it.
  - **A document's name is its display name, not its id.** On-device storage's ids are paths, so the
    last segment reads as the name; Google Drive's are opaque (`acc=1;doc=encoded=…`), and a
    find-by-name over ids matched nothing there and made a new `(1)`, `(2)` pair every backup. So
    `list()` reads `COLUMN_DISPLAY_NAME`, and the backup also remembers the URI of each file it wrote,
    in `backup-targets.json`, falling back to that when no name matches.

- ✅ **The public APK is signed with the Play App Signing key, not with the EAS keystore.** This is the
  one decision in the repo that cannot be undone for anyone who acts on it before it is fixed, which
  is the only reason it is written down at this length.

  **The trap.** The Play build is an `app-bundle`, which Play App Signing **re-signs with Google's
  key**. Android identifies an installed app by its signature, so an APK signed with any other key is
  a *different app* to the OS. It refuses to install over a Play install, and the only way across is
  uninstall and reinstall, which deletes the user's entire training log. The same applies in reverse:
  someone who sideloads first cannot then move to Play.

  **Every APK this repo can build is signed with the wrong key**, and that is not an accident to be
  fixed — it is what an upload key *is*. `.github/workflows/android.yml` signs with the upload
  keystore (`docs/building-android.md`: "Google holds the signing key and re-signs every upload"), and
  `eas build --profile preview` used the EAS keystore before it. Neither can produce the app signing
  key, because neither has it. Only Play does.

  **Why the Play key won.** The whole product rests on the data being the user's, and losing the
  training log is the worst thing that can happen to someone using this app. Shipping a second
  artefact whose only failure mode is "you lose everything when you switch channels" contradicts
  both. The Play-signed universal APK — Play Console → App
  bundle explorer → Downloads → "Signed, universal APK" — carries the same signature Play installs, so
  a sideload and a Play install are the same app in both directions.

  **What it costs, so nobody re-proposes the alternative to save it.** That download is a manual
  Console step with no API, so a release cannot be fully automated, and `/release` deliberately stops
  and asks for the file rather than substituting one it can build. Two alternatives were considered and
  rejected: signing with the EAS keystore and simply warning people (the warning does not help anyone
  who has already installed, and "you will lose your log" is not a footnote), and giving sideloaded
  builds their own application id so the two coexist (no silent loss, but two ids to maintain and
  moving between them is a manual library export — and the session log cannot move at all, see "The
  session log is export-only").

  **The workflow's `variant=apk` is for your own phone, and is the likeliest way this goes wrong now.**
  It is one `gh workflow run` away, it lives in this repo, and `docs/building-android.md` describes it
  as "sideloadable" — which it is, onto a device you control. What makes it unfit for a release doesn't
  announce itself: the upload-key signature above. (Until M7 it was also `arm64-v8a` only, to skip
  most of a C++ compile; with no RN it is a universal APK, so it now looks even more like the real
  thing.) The 14-day artifact retention was set for the same reason and is worth reading as a hint: "an upload key
  is not a distribution key."

  **F-Droid is the same trap a third time**, and worth knowing before that conversation starts: it
  re-signs with its own key. IzzyOnDroid, which republishes the developer's own binary, does not.

- **Considered and rejected: consolidating `sessions/` into monthly files to reduce IO.** Would cut
  against the explicit "never rewrite all of history on save" rule (product plan §5.2) — the
  mid-workout incremental flush (`writeSession()` full-overwrites its file on every completed set)
  would have to rewrite an entire month's accumulated sessions instead of just the current one, a cost
  that grows through the month, regressing the thing the product plan calls "the make-or-break issue."
  It also weakens crash isolation between sessions. The actual unbounded-growth risk is
  `listSessions()` reading every session file at app launch (O(total sessions ever logged)) — if that
  ever becomes a real problem, the fix is lazy/paginated loading or a small separate index file, not
  changing the live-workout write path.
- **Considered and rejected: a database for the session log, in memory or on disk** (#322). An
  in-memory one buys nothing: `LatestFiles` already holds the whole log in memory, and a `:memory:`
  SQLite database is rebuilt from the same YAML on every launch at the same parse cost, and can't be
  the durable write path §5.2 requires. A persistent one as the source of truth would fork the
  format, the `conformance/` corpus, the backup folder and iOS's Files-app access. The measured cost
  was never the file store but how often native re-read it: the whole log was re-parsed after every
  logged set, every tab tap and every write. A warm read took about 165 ms per 1,000 sessions on a
  desktop JVM, roughly 85% of it snakeyaml parsing and the rest reading bytes. The fix is #324:
  native applies its own writes in memory once it is the only writer, and reads the folder only on
  `onStart`. If cold start with a large log is ever slow on a phone (not yet measured), the remedy
  is a disposable parse cache in `noBackupFilesDir`, holding parsed sessions only, keyed by a hash
  of each file's bytes. Size and mtime miss a same-size edit by an mtime-preserving copy, and
  hashing is cheap next to parsing. It shouldn't hold derived values like bests, which would move
  logic outside the `records` suite. Only if that file itself grows slow does SQLite enter, in
  `:shared`, after M7 unpins Kotlin.
- **Web had no persistence** (by necessity — `expo-file-system` doesn't support it); it degraded to
  an ephemeral in-memory seed library instead of crashing, which was a reasonable dev/preview
  experience but not real usage. The web build ended in M6 (#298), and the
  `isFileStorageSupported` guards went with it.
- ✅ **Fixed: starting a workout with zero runnable steps trapped the user on a blank screen.** Found
  by deliberately reasoning through edge cases, then confirmed in the running app: a workout with no
  blocks (fully allowed by `workout-editor.tsx` — only `name` is validated on save) resolved to
  `buildSteps() === []`, and `session.tsx`'s `ActiveSession` did `if (!step) return null` *above* its
  header/Finish-button markup — so after the pre-session 3-2-1 countdown played, the user landed on a
  fully blank black screen with nothing tappable, only escapable via the OS back gesture. The real
  condition is broader than "zero blocks," too: any workout where every block's exercise has
  sets/rounds/minutes at 0 hits the identical empty-`steps` case — and that's reachable through normal
  use, since `exercise-editor.tsx`'s `Sets` field (and its equivalents) is a plain numeric `TextInput`
  with no minimum, unlike the circuit `Rounds` stepper which clamps to ≥1 — a blank/zero value there
  silently produces a runnable-looking exercise that isn't. Fixed at the source: `buildSteps` is now
  exported from `use-session-runner.ts`, and `session.tsx` calls it once up front to check
  `steps.length === 0` *before* ever showing the countdown, short-circuiting to a "Nothing to run"
  screen (workout name, explanation, a `Close` button) instead of mounting the runner at all. Verified
  live: created a zero-block workout, started it through a real program week (not a raw URL — web has
  no persistence, so a full page navigation would've reset the in-memory library), confirmed the
  empty-state screen renders and `Close` navigates back cleanly. Deliberately not addressed in this
  same pass: adding a minimum-value guard to the in-app config forms (`exercise-editor.tsx`,
  `new-exercise-form.tsx`) so a 0-sets exercise can't be *created* in the first place — imported YAML
  already can't produce this (the zod schema requires `sets > 0`), but the in-app save path bypasses
  schema validation entirely, so it's the only way in today. Worth doing, but a separate, smaller
  follow-up rather than bundled into this fix.
- ✅ **Fixed: "next up" tracked a completed-session count instead of actual program progress; added Today-screen metrics.** `nextUpView`'s old logic (`src/state/selectors.ts`) picked
  `weeks[completedSessionCount % weeks.length]` — correct only if you always progressed through a
  program's weeks in strict lockstep, but `program-detail.tsx` lets you tap "Start this week" on *any*
  week card, so redoing a week or jumping ahead silently desynced the count from reality, which looked
  "random." Real fix: `Session` (`src/domain/types.ts`, `src/domain/schema.ts` as `program_week`/
  `program_day`, backward-compatible via `.nullable().default(null)` so pre-existing session files keep
  parsing) now records which week/day it was actually started under, threaded from `session.tsx`'s
  already-resolved `week`/`day` params through `use-session-runner.ts` → `session-history-store.ts` →
  `session-files.ts` at session creation. `nextWeekAfter` in `selectors.ts` replaces the counting
  heuristic with a direct lookup: find the most recent session tied to the active program that has a
  tracked week (`sessions` is newest-first, so `.find` gets it directly), locate that week in the
  program's sorted week list, and return the one after it — wrapping to the first week past the end (so
  finishing a program restarts it) and falling back to the first week when there's no tracked session
  yet (brand new program, or every existing session predates this change). Verified live: jumped
  straight to a program's last week (skipping the earlier ones — the case that broke the old count
  logic), completed it, confirmed Today's "next up" correctly showed the *first* week (wrap-around), not
  a count-derived guess.

  Also added a small stats row to the Today screen, reusing the existing `historyStats()` aggregator
  rather than a parallel stats shape: **current streak** (`currentStreak` — consecutive calendar days
  with ≥1 session, walking back from today; today not having one yet doesn't break it, only a full-day
  gap does) and **this week's activity** (`thisWeekStats` — `historyStats` pre-filtered to sessions
  since the current Monday, local time).
- ✅ **Start any workout ad-hoc, without a program.** `session.tsx` has always accepted a bare
  `workoutId` param (the non-program branch of its `resolved` memo), but nothing in the UI ever
  pushed it — the only two entry points were the Today tab's "next up" card and `program-detail.tsx`'s
  per-week "Start this week", both program-driven. So a plain "I just want to do this workout today"
  had no path at all. Fixed purely in the UI: each workout card on the Build tab now has a small
  circular play button that pushes `/session` with `{ workoutId }`; tapping the card text still opens
  the editor as before. No domain, storage, or runner changes — the resulting session simply has
  `program`/`programWeek`/`programDay` all null, which the "next up" logic already treats correctly as
  "not program progress" (`nextWeekAfter` filters on `session.program === program.id`, so an ad-hoc
  session can't shift a program's suggested week). Deliberately kept visually quiet after a first pass
  shipped a full-width solid-accent "Start" bar: that read as the card's primary action and made a list
  of workouts into a wall of orange, so it became a 36px accent-soft circle with just a play glyph, and
  the card's old `›` chevron was dropped since two right-pointing affordances side by side were
  confusing.
- ✅ **Fixed: leaving the session screen crashed with a redbox (web).** Read the library source rather
  than working around it, and the fix turned out to be a flag it already ships:
  `useKeepAwake(undefined, { suppressDeactivateWarnings: true })`. The mechanism, from
  `expo-keep-awake/src`: `useKeepAwake`'s cleanup calls `deactivateKeepAwake(tag)` with **no `.catch()`
  at all** unless that flag is set (`index.ts`), and the web `activate(tag)` only records the tag in
  its map *after* awaiting `navigator.wakeLock.request('screen')` (`ExpoKeepAwake.web.ts`). Any unmount
  that beats that promise leaves `deactivate` with no tag to release, so it throws
  `ERR_KEEP_AWAKE_TAG_INVALID` as an unhandled rejection. Every exit from this screen beat it, since
  finishing/closing navigates immediately — which is why it fired on completion, on `finishSession`,
  and on the empty-workout `Close` alike. Nothing leaks by suppressing it: the browser drops a screen
  wake lock on its own when the page goes away. Verified by driving a full session to completion and
  out: previously every such run logged the `pageerror`; the run after the fix logged no console
  errors of any kind. The web build ended in M6 (#298). The flag stays because it still guards
  something: native releases an unknown tag without complaint, but Android's `deactivate` rejects
  when there is no current activity, and without the flag that rejection is unhandled.
- ✅ **Fixed: a batch of UI-truthfulness bugs found by auditing the screens against the code.**
  (1) `history.tsx` had **`"July 2026"` hardcoded** — frozen to one month, and sitting on top of stat
  tiles that are `historyStats(sessions)` over *all* sessions; now reads "All time", matching both the
  tiles and the unfiltered list below. (2) Today's "Recent" rows rendered a trailing `→` but were a
  plain `ThemedView` with no `Pressable` — the same broken-button look already removed from
  `SessionNextCard` in b547bdd; the arrow is gone (they stay non-interactive, since there's no
  per-session detail screen to open). (3) The expanded history card showed *"self-describing · stays
  valid if the definition later changes"*, a note about the data model that had no business in the UI;
  removed, leaving Export anchored right.
- ✅ **Fixed: no minimum-value validation on exercise config forms.** Flagged as a follow-up when the
  "Nothing to run" screen shipped and left open until now — it was the only reachable way to create a
  workout with zero runnable steps, since the in-app forms write straight to the library store and
  never pass through the zod schema (imported YAML can't do this; `sets` is `positive()` there).
  `validateConfig(type, values)` — added in `exercise-editor.tsx`, since moved to
  `domain/exercise-form.ts` where its tests live — mirrors those schema constraints:
  required fields need ≥ 1, and `FieldDef` gained an optional `min` so the rest-length fields can carry
  `min: 0` — the schema has those as `nonnegative()`, and rejecting a zero-length rest would be
  stricter than the format itself. Wired into both creation paths (the full editor and
  `new-exercise-form.tsx`'s quick-add), since validating only one would leave the hole open through the
  other. Cardio deliberately keeps both fields optional: an unconfigured cardio exercise is a valid
  count-up stopwatch in the runner, not a broken step. Verified live: 0 sets is refused with "Sets must
  be at least 1", while a 0-second rest still saves.
- ✅ **Session delete, history search, and a Settings screen** (built by parallel agents; the
  integration and the two fixes below are the parent's).
  **Delete**: `deleteSession(id)` in `session-files.ts` (idempotent — `File.delete()` throws on a
  missing path, so the `exists` check is load-bearing) → a store action → a destructive-confirm control
  in History's expanded card, mirroring the exercise/workout delete pattern. Whole sessions only;
  editing a past session's individual entries is still not possible. *(Superseded: History and its
  delete went native in M4 (#187, #202), and the sessions flip, #240, deleted the RN `deleteSession`.
  Entry editing has shipped since, in the session editor, `shell/sessioneditor/`.)*
  **Search**: name search over the history list, reusing Library's search-bar styling. The stat tiles
  now aggregate the *visible* subset and the header switches from "All time" to "N of M", because three
  all-time numbers sitting above a filtered list would describe sessions that aren't on screen.
  Deliberately no filter pills: a session has no single type to pill on, being whatever mix got logged.
  **Settings**: a modal with three-way appearance, export/import, and library counts.
  `theme-context.tsx`'s `Scheme | null` override plus `toggle()` became a `ThemePreference`
  (`light | dark | system`) — the old toggle could never get back to following the OS, because "follow"
  and "currently light" were indistinguishable to it. Storing intent rather than outcome is what makes
  the third option expressible. (It was in-memory at the time; it now persists via `preferences.json`.)
- ✅ **No ES2023 change-array-by-copy methods (`toSorted`, `toReversed`, `toSpliced`, `with`) until
  Hermes support is verified on a device.** This is the one thing standing between the five
  `unicorn/no-array-sort` / `no-array-reverse` warnings and a clean lint run, so it will come up again.
  All five sites already sort or reverse a **copy** (`[...weeks].sort(…)`); oxlint only recognises that
  for an array declared in the same scope, so it flags correct code. `toSorted` would satisfy it — but
  it's a runtime builtin, this app ran on Hermes 0.17 (RN 0.86) when this was decided, and nothing checked into the repo
  says whether that build ships it: `hermesc` compiles rather than runs, no RN or Expo package calls
  these methods, and the web build proves nothing because it's V8. Swapping a proven idiom for one
  whose failure mode is *device-only* isn't worth silencing a linter, so each site carries an
  `oxlint-disable-next-line` naming the reason instead. Revisit by running one on a device or an
  emulator, not by recalling a Hermes changelog.
- ✅ **The seed library is curated starter content, and three domain rules constrain what it may
  contain.** It ships two programs and four workouts a new user can press start on, rather than the
  format demo it used to be. The content itself is `content/seed/library.yaml`, whose header
  comment repeats the three domain rules any *edit* to it has to respect, all three of which the old
  seed broke:

  - **`programs[0]` is the default.** `activeProgram` (`selectors.ts`) falls back to the first library
    program when no session has been run yet, and there is no starter-program picker — so the
    no-equipment program stays first, and the dumbbell one is browse-only until explicitly started.
  - **Weeks run in the order they are written**, so reordering a block in this file reorders someone's
    week. (Until the `day` ordering fix below, they instead sorted by `day.localeCompare` within a week
    number, which is why the seeded labels are `Day 1`/`Day 2`/`Day 3` — that constraint is retired and
    the labels are now free text, but reordering the entries themselves still matters.)
  - **Weeks resolve sparsely and overrides don't carry forward.** Weeks 1/3/6 make "next up" skip 2, 4
    and 5 entirely, so a seeded program enumerates every week and repeats an override in each later
    week it should still apply to.

  Two content rules, deliberate rather than incidental: exercise `notes` describe **the app's own
  progression model only** — never form cues, injury or diet, so the app keeps describing its data
  model rather than prescribing training — and the seed was also the web build's entire library (until
  web ended in M6) and is the reseed target for a corrupt `exercises.yaml`, so it has to stay small
  enough to be a reasonable thing to reset to.

  **The seed ships per-language, as one English structure plus a string table** (`seed/<lang>.json`)
  — reversing an earlier English-only call, whose reasoning was that a locale-picked seed doubles every
  future content edit. That cost is real and this shape is the answer to it, so the rule an edit has to
  respect is: **structure changes once, and every language owes it a string.** `ShippedLibrariesTest`
  fails the language that didn't get one, in both directions (a missing translation and a stale key
  pointing at content that was renamed away), and runs every structural invariant above against every
  language, because a translated seed is a real library a real first launch lands on. Two constraints
  behind that shape, neither obvious from the files:

  - **Seed strings must never live in `en.json`/`pt.json`.** The seed is written to `exercises.yaml`
    and becomes the user's own data at that moment. Locale-bundle strings re-render on every language
    change, which would rename exercises the user has since edited and logged against — the exact thing
    the never-translate-user-data rule exists to prevent. Read once at seed time, then frozen.
  - **The pick is shared with the corrupt-file reseed**, so a library corrupted after the user switched
    device language comes back in the new one. Accepted rather than overlooked: the content is being
    regenerated from scratch anyway, and the alternative is reseeding into a language the user is no
    longer reading.
- ✅ **New shipped content goes in a bundled pack, not in the seed — the seed cannot reach an install
  that already exists.** The seed is written on the one launch that finds no `exercises.yaml` (by
  native's `prepareLibrary` since the library flip, #245; by RN's `loadLibrary` before it), so
  everything added to the seed is visible only to people who have not installed the app yet. That is
  the whole argument, and it is structural rather than a preference: the population most likely to
  want more content is precisely the one the seed cannot serve. The second argument is the entry
  above — the seed is the reseed target for a corrupt file (and was the web build's entire library
  until M6),
  so every exercise added to it enlarges what a recovery hands back.

  **One exception, which is a type showcase.** The seed holds one exercise of each type (one `amrap`,
  one `emom`, one `cardio`), so a new user sees every type the app runs. A new type therefore adds its
  showcase to the seed, and also a pack exercise, so that existing installs can import one. `for_time`
  was the first (map #644): the seed's `for-time-bodyweight` and `kettlebell-basics`' `kb-for-time`.

  So `content/packs/` holds curated libraries the app ships **without seeding**, listed on
  the import screen and merged in on a tap. `packs.json`'s order is display order and nothing else:
  unlike the seed's first program, no pack is anybody's default, since a pack only exists once
  somebody has chosen it. Three today: a low-impact one (chair and wall support,
  nothing on the floor), a barbell one, and a kettlebell one. Four rules any new pack has to respect:

  - **Every id carries the pack's prefix**, declared on the pack as `idPrefix` rather than inferred
    from the content — inferring it would make the test agree with a typo. `mergeLibraries` replaces
    whole objects by id, so an unprefixed `squat` silently overwrites one somebody has been logging
    against for months. This is the same promise `site/examples/*.yaml` makes, and
    `ContentPacksTest` holds it in both directions: prefixed, and colliding with nothing in the seed
    or in another pack.
  - **A pack ships its own rest exercise.** Referencing the seed's `rest` looks like sensible reuse
    and is a defect: a merge validates references against the *merged* library, so the pack would be
    refused outright for anyone who had deleted or renamed it.
  - **The pack goes through the ordinary import path**, not a shortcut. `reviewLibrary` is the single
    entry point and a YAML file is parsed into it — so there is no second path that could accept
    something the file path would refuse, and a pack gets the same preview, diff and confirmation.
  - **Strings are picked at merge time and then frozen**, exactly as the seed's are, and for the same
    reason: what lands is the user's data from that instant. The pack's *row on the import screen* is
    the opposite case and does live in `en.json`/`pt.json`/`ja.json` under `import.packs.<id>` — that
    text is never written anywhere, so it is free to follow the UI language.

  The table shape and `localizeLibrary` are one implementation (`:shared`'s `LibraryTranslation.kt`)
  shared by the seed and the packs rather than copied, because the field a second implementation
  would get wrong is `restDay`: "translatable" versus "structural" there is the difference between a
  day off and a training day.

  **What was rejected:** growing the seed (reaches nobody who has the app, and enlarges the reseed);
  and fetching packs from the site over the network, which is the obvious way to ship content without
  an app update and is refused by the zero-data-collected declaration — see the tip-jar entry. Packs
  are in the bundle, so a pack costs an app update and costs nothing at runtime.
- ✅ **The app authors format, never training intent — it owns nothing the user could call theirs.**
  Settled while scoping the AI-authoring work, where the open question was whether shipping a prompt
  template would make Kettle the owner of the advice that template produces. It doesn't, provided the
  template carries **format only**: the schema, the user's own ids/names/types, and the importer's own
  error text. What it must never carry is intent — goals, set/rep prescriptions, progression schemes,
  exercise selection, or anything about the user's body. Ask of any string the app emits toward an
  assistant: if the generated program turns out badly, does this sentence make that Kettle's fault?

  This is the same line the seed library's `notes` rule is drawn to stay behind, and it doesn't
  disturb it: seeded content is editable starter data under that rule, not advice the app stands
  behind. The worked example already in the tree is import's repair prompt — "fix the YAML and send
  back the corrected file", not a word about training. The reason it's a constraint rather than a
  preference is that data ownership is the entire pitch: an app with no backend and no account has
  nothing to stand behind a training claim with, and the moment it ships one, the contents of the
  user's library stop being solely theirs.

- ✅ **The brief goes out through the OS share sheet, and never through a URL to a named assistant.**
  Recorded because the URL version is the obvious idea, is proposed roughly every time this screen
  comes up, and is refused on two independent grounds — either of which alone settles it.

  **It doesn't fit.** `buildAssistantBrief` measures **~16.3 KB** against the seed library alone
  (14.7 KB of that is `z.toJSONSchema(rawLibrarySchema)`) and grows with the user's own ids. No
  `?q=`-style deep link survives that at any length limit worth targeting, so the feature would ship
  truncated — which for a schema means silently wrong YAML coming back.

  **And it would be Kettle transmitting.** A share sheet is the OS listing apps that accept text and
  the user picking one; a prefilled URL is *this app* constructing a request carrying the user's
  exercise and workout names to a third party it chose. That is the line the zero-data-collected
  declaration draws (see the tip-jar entry), and it is also why no vendor is named anywhere in the
  UI. The hard constraint in [`open-work.md`](open-work.md) — the app must never call a model — is
  untouched by either: nothing here contacts anything.

  Text rather than a file, unlike `storage/export.ts`, which shares by URI because a library *is* a
  file. This is a prompt: a chat target takes text into its compose box, and mostly ignores an
  attached `.md`. The clipboard button stays beside it as the fallback, because a share target is
  free to truncate 16 KB and some do.

- ✅ **Fixed: `exportLibrary`/`exportSession` threw past their own `.catch()`.** Resolving `.uri`
  constructs an `expo-file-system` `File`, which had no web implementation (web ended in M6) and threw
  *synchronously* —
  before `share()`'s async body is entered — so the throw escaped the returned promise and every
  caller's `.catch()` missed it, surfacing as an unhandled error. Both are now `async`, which turns it
  into a rejection those existing handlers catch. Fixes the crash on Library's export and the same
  latent hole in History's.

- ✅ **What counts as a personal record, and why the nudge is a rest-day nudge.** Both halves of the
  celebrate-progress work are judgment calls that the code can't explain on its own, and both are the
  kind of thing that gets re-proposed by whoever reads the selector next.

  - **A tie is not a record, and a first-ever entry is not a record.** `sessionRecords` compares
    strictly greater against a *prior* value, so an exercise with no history produces nothing. The
    alternative — celebrating the first entry — was rejected because it makes every exercise in a new
    user's first week a PR, and a badge that fires on everything is read as decoration by session
    three. The cost is real and accepted: the genuine first-ever lift of something is silent.
  - **Five entry types compete, three deliberately don't.** `reps` (on load, or on reps when the sets
    carry no `weightKg` at all), `timed_hold`, `amrap`, `for_time` and `loaded_distance` (on distance,
    then load, then time: one lane by convention, so the route problem below doesn't arise). `hiit` rounds and `emom` minutes are both
    bounded by the exercise's own config, so "more than last time" there reports that the user edited
    the workout — a record that fires when you change a number is worse than none. `cardio` genuinely
    has records and is out only until distance and duration have comparability rules of their own
    (same distance across different routes is not the same comparison), so this one is a scope cut
    rather than a refusal.
  - **The estimated 1RM is Epley, is named on screen, and is never stored.** An unattributed 1RM is a
    number people argue with — Epley, Brzycki and Lombardi disagree visibly on the same set — so the
    formula's name ships with it, but as a single note under the record list rather than in
    parentheses after each value. Inline it competed with the number for attention while telling a
    lifter who has just finished a workout nothing they wanted at that moment; the attribution only
    matters to someone who has already decided to question the figure, and that person reads the
    note. It is recomputed from the log every time it is shown, so
    changing the formula later can never leave the app disagreeing with its own history. It also
    declines to answer above 12 reps, where Epley diverges far enough that the estimate is worse than
    none.
  - **The reminder fires relative to the last session, not on a clock.** One local notification, a
    couple of days past the most recent session, replaced every time a session is logged — so someone
    training regularly never receives it. A repeating `DAILY` trigger was the obvious alternative and
    was rejected: it fires whether or not you trained, which is the nagging an app whose pitch is
    "it doesn't bother anyone" cannot ship. It is off by default and stays off until asked for, and
    it is a *local* notification — nothing about it may grow a transport without breaking the
    zero-data Play declaration.

- ✅ **"Last time" on the set row: what adopt writes, and what the snapshot is actually for.** Three
  constraints that outlive the commit, in rising order of how easily they get undone.

  - **The adopt control writes the library's *base* `target_weight`, and is invisible under a program
    week that overrides it.** `resolveWorkoutForWeek` hands the runner exercises with the week's
    overrides already applied, so a week carrying `target_weight` wins over anything written to the
    base exercise — the adopt takes effect in the session and then appears to do nothing next week.
    Accepted rather than solved: the published example program overrides `sets`, not `target_weight`,
    and the alternative is writing into the program's `overrides`, which are partial *raw* snake_case
    patches (see the note in `AGENTS.md`) — a much larger change for a corner. If a program that
    periodises load by week ever ships, this is the thing to revisit.
  - **Adopt writes the library on log, not on tap, and Try is hidden where a program sets the load
    (#410).** A tap on last time or "Try" sets the set's load at once; the library takes it only when
    that set is logged with that load (Log set, or ending the session on it). The pick is held by the
    engine in memory, outside the snapshot (`RunnerState.pickedLoadKg`, emitted as
    `RunnerEffect.AdoptLoad`), so a kill between tap and log leaves the library as it was and the
    snapshot needn't change; Undo after the log takes the set back
    but not the target. Try is hidden for an exercise whose load this program week sets (the plan's
    `loadsSetByProgram`), which is the first bullet's corner seen from the other side: suggesting a
    load the week would override next time would be the same "appears to do nothing".
  - **A set opens on last time's reps, capped at the top of the range, and starts over when the load
    goes up.** This replaced "reps re-seed from the target on every set", whose worry was that
    pinning last week's reps would fight double progression. Capping them at `target_reps_max`
    answers most of that, and the rest is the reset. The cap was first a clamp to both ends of the
    range. #714 dropped the floor: a set below the range now opens on what it did, because the rep
    half of double progression aims it at one more rep (`repProgression`), and a counter raised to
    the bottom of the range would open above that aim and log reps nobody did if Log set was tapped
    as it stood. Circuit members lose the floor too, though they get no aim: the same reasoning, log
    only what was done. A fixed target still opens on itself. The reset: a set whose opening load
    reads heavier than last time's for that set (in the user's units, or a pound typed on the pad
    reads heavier than itself) opens at the bottom of the range, and Try drops the reps there as it
    sets the load. The aim doesn't read today's load, so a set below the range that opens heavier
    shows the bottom of the range on its counter under a lower aim; accepted, since the reset is the
    stronger signal and the aim is only a line. "Last time" is the same set number of the newest
    finished session (`previousSetFor`), never today's earlier sets, so one bad set can't pull the
    rest down. Load opens on today's carry, then a program week's
    `target_weight`, then `max(last time, target)`. Two corners are accepted rather than solved: a
    lowered target is floored by last time's load, so a deload is dialled down by hand (the log
    doesn't say what the target was last session); and today's carry is per member while last time
    reads an exercise's first entry, so the same exercise in two blocks seeds both from the first.
    The engine gets the log through `RunnerContext`, not the snapshot: a set already seeded is saved
    with it, and recovery re-reads the log, which can't hold the running session.
  - **The snapshot is for the subscription, not for correctness — and the test can only see one of
    those.** The runner reads the session log once at session start via `getState()`. Two separate
    things defend "last time" against reporting the set you finished two minutes ago: this snapshot,
    and `previousSetFor` skipping sessions with no `ended_at`. Mutation testing settled which is
    load-bearing, and the answer was not the expected one — reintroducing a live store read leaves
    every test green, because the in-flight session is unfinished and gets skipped either way. Only
    removing *both* fails. What the snapshot uniquely buys is not subscribing to a store that is
    rewritten on every logged set, which would re-render the whole session screen mid-workout; no
    assertion in the suite can observe that, so it is recorded here instead.

- ✅ **The step list is mutable now, and there is one rule every future mutation inherits.** Add/drop
  set promoted `steps` from a `useMemo` to state in the session runner. Three things came out of it
  that the next mutation (swap-exercise) has to honour.

  - **Any edit to `steps` must clear `lastCommitRef`.** `lastCommit.resultingIndex` is an *index into
    the array*, and `goPrev()` consumes it to undo exactly one level. Mutate the array without
    clearing it and the next Prev undoes a commit that now belongs to a different step — verified, not
    theorised: removing the clear makes a logged set vanish from the session file entirely when the
    user presses Prev after adding a set. That is data loss triggered by a navigation control, which
    is why the clear lives in one `mutateSteps` wrapper that both operations go through rather than in
    each of them.
  - **Drop takes the member's last set, never the one in progress, and the floor is what has already
    been logged.** The issue sketched `dropSet(stepIndex)`; an indexed drop overlaps with what Prev
    and skip already do, and it can reach a set that has reached the session file. A −/+ pair that
    changes "Set 2 of 4" to "of 3" is both the safer operation and the one that matches how a lifter
    describes it.
  - **Circuits are excluded, and that is structural rather than pending.** A circuit member's
    `setIndex`/`setTotal` is its position in the block's *rounds*, and its steps are interleaved with
    the other members' rather than contiguous — so "one more set" there means "one more round of the
    whole block", a different operation on a different object. The runner tests the block kind, which
    is the honest question; nothing in a `RunnerStep` alone can answer it, and adding a flag to the
    step model to fake it would have encoded the wrong idea.

  One smaller thing worth knowing, since it changes an existing behaviour without looking like it:
  `steps` no longer rebuilds when the library changes mid-session. It used to, because `session.tsx`
  subscribes to the library store and hands the runner a fresh `exercises` array on every write —
  including the set row's own adopt write-back. That was harmless while the list was derived, and is
  exactly what must not happen once the list can be edited.

  **Swap-exercise, the second half, turns on one line: every swap issues a member key nothing has ever
  used** (`` `${memberKey}~swap${n}` ``). That is the whole of invariants 1 and 2 from the issue, and
  it is worth stating why rather than leaving it to look like hygiene. `memberSetsRef`,
  `memberHiitRoundsRef`, `memberEmomMinutesRef` and `entryIndexRef` are all keyed by `memberKey`, so
  reusing the original makes the substitute's sets grow the *replaced* exercise's session entry —
  verified by doing it: one pull-up set and one dip set collapse into a single entry labelled `dips`,
  which is a lie about what the user lifted, written to a file the product's whole pitch is that they
  own. A fresh key leaves the original entry holding exactly the sets done under it, and the
  substitute's first `persistMember` appends a new entry at the end, which is the only thing
  `entryIndexRef`'s append-only assumption requires.

  Two product decisions came with it. **A set-based substitute gets the remaining set count, not its
  own** — three sets left means three sets of the new exercise, because this is a substitution inside
  the workout rather than a rewrite of it; its reps, load, hold and rest targets still come from its
  own config, which is what makes it a different exercise. And **the picker offers any exercise**,
  same type first. It first offered the same type only, which made "the remaining count" coherent
  everywhere and kept the runner screen from changing kind mid-set — and meant a taken rack couldn't
  become a run, which is the swap people actually reach for. So the count rule is per type instead:
  reps and timed holds both count sets and carry the remaining count across; HIIT, EMOM, AMRAP, cardio
  and interval work have rounds or minutes rather than sets and run their own configured shape in
  full. Swapping is still offered only *from* a reps or hold step — "the rest of this exercise"
  mid-round is a separate question nobody has answered — and still never inside a circuit.

- ✅ **An ad-hoc session runs out of steps on purpose, and parks instead of ending.** A session with no
  pre-built workout has an empty step list at the start and again after every exercise finishes. The
  runner treats that as "waiting for the next decision", not as "done": `advance()` parks `stepIndex`
  one past the end and the screen offers Add exercise / Finish there, with `finishSession` the only
  thing that ends it.

  Parking *one past the end* rather than clamping to the last step is what makes adding free — the
  appended steps land at exactly the index the runner already points to, so no separate "jump to the
  new exercise" path exists to get wrong. The alternative, completing when the list empties, would
  have meant deciding the whole session up front, which is the thing ad-hoc exists to avoid.

  Two smaller notes worth keeping:

  - **Adding queues behind the current work rather than jumping to it.** Obvious in hindsight, and the
    first draft of the test assumed otherwise. Adding mid-exercise is a way to plan the next thing
    while resting, not a way to abandon the set you are on.
  - **The display layer needed no changes at all**, which is worth recording because the issue asked
    for an audit of it. `workoutNameFor` already returned null for a workout-less session and
    `formatSessionName` already rendered the translated stand-in — both landed with the "ad-hoc" naming
    work that predated this feature. History, Recent and `historyStats` were correct before this PR
    touched anything; the tests added for them pin behaviour rather than introduce it.

- ✅ **The runner's per-step reset keys on *which* step it is, not on where it sits — and it took two
  shipped bugs to learn that.** `resetForStepIndex` compared `stepIndex` alone, which was sufficient
  for exactly as long as the step list was immutable. Both of the mutations that followed break it by
  changing the step *under* a stable index:

  - **Swap** replaces the step at the current index, so the substitute inherited the replaced
    exercise's seeded reps and load — a dumbbell press starting at the bench press's 20 kg.
  - **Add-exercise** in an ad-hoc session lands the appended step on the index the runner parked at, so
    the first set inherited the parked state's zero and logged **0 reps**.

  Neither was caught by a test, because the tests that would have caught them were written against the
  same assumption as the code. What caught the second was driving a real session in the browser and
  reading the History entry — `Push-ups 0 · 8 · 8 reps` — which is the exact reason `AGENTS.md` says to
  verify this file by running it rather than by reasoning about it. The first only surfaced because
  fixing the second made it obvious the same hole existed one feature earlier.

  The key is now `stepIndex : memberKey : kind : setIndex`. Stopping at set number rather than using
  the step object's identity is deliberate: add-set and drop-set rebuild the array, so an
  identity-based key would snap a rep count the user had just dialled in back to the target for the
  crime of asking for one more set. There is a test for that direction too.

- ✅ **Doing an exercise out of order is a move up, not a jump (#629).** Tapping a stop ahead on Coming
  up moves that stop's steps to the step on screen, and everything from there on follows in its order.
  Rejected: **moving `stepIndex` forward to the stop** and keeping a record of what it passed over.
  Every part of the runner reads "done" as "before `stepIndex`" — Coming up's ticks, the progress
  count, `advance()`'s next step, Back's one-level undo — so a jump needs a second notion of done, held
  apart from position, in all of them, which is the timer-reliability surface the product plan calls
  make-or-break. The move keeps the one notion and costs one step-list edit.

  What follows from it, so it isn't re-litigated: the step on screen goes back unlogged and starts
  over; a rest between sets travels with the sets it leads into; a circuit moves whole and nothing
  moves while you're in one, since that would split a round; the order lives in the runner's state
  and never reaches the library. The move is the one step edit that **keeps** the undo record, because
  it touches nothing before the step on screen, where `LastCommit.resultingIndex` points. And the rule
  for what can be moved is `comingUpTimeline`'s alone (`TimelineStop.moveUp`), which the engine
  re-checks, so the sheet and the engine can't disagree about what a tap may do.

- ✅ **"Nothing is overwritten" is out of the published copy; "nothing is uploaded" stays.** Both
  claims sat together in the Play full description and on the landing page. The second is the one
  carrying the privacy weight and is a hard guarantee of the architecture. The first was a storage
  detail — it mostly promised the app doesn't rewrite your history behind your back — and it is the
  claim that blocks editing a mis-logged set (#56), because an edit path either breaks it or requires
  it reworded.

  Settled here rather than there because repositioning the pitch rewrites the very block it lives in,
  and writing that sentence twice to unwrite it later is waste. Dropping it costs nothing today: every
  remaining claim is still true, the log is still append-only in fact, and #56 is now free to add an
  edit path without reopening published copy. If the log ever *does* gain an edit, nothing needs
  saying — the promise was never made.

  The corollary for whoever does #56: the product decision is made, so what is left there is the
  storage question (correct-in-place versus append-a-correction), which is a smaller and more
  technical choice than the issue currently frames it as.

- ✅ **A logged set is corrected in place, and the log stopped being append-only in fact.** The
  storage question the entry above handed to #56, answered. A correction rewrites the entry where it
  sits (`replaceSessionEntry`, already the runner's own write path for every set it logs) rather than
  appending a correction record and rendering the resolved value.

  Append-a-correction is the more faithful design if the append-only property is worth preserving,
  and it isn't: no published claim rests on it any more, and buying it back would change the session
  file format — which triggers the whole "Changing the YAML format" gate in `AGENTS.md`, three
  hand-maintained mirrors plus `site/format.html`, in service of a promise nobody is owed. Every
  reader of a session file would also need to learn to resolve corrections before it could read one.

  So the phrase "the log is still append-only in fact" in the entry above **stopped being true here**,
  and the word came out of `AGENTS.md`, `docs/product-plan.md`, `site/privacy.html` and
  `site/format.html`. The privacy page now says what is actually guaranteed — the log is local, and
  you can correct or delete what is in it. `product-plan.md`'s one-file-per-session note keeps its
  "append-only-log benefits" wording, because those are properties of the *directory* (crash safety,
  no partial-write corruption of history) and one session's file being rewritten doesn't touch them.

- ✅ **An in-flight session refuses to be edited, and that is a constraint on anything else that ever
  writes to history.** The runner holds the session it is writing to in a ref and writes through that
  copy; the same session is also in the store's `sessions`, because `startSession` puts it there. So
  any second writer that edits it from outside leaves the runner holding a copy without the edit, and
  the runner's next `logEntry` spreads that stale copy back over the file. The correction disappears
  one set later, with nothing said and nothing logged.

  The editor therefore refuses a session with no `ended_at`, and History hides the Edit affordance on
  one. Since the sessions flip (#240) the editor is native and RN's edit path is gone; the refusal is
  `sessionEditing`'s `Running` case in `:shared`'s `SessionEditing.kt`, and it still matters, because
  the RN runner is still the in-flight session's writer. The editor reads the session by **id** from
  the log rather than being handed one, for the reason RN's store actions did: a screen handed a
  session could hold it past the next write, which is the same bug in a different shape.
  `exerciseHistory` and `previousSetFor` already skip unfinished sessions on the read side; this is
  the same line drawn on the write side.

  A smaller trap, pinned by `SessionEntryFormTest` and `SessionEditorScreenTest`: entry indices are
  into `session.entries` and **not** into what History renders, which filters `rest` entries out. An
  editor built from the view sends corrections to whatever sits at that offset. (RN also had to apply
  removals back to front; native writes the edited session whole, once, so that one went with it.)

- ✅ **The native runner keeps a private state file, and a session killed under it is Finished, not
  left unfinished.** (Native M6, settled on #295, landed in #307.) The session file can't rebuild a
  running session: it has no step index, circuit position, pause state or per-set timestamps, zero
  sets are never written, and swaps and ad-hoc additions leave no trace in it. So the runner's service
  also writes its snapshot as versioned JSON, one file per session under app-private, no-backup
  storage (`runner/<session id>.json`), and deletes it when the session ends. Two decisions follow
  from it, and both outlive any one commit:

  - **The state file is outside the migration plan's "Not doing" rule** on file layout and format.
    That rule protects files the user owns: the library and the log they export, share and back up.
    The state file is the app's own disposable working state, never exported or backed up, and gone
    once its session ends. A future file of the same kind gets the same answer; a file the user could
    reach does not.
  - **After a kill, the launch asks Resume or Finish, and Finish *finishes*.** It stamps `ended_at`
    with the snapshot's last write (or, when the snapshot is unreadable, the session file's mtime) and
    counts toward stats and records, rather than leaving an unfinished row in History. Keeping a
    declined snapshot around as `declined`, so #281 could later resume it exactly, was considered and
    rejected: it breaks the disposable boundary, and abandoned snapshots would pile up. Sessions the
    RN runner stranded have no snapshot, get no prompt and no sweep, and stay unfinished for #281.

- ✅ **iOS gets Compose Multiplatform, not SwiftUI.** (Native M8's UI, decided on #345 from the #344
  research, as M7's map required.) Both reuse `:shared` at the same cost, and about a quarter of
  `:app` is platform code neither reuses, so the choice is only about the screens. **SwiftUI was
  rejected because every later screen change would land twice**: for one maintainer that recurring
  cost outweighs everything CMP costs once (moving `R` to `Res`, retargeting the three generators,
  a KMP UI module, all landing on the shipping Android app first) and its iOS gaps (Dynamic Type
  scales linearly to a 1.8× cap; native text editing is experimental). Three things follow and
  shouldn't be re-litigated per screen:

  - **SwiftUI only as islands**, where Apple requires it or does it clearly better: any future Live
    Activity. The sheet was to be one, and #763's prototype turned that around: **iOS draws Kettle's own
    Compose sheet**, since Apple's needs a second composition per sheet and code to keep UIKit's
    presentations matching the back stack, and can't uncover a sheet under a page swiped away.
  - **Swift sees a thin hand-written Kotlin facade** over the default Obj-C export. SKIE and Swift
    export were both considered: SKIE because every Kotlin upgrade would wait on it, Swift export
    because it is alpha. Neither is needed for a facade this small.
  - **The toolchain is capped by CMP**: Kotlin and the Compose BOM go no newer than the latest stable
    CMP supports, from M7's unpin on, so M8 never starts with a downgrade.

- ✅ **A program's rest day clears itself by elapsed calendar days, and stores nothing.** A week with
  `rest_day: true` holds a place in the rotation but is never run, so — unlike every other slot —
  *nothing about it is ever logged*. That breaks the assumption the whole scheduler rests on:
  `nextWeekAfter` derives "what's next" purely from the most recent tracked session, so a rest slot
  would pin Today's card to itself forever. The rule that unpins it, with `R` consecutive rest slots
  after the last session, is `restsServed = max(0, daysSince(lastSession) - 1)`; the card shows rest
  slot `restsServed + 1` until `restsServed` reaches `R`. Train Monday and Tuesday is the rest day,
  Wednesday is the next workout.

  **Rejected: a persisted "rest day done" flag.** It never guesses, which is its whole appeal — but
  web couldn't persist anything at all, so it would have behaved differently there for no reason a
  user could see (web ended in M6, #298, so only the next reason still holds), and anyone who never
  taps the button stays stuck on the rest card. **Rejected: skipping rest slots entirely** and showing them as a footnote on the
  workout card. It cannot get stuck, and it is why the feature would have been pointless: the app
  would never actually say today is a rest day. What replaces both is the card's "train anyway" link,
  so the arithmetic being wrong for someone costs them one tap rather than blocking them.

  Two consequences that shape anything built on top of this. **A program's rest slots have to equal
  the real days off** — three sessions written as three entries roll into the next week the morning
  after the last one — which is why both seeded programs and all four published examples now write
  seven slots per week. And **`ProgramPlaces`' constructor takes `now`**, as RN's `nextUpView` took a
  `now: Date`, the first selector to do so: the rule is calendar arithmetic, and the caller owning the
  clock is what makes it testable without faking a system clock. `nextWeekAfter` deliberately stayed clock-free and still returns the literal
  next slot, rest included.

  The type change is the load-bearing part of the rest. `ProgramWeek` became a **union** rather than
  growing an optional flag, so every `week.workoutId` read had to be guarded before it compiled —
  which is how the `merge.ts` reference check was found. That check refuses any week whose workout
  doesn't exist, and a rest week has no workout to find, so without a guard **every rest day in an
  imported file fails as a dangling reference**. It has its own regression test, verified by
  reintroducing the bug.

- ✅ **Every search field goes through `domain/search.ts`, and its behaviour is a conformance suite.**
  A new search box uses `rankByName`, or `filterByName` when its order means something, as
  History's timeline does. It never gets its own `includes`. Search is pinned in
  `conformance/search.yaml` so the native port finds the same workouts the TS app does.
  **Rejected, so they aren't re-proposed:**
  - Fuse.js and similar libraries. They're allowed (nothing leaves the device), but their scoring
    doesn't suit pt accents or Japanese, and they don't port line for line.
  - Subsequence or initials matching ("bss" → Bulgarian Split Squat), which matches too much in
    short lists.
  - Searching anything but the name, which is a separate feature with its own questions.
  - Highlighting the matched text.
  - A setting to turn fuzzy matching off.

- ✅ **While two UIs exist, a value both need lives in one data file that both read; behaviour is
  ported and held by the conformance corpus.** (Native migration, settled on #147.) The split, and
  what falls on each side:
  - **Values go in data files.** Translations are the locale bundles (`locales/*.json`, read
    by `:strings`). Colors, spacing, the type scale and its fonts' names are `theme.json`
    (read by `:theme`), and `theme-notes.md` beside it keeps the notes JSON can't. Native generates
    its code from them on every build into a build directory, so nothing generated is committed and
    nothing can go stale. The Swift app in M8 reads the same files, not a Kotlin copy.
  - **Behaviour isn't data.** Parser rules, ceilings like `MAX_SETS`, unit steps and search
    thresholds are ported as code, and `conformance/` is what holds the two sides together. The
    loader's limits that the corpus can't express hold the same way through `YamlTest`, which
    asserts against values measured from js-yaml (nesting depth, for example).
  - **Comments stay beside the data**, because JSON has none: `theme-notes.md` (a TS wrapper until
    #353) keeps the contrast notes, and `GeneratedThemeTest` recomputes the ratios they record from
    the generated colors, so the
    numbers can't drift away from the values even though they no longer sit beside them.
  - **The seed library and content packs** are the second instance (#224): library YAML plus a
    translation JSON per language in `content/`, with `localizeLibrary` ported as behaviour.
    Unlike `theme.json`, their comments live in the data: YAML has them, so the authoring rules sit
    beside the content they constrain rather than in a notes file.
  - **The exercise drawings** are the third (#225, #228): one SVG per drawing in `content/art/`
    and an id → drawing map in `art.json`. RN draws the markup with `SvgXml`; `:art` generates
    VectorDrawables from it, accepting only `path`, `circle` and `g` with
    `translate`/`rotate`/`scale` under a single `currentColor` stroke, and failing the build on
    anything else or on a map and directory that disagree. The subset is the point: an editor's
    export needs cleaning up before it lands, rather than a converter guessing at a gradient or a
    `<use>`. Rejected: a runtime SVG library (AndroidSVG, coil-svg), which is a dependency and an
    asset read where a generated drawable is neither. The notes stay in the data, as XML comments and
    the directory's README.
  - **The fonts** are the fourth (#264). `theme.json`'s `Fonts` names each role's face by its Google
    Fonts name (`SpaceGrotesk_600SemiBold`), and `:theme` copies those faces out of
    `native/android/theme/fonts` into `:ui`'s generated `composeResources/font` (`:app`'s `res/font`
    until #594), and emits the families that read them through `Res`. **The TTFs
    are committed there, with each family's OFL `LICENSE_FONT`** (#357). Until M7 they were read out
    of `node_modules/@expo-google-fonts`, since the native build needed a JS install for the RN AAR
    anyway; with RN gone the native build reads nothing a JS install provides, and a font package
    kept in `package.json` only for Gradle to reach into would be the one thing that broke that.
    Only the faces `Fonts` names are committed, not the families. A face added to `theme.json` means
    adding its file, and `:theme` fails the build naming the missing path until it's there.
  - One hand-kept list remains where a data file can't reach, on purpose: `LocalePreviews` names
    each language, because a `@Preview` locale has to be a compile-time constant.
  - **What was `app.json`'s is `native/android`'s** (#148, then #357). Until M7 the build read the
    package, version, name and brand colours from `app.json`, and a change to its icons, permissions
    or plugins was copied into the shell by hand. With `app.json` gone each has one home: the version
    in `native/android/gradle.properties` (`kettle.versionCode` / `kettle.versionName`, which
    `/bump` moves), the package and the launcher label as literals in `app/build.gradle.kts`, the
    splash and notification colours in `res/values/colors.xml`, and the launcher, splash and
    notification images (prebuild's resized output once, kept byte for byte) and the manifest as
    `app/src`'s own, edited in place. The iOS half of `app.json` is facts in `docs/ios-plan.md`
    for M8 to start from.

  **Rejected, so they aren't re-proposed:**
  - Parsing `theme.ts` from Kotlin, which was #147's first draft. It meant a parser for the subset of
    TypeScript the file happened to use. An ordinary TS edit (`satisfies`, a computed value, a
    spread) would have broken the Android build with a parse error, and Swift would have needed a
    second parser.
  - `"$comment"` keys in the JSON to keep the notes beside the values. Every reader would have to
    know to skip them, and the test already holds what the notes claim.

- ✅ **The TS domain is retired, not kept as a second implementation, and the corpus is the format's
  authority.** (Decided on #346, and carried out in the PRs it lists; #348 handed the goldens to Kotlin.)
  After M7 nothing ships the TS: the app is `:shared` plus Compose, and iOS reuses `:shared` through
  Kotlin Multiplatform rather than a third parser. What it was still for, and what replaces each:

  - **Retired rather than frozen.** Keeping it as a reference implementation would double the cost of
    every format change, both parsers moved and the corpus diffed between them, to protect a copy
    nothing runs. Git history keeps it for anyone who wants to read how a rule was first written.
  - **The corpus is the authority, not a spec document.** `conformance/`'s inputs plus Kotlin's
    goldens say what a file means; prose (the README's rules, `site/format.html`) explains them and
    loses to them. Kotlin took the corpus over unchanged, so nothing TS pinned was lost, and a golden
    diff is a change to what users' files mean, reviewed as one.
  - **`library-schema.json` is hand-maintained** (#349; zod generated it until then), the format
    statement the assistant brief carries, held to the corpus by `:shared`'s `LibrarySchemaFileTest`.
    The rules it doesn't state are listed there, each with its reason. A declarative Kotlin schema
    with a JSON Schema emitter was costed and **deferred**: it means rewriting `SchemaReader` and the
    `*Schema.kt` readers as data, plus an interpreter for zod 4's fatal and non-fatal rules, to
    generate one file that changes when the format does. **Publishing a Kotlin zod-alike library was
    refused**: Kettle would own a general-purpose validation library to serve one schema.
  - **Node survives only for oxfmt** (#353), which formats `site/` and the JSON nothing else owns.
    The guards jest ran moved to JVM tests (`:strings`, `:app`, `:repo-checks`) rather than keeping
    a Node test runner for them.

- **Device checks of the user journeys stay in-house scripts, not a test framework (#172).** The CUJ
  checks grow out of `scripts/route-check.sh`: adb, the debug receivers and a
  `uiautomator` dump, with no dependency. With one developer and no test devices, a script anyone can
  read top to bottom beats a framework's install, version pinning and telemetry. iOS gets a script of
  its own once it exists. That script is a different tool, not a port: iOS has no `uiautomator dump`
  equivalent outside the app, so reading the UI from outside goes through XCTest, in practice an
  XCUITest target run by `xcodebuild test` from the script.

  **Rejected, so they aren't re-proposed:**
  - **Maestro**, the strongest candidate. One YAML flow runs on Android and an iOS simulator, and it
    reads Compose, RN and system UI as one tree. Against it: Java 17+ and a ~330 MiB CLI per machine;
    the CLI sends analytics, an update check and crash reports from the dev machine by default (the
    first two have environment-variable opt-outs, the crash reporter doesn't); fast releases that need
    pinning; and **no physical iPhone**, so iOS background audio would stay a manual check anyway.
  - **Detox.** Gray-box: it needs the app's `Application` to be a React Native `ReactApplication`, which
    the shell isn't, and its synchronisation is RN-only, so it loses its point as screens go native.
  - **Espresso / Compose UI tests.** They can't reach the system picker (DocumentsUI), which import
    and the backup folder both go through. UI Automator can, but paired with XCUITest it's two suites
    in two languages, more than the script plus a later iOS script costs.

  **What the scripts have to work around**, from AOSP's `DumpCommand.java`: a dump reads only the
  active window unless passed the undocumented `--windows` (needed for the pickers and the share
  sheet), and it writes nothing unless the UI has been idle for a second within ten, so a screen that
  keeps animating can't be dumped at all. That second one let a failed dump read the previous step's
  file as a pass, until the dump file was deleted before each read. No dump shows an audio cue, so
  cues need a debug-only log line checked with `adb logcat`. An RN `testID` already reaches the dump
  as a resource-id (`:benchmark` waits on `home-screen`); a Compose `testTag` only does with
  `testTagsAsResourceId`, which the shell doesn't set yet. Stable ids are what would lift the English
  texts the checks match on today, and the same strings land in XCUITest's `identifier` on iOS.
- **The device scripts are bash, for macOS and Linux only.** Their `.ps1` twins for Windows were
  removed on 2026-11-29 by the maintainer's decision, since the Mac they're developed on has no
  PowerShell to run them and the twins drifted unverified (#569's `$null` check in `route-check.ps1`
  was one); don't re-add them.
- **Achievement takes no hue (#414, #485).** A record, a PR or a rise reads in ink, with ▲ or a badge,
  never in the accent or a third colour. Orange already means "the clock is running your work" in the
  runner (#418) and "act here" on buttons, and blue means rest; a gold or green for progress would
  make a fourth meaning to learn, and a ▼ in red would turn information into a failure.

- **Known equipment keys are append-only, and an item is stored as the user wrote it (#393).** The
  vocabulary in `content/equipment.json` is matched against users' files, which outlive any release:
  a key renamed or removed silently turns every file that spelled it into the user's own words, shown
  untranslated, and nothing fails when it happens. So a key, once shipped, is never renamed or
  removed. Get the name right before it ships (`strap` became `yoga_strap` in review for exactly this
  reason), and add a new key rather than repurposing an old one. Two constraints come with it:

  - **The file keeps the user's spelling.** `Dumbbell` stays `Dumbbell`; it is read as the known
    `dumbbell` by folding (trim, lowercase, spaces and hyphens as `_`) every time, never rewritten to
    the key. The file is the user's, and rewriting their words on the first save would be a diff they
    didn't make. It also keeps the parser free of the vocabulary, so adding a key changes what an
    item shows as, not what a file parses to.
  - **An item is one thing the exercise needs.** "A dumbbell or a kettlebell" is not an item, and
    neither is a list of both: an alternative goes in `notes`. A workout's equipment line (#394)
    combines its exercises' items, and an alternative listed there reads as needing both.
  - **Aliases stay possible because of this.** Since nothing is rewritten, a later alias
    (`dumbbells` read as `dumbbell`) is a change to the matching alone, with no file to migrate; don't
    "fix" the mixed singular and plural keys by canonicalising on save.
  - **The brief carries every key**, since the schema's `equipment` description lists them, so a key
    is held to `AssistantBriefWordsTest`'s training words too: that is why `goal` became `net`.

- **One switch quiets the whole runner: with sounds off, the step-end alert is silent too (#569).**
  #296 had the alert carry its cues channel's sound and vibration when sounds were off, so a step
  that ended with the screen off still announced itself; that rule was reversed on 2026-11-28. With
  #301 the same switch already stopped the runner's buzz, and an alert that still rang and vibrated
  left "sounds off" meaning "some sounds off". So `stepEndNotification` is posted silent always (with
  sounds on the service has played the cue), and still posted, for the lock screen and the watch.
  Don't re-add a per-alert sound or a separate vibration setting to win back the screen-off nudge:
  that is the cue's job, and the cue is what the switch turns off. The maintainer accepted that the
  heads-up banner goes with sounds off, as it already did with sounds on (`setSilent` mutes by group
  alert behaviour, which also stops the peek), and no second, silent channel is kept to preserve it:
  that channel would strand the settings users already have for the cues channel.

- ✅ **Phones stay portrait-locked; from 600dp the layout follows the window.** (Decided on the map
  #656; the plan is `docs/adaptive-layout-plan.md`.) From Android 16, at target SDK 37, the system
  ignores `screenOrientation`, `resizeableActivity` and aspect-ratio limits on any display at least
  600dp on its shortest side, with no opt-out left, so a portrait lock there is a request nobody
  honours. The manifest's `screenOrientation="portrait"` stays for phones, where it still holds, and
  everything that can be 600dp or wider is laid out for whatever window it gets. Layouts branch on
  the window's size class, never on "is this a tablet", which is why desktop windowing and iPad
  windowing need nothing of their own.

  **Rejected, so they aren't re-proposed:** letterboxing (the opt-out is gone), and a landscape phone
  layout (a phone is held upright at the gym, and the lock still works there).


---


---

## Migrated from the old workstream sections

The A–F workstream write-ups were deleted when this file was split out — they were completed-work
records, which `git log` carries. These entries were pulled out of them first, because each is a
constraint that outlived the work rather than a description of it.

- **`amrap`'s config is only `time_cap_sec`.** The product plan's "movements" sub-field is undefined
  in the spec and unused anywhere, so it was never modeled. Don't add it back without deciding what
  it means.
- **There is no `.version` marker file, deliberately.** `version: 1` already lives inside each YAML
  file, and a directory-level marker has no consumer until a real migration exists.
- **The session log is export-only.** Nothing imports a session back, which is why the assembled
  archive needs no parser and has none. A session round-trip is a new feature, not a gap.
- **Editing an exercise locks its type.** Changing the type of an existing exercise would orphan its
  config shape, so the editor keeps the id and the type and only the config is editable.
- **`goPrev()` is one level deep, and that was a scope call, not an oversight.** Full multi-step undo
  was judged out of scope; a second `goPrev()` without an intervening `advance()` just moves the step
  index.
- **`ReorderableList` items never leave their original React children order or keys during a drag** —
  only a `translateY` transform moves them, and `data` changes exactly once, on drop. This is what
  keeps an open `TextInput` inside a circuit block (rounds/rest/block-id) from losing focus or
  remounting while another item is dragged. Reordering the array live would look identical in a
  screenshot and break editing.
- **Auto-scrolling the `ScrollView` when a drag reaches the viewport edge is out of scope.** Block
  lists are short enough in practice; it's a contained follow-up if that ever stops being true.
- **`ReorderableList` measures rows with `measure()` on the UI thread, never `onLayout`.** Don't
  "simplify" it back. Accumulating `onLayout` into a shared array left that array empty on device
  while working in a browser, and with no geometry the hit test degenerates to "first position when
  dragging up, last when dragging down" — which is how the bug was reported, and it masked a separate
  arithmetic bug underneath. Why the layout event never landed is still unexplained; the fix routes
  around it rather than understanding it, so treat a recurrence elsewhere as plausible. `measure`
  requires `collapsable={false}` on the measured view, since Android flattens views it thinks draw
  nothing and returns null for those.
- **The drag handle's touch target is sized by `minWidth`/`minHeight`, not padding round the glyph.**
  It shipped at 14×30dp — about 2.5mm against a ~9mm fingertip — and missing it is indistinguishable
  from a drag refusing to start. `hitSlop` is not the alternative here: RNGH cannot expand a handler's
  area past the view's own bounds on Android.
- **The block drag deliberately outranks the scroll it sits in**, via the gesture-handler `ScrollView`
  plus `blocksExternalGesture`. Android's scroller claims any touch drifting past ~8dp and decides
  before the 150ms long-press elapses, so with `react-native`'s `ScrollView` most rows simply could
  not be picked up. A list handed the wrong `ScrollView` silently keeps that bug.

- ✅ **The package manager is pnpm, and Bun was measured and rejected.** Installs were the slowest
  part of the loop, so all three were benchmarked on the actual dependency tree, clean directory and
  warm cache each: **pnpm 30s, npm 137s, Bun 395s.** Bun was picked first on its general reputation
  for speed and turned out to be **~3x slower than the npm it was replacing** here — consistently,
  across cold, warm and clean-directory runs, with a correctly populated 590 MB cache and the default
  `hardlink` backend. The machine's Defender query fails with `0x800106ba`, so a third-party scanner
  is likely the multiplier, and it punishes file-copy-heavy installs worst. Recorded because the
  reputation is real on Linux CI and will suggest Bun again; on this Windows box the measurement is
  the answer. Bun is otherwise fine — the full suite passed under it before the switch.

  Three things about pnpm that are not obvious and each cost a debugging round. Since #353 none is
  live: oxfmt is the only package, installed in pnpm's default isolated layout, and
  `pnpm-workspace.yaml` is gone. They stay for the day a second package arrives.

  - **Settings live in `pnpm-workspace.yaml`, not `.npmrc`.** pnpm 10 began moving them and by 11 an
    `.npmrc` entry is read as an npm setting and ignored. `--node-linker=hoisted` on the command line
    is ignored too. Nothing errors — you just get the wrong layout and find out later.
  - **`nodeLinker: hoisted` was required, not a preference, and is kept until #353 without being
    required.** Metro and Gradle autolinking both walked a flat tree; both left with React Native at
    M7 (#357), and the layout stayed rather than churn the lockfile for a project that goes when the
    TS domain retires. Our own code doesn't lean on it: `pnpm knip` fails on any import that
    `package.json` doesn't list. (The first thing isolated mode broke was RN's `src/hooks/safe-iap.ts`,
    importing `expo-modules-core` through `expo`; it went with the tip jar's move to native, M4.)
  - **`virtualStoreDirMaxLength: 60`.** The virtual store encodes a full package name plus a hash into
    one directory name; at the default of 120 the longest `@babel` entries breach Windows' 260-char
    path cap and the install dies with `ENOENT` on `mkdir`. `LongPathsEnabled` is off on this machine
    and turning it on needs admin plus a reboot, so the cap is worked around rather than lifted.

  The lockfile came from `pnpm import` against the existing `package-lock.json`, so the migration
  changed the manager without re-resolving a single version. Verified past jest, which doesn't
  exercise Metro: the web bundle was fetched from the dev server and built clean at 9.9 MB.

## Open questions from the product plan — all five settled

Kept as a record of where each landed, since §12 is where they're numbered.

- **Timed-hold direction** (§12.2): **count up, with the range as a marker.** A countdown has no
  non-arbitrary number to count from once the target is a range (`hold_sec_min` + optional
  `hold_sec_max`), and counting up is what the log records. The bar spans the top of the range with the
  minimum marked part-way along.

  **Amended when holds grew an end: the display decision above stands, and a hold now ends itself at
  the top of its range.** The two are separable, and reading the settled entry as ruling out an
  auto-end is the mistake this paragraph exists to prevent. What changed the balance was that the log
  was *wrong*: in a dead hang you can't reach the phone, so the clock kept running through the
  dismount and `holdSec` recorded several seconds that weren't the hold. Three consequences worth not
  re-deriving:

  - **The end is the maximum, not the minimum.** Ending at the minimum truncates every set to its
    floor, so no hold could ever log more than its prescription and hold progression dies. The
    maximum is also the number the bar was already scaled to, so a full bar and a finished set became
    the same event rather than two.
  - **`hold_sec_min` became optional**, which is what makes "hold as long as you can" expressible at
    all — the shape `cardio` already had with `duration_sec`. Rejected instead: a global "auto-end
    holds" preference, because whether a hold is prescribed or max-effort is a property of the
    exercise and one workout can contain both; and a "keep going" button, which reintroduces the
    reach-for-the-phone problem the auto-end removes.
  - **The logged value is clamped to the hold's end, not the elapsed clock.** A hold that ends while
    backgrounded is only noticed on foreground return, so the raw elapsed there is however long you
    were away — a 25s plank logged 60s until a regression test caught it. Anything that later ends a
    step from the catch-up path needs the same clamp.
- **Merge conflict transparency** (§12.5): **a field-level diff** (`domain/library-diff.ts`,
  native's `LibraryDiff.kt` since the library flip deleted RN Import, #245), shallower
  for workouts and programs than for exercises — see §12.5 for why that asymmetry is deliberate.
- Earlier: `rest` stayed first-class (§12.1), rep-block rest is an auto timer that's skippable
  (§12.3), and `blocks` grew a `circuit` kind for supersets/circuits (§12.4) without a rewrite.
  `hiit`/`emom`/`amrap`/`cardio` are all runnable now, on a unified interval runner with matching
  `SessionEntry` log shapes.
