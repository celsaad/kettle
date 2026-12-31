# Adaptive layouts — plan

> **Built (map #656, the PRs under "Build order"); kept for its rationale and its device checks.**
> Kettle in every window an Android device can give it: a foldable, a tablet in either orientation,
> split-screen, a desktop window. Every decision here was made on the map
> [Wayfinder: adaptive layouts for every window size](https://github.com/celsaad/kettle/issues/656),
> and each section links the ticket that holds its reasoning. Where this file and a ticket disagree,
> the ticket is the record and this file is the bug; where it and the code disagree, the build PRs
> under "Build order" carry the reasoning. Its iPad section was built in M8 (#797).

**Why now.** The app targets SDK 37. From Android 16 the system ignores `screenOrientation`,
`resizeableActivity` and aspect-ratio limits on any display whose shortest side is at least 600dp,
and the opt-out is gone at 37. So foldables and tablets already run Kettle in landscape and in
resizable windows, as a 480dp column with empty space either side, and a short window hides the
runner's Load and Reps
([Runner: in a short window the reps step hides Load and Reps](https://github.com/celsaad/kettle/issues/654)).
**Phones keep the portrait lock**, which still holds below 600dp.

## Window size groups

([What Android's adaptive building blocks give us](https://github.com/celsaad/kettle/issues/657))

Layouts branch on the window, never on the device: nothing asks "is this a tablet", so desktop and
iPad windowing come along for free. Four groups, which are Android's own size classes:

| Group   | Window                    | Typically                                    |
| ------- | ------------------------- | -------------------------------------------- |
| compact | under 600dp wide          | a phone; today's design                      |
| short   | under 480dp tall          | split-screen, a short desktop window         |
| medium  | 600–840dp wide            | an open foldable, a portrait tablet          |
| wide    | 840dp wide and up         | a landscape tablet, a desktop window         |

Short combines with any width. The group is read once, at the shell, and passed down as state
(`LocalWindowGroup`, in `:ui`'s `WindowGroup.kt`). Android reads it with
`currentWindowAdaptiveInfoV2()` from `androidx.compose.material3.adaptive:adaptive` (already managed by
the Compose BOM, nothing to bump); iOS works it out from the window's size against the same
breakpoints.

**Not adopted:** `adaptive-navigation` (`NavigableListDetailPaneScaffold`), which keeps a second back
stack beside `Navigator` and would bypass `Navigator.go`, the unsaved-changes questions and
`saved()`; `adaptive-navigation3`, which would replace `Navigator`; and `NavigationSuiteScaffold`,
whose full-window surface costs our tab labels and insets for a rule that is one `if`.
`ListDetailPaneScaffold` was left out too: the pane is a plain `Row` driven by our own `Navigator`
(`DetailPane.kt`).

## Navigation: bar or rail

([Navigation in medium and wide windows](https://github.com/celsaad/kettle/issues/659))

- **By width only.** Under 600dp: the bottom bar, as now. From 600dp: a navigation rail, whatever the
  height. No drawer.
- **The rail is the bar on its side:** same icons, labels always shown and on one line, the same
  selected pill, a vertical hairline against the content, tabs at the top.
- **Library's + stays in its header; Settings stays Today's gear.** Nothing moves into the rail.
- **Pushed screens sit beside the rail** in medium and wide windows, keeping their `BackRow`; compact
  ones still cover the bar.
- **One stack.** Tapping another tab closes the pushed screens and goes there; tapping the current tab
  closes them and shows its root. The rail shows the pushed screen's own tab as selected.
- **Sheets and the runner still cover the rail**, which is inert under the scrim as the bar is.

## Screens in medium and wide windows

([Two panes or one wide column](https://github.com/celsaad/kettle/issues/660))

- **Progress** shows Overview and Sessions side by side from 600dp; the underline tabs go. Only when each
  section gets 320dp × the text scale (#697): beside the rail at 600dp a column was 250dp, and broke at 200% text.
- **Library** is list and detail from 840dp: Exercise detail and Program detail draw in a pane beside
  the list. In medium windows it stays one column, details pushed beside the rail. Workouts has no
  pane (#686): its rows open the preview sheet, so an empty pane there would promise what no row does.
- **Today** stays one column, the workout preview a sheet.
- **`MaxContentWidth` stays 480dp**, as a column's width and as the cap on a screen's content in a
  pane.
- **Sheets present as now:** capped, centred, the scrim over the rail too.
- **A detail pane takes the status-bar inset**: in the prototype its top row sat under the status bar.

The prototype is branch
[`prototype/adaptive-list-detail`](https://github.com/celsaad/kettle/tree/prototype/adaptive-list-detail),
never merged.

## A window that changes size

([What an open detail does when the window crosses 840dp](https://github.com/celsaad/kettle/issues/678))

- **A detail in the pane is a stack entry**, the same pushed entry as today, only drawn in the pane.
  Back closes it, `saved()` restores it, the unsaved-changes guard is unchanged. No selection state
  beside `Navigator`.
- **Crossing 840dp re-presents, never closes or freezes.** Narrowing turns the pane's detail into a
  pushed screen over the list; widening moves a pushed detail over Library into the pane.
- **The pane takes only an unbroken run of Exercise detail and Program detail entries directly over
  the Library tab.** Settings, and a detail opened from Today or Progress, cover the panes as pushed
  screens. A detail-to-detail link inside the pane pushes.
- **Tapping another Library row with a detail open replaces it** (`Navigator.replace`).
- **Nothing open shows an empty pane** with a quiet prompt; nothing is auto-selected.
- **The list keeps search, filter and scroll.** It stays the same composable in both layouts, its
  scroll becomes saveable (which also survives process death), the open row is drawn and announced as
  selected, and widening scrolls it into view.
- **A size change never drops state.** Layouts branch below where state is held, never above it.
  Editor sheets present the same at every size, and the runner's state is the engine's and the
  service's.

## The runner

([The runner in a wide or landscape window](https://github.com/celsaad/kettle/issues/661), after
[timer apps](https://github.com/celsaad/kettle/issues/679) and
[workout apps](https://github.com/celsaad/kettle/issues/680))

Fit to space: the number grows with the window, the controls don't.

- **The step's number is scaled to fit its region**, capped at 3.2×. It is measured at phone width
  (360dp) and scaled at layout time (`graphicsLayer`). Measured unbounded, a weighted row inside it
  collapses (the EMOM's "Reps this minute" rendered one letter per line).
- **Rest, hold and interval show one centred clock**, controls below it.
- **The reps step splits only at 840dp and wider:** exercise, Load, Effort and Log set in a left
  column, the rep counter filling the right. Narrower, it stacks, the counter fitted to the middle.
- **Controls stay at 1×, at most 520dp wide**, on every step.
- **In a short window the top section is capped and scrolls**, so the controls can't push the content
  out. This rule is the fix for #654.
- **The end-session sheet is capped** like the other sheets.

The engine and the service are untouched: this is layout over the same state, and a crossing
mid-step keeps the step, the clock and the cues. Every runner ticket is still checked by a real
session on a device (`scripts/session-check.sh`). The prototype is branch
[`prototype/adaptive-runner`](https://github.com/celsaad/kettle/tree/prototype/adaptive-runner),
never merged.

## Testing

- **Robolectric at each size group**, by size qualifier (`w600dp`, `w840dp`, `h440dp`) or a window
  size the test sets: each screen's test asserts the layout it chooses. Each feature ticket brings its
  own.
- **A crossing test where the layout changes:** a detail (`ShellPaneTest`), Progress's sections
  (`ProgressTabTest`) and the runner (`RunnerFitTest`), each asserting nothing is lost when the size
  changes. Editor sheets have none, since they present the same at every size.
- **`scripts/route-check.sh` runs at the foldable and tablet sizes** as well as the phone (`--size`).
  The short group is the phone's display cut to a split screen's height, since phones keep the
  portrait lock and never turn on their side (#687).
- **A committed screenshot script**, `scripts/layout-shots.sh`, drives the `Resizable_API_37` AVD
  through each size group and builds a contact sheet, from the runner prototype's `prototype-tools/`.
  Layout stays a device check, as AGENTS.md says; this makes it a repeatable one.

## Store listings

- **Play's 7" and 10" tablet screenshots** come from the screenshot script, through
  `store/build-assets.js`.
- **The store copy gets one line** that it works on tablets and foldables.

## iPad

([How iPadOS 26 windowing treats a portrait-locked app](https://github.com/celsaad/kettle/issues/658),
[Should Kettle be listed for iPad](https://github.com/celsaad/kettle/issues/662))

Owned by [Wayfinder: native M8, iOS to TestFlight](https://github.com/celsaad/kettle/issues/397),
not here; this plan's layouts are what it inherits. Compose Multiplatform reports the window in points
as dp with the same breakpoints, so the groups carry over unchanged. Decided on #662, and accepted by that map:
target iPad from the first TestFlight build, list it at the first App Store release (13" screenshots
from the same script), declare every orientation on iPad with nothing opting out of resizing, and
check the smallest window on the iPadOS 26 and 27 simulators.

**Accepted by the M8 map on 2026-12-31**, and built there:
[M8 Phase 2: Kettle on iPad, and ready for a foldable iPhone](https://github.com/celsaad/kettle/issues/797).
The smallest window iPadOS 26 and 27 allow is 375 × 486pt, 6pt too tall for the short group. The shell is a
phone's there, and the runner's own short room, which goes by what is left for the step, handles it
(`StepLayout.kt`).

**A foldable iPhone** keeps the same rules: a window that changes size as it opens, which the size groups and
"A window that changes size" already cover. The iPhone Duo is 466 × 678pt closed and 669 × 951pt open.
Closed, its camera, clock and battery stand in a column down the right, 84pt of side inset that covered a sheet's ×.
So the shell keeps every screen clear of the window's sides (`clearOfSides`, `WindowGroup.kt`) and paints its
backgrounds under them. Open, it turns whatever `Info.plist` says, so both ways up were checked, and a
session opened and closed in the middle of a set.

## Build order

1. [Runner: in a short window the reps step hides Load and Reps](https://github.com/celsaad/kettle/issues/654)
   (P1), built in [#691](https://github.com/celsaad/kettle/pull/691) — the runner's short-window rule on its own, ahead of the rest.
2. [Adaptive layouts: size groups at the shell, and a rail from 600dp](https://github.com/celsaad/kettle/issues/683) (P1), built in [#692](https://github.com/celsaad/kettle/pull/692) — the size group at the shell, the rail, pushed screens beside it, saveable
   Library scroll.
3. [The runner fits its space in wide and landscape windows](https://github.com/celsaad/kettle/issues/684) (P1), built in [#696](https://github.com/celsaad/kettle/pull/696) — every rule under "The runner", the end-sheet cap included.
4. [Progress shows Overview and Sessions side by side from 600dp](https://github.com/celsaad/kettle/issues/685) (P2), built in [#697](https://github.com/celsaad/kettle/pull/697).
5. [Library list and detail from 840dp](https://github.com/celsaad/kettle/issues/686) (P2), built in [#706](https://github.com/celsaad/kettle/pull/706) — everything under "A window that changes size".
6. [Layout checks on a device at every size group](https://github.com/celsaad/kettle/issues/687) (P2), built in [#710](https://github.com/celsaad/kettle/pull/710) — the screenshot script and `route-check.sh`'s sizes.
7. [Tablet screenshots and copy for the Play listing](https://github.com/celsaad/kettle/issues/688) (P2), built in [#711](https://github.com/celsaad/kettle/pull/711).

## Not doing

- **Keyboard, mouse and hover** beyond what Compose gives for free (Tab focus order, Enter, scroll
  wheels, Esc as back): no shortcuts, hover states or context menus. Kettle is logged by hand on a
  gym floor, and a desktop window is the rarest of the four groups.
- **A landscape phone layout**: phones keep the portrait lock.
- **A wider `MaxContentWidth`** (the prototype's 680dp column), **Library's sections as three
  columns**, and **a detail pane on Today**: each tried in the list-and-detail prototype and worse.
- **The runner's other variants**: one column scaled up, two equal columns and a big number left too
  much empty space; everything scaled to the window overflowed. Each was tried in the runner prototype.
- **TV, Android Auto, XR and a standalone watch app.**
