# Research: what Android's adaptive building blocks give Kettle

> **Throwaway research note** for #657 (map #656, adaptive layouts for every window size). It lives
> only on the `research/android-adaptive-building-blocks` branch and is never merged. It records
> facts, each with its source, and one recommendation; the map's later tickets make the decisions.
> Gathered 2026-12-20 against `master` at `c93202d1`. Nothing was built or run on a device.

**How facts were read.** API shape and behaviour come from developer.android.com's reference pages
and guides. Versions and dates come from the androidx release notes. Dependency graphs come from the
published POMs on Google's Maven (`dl.google.com/android/maven2`) and from
`./gradlew :app:dependencies` / `dependencyInsight` run against this repo. Byte sizes are the
`classes.jar` inside each published AAR, before R8. Platform behaviour comes from the Android 16
and 17 behaviour-change pages. Play's tiers come from the adaptive app quality guidelines.

---

## 1. The answer in brief

- **Already in the build, at no version cost.** The Compose BOM Kettle pins (`2026.09.00`) already
  manages `androidx.compose.material3.adaptive:adaptive*` at **1.3.0** (stable, 2026-08-12) and
  `material3-adaptive-navigation-suite` at **1.4.0**, the same line as our `material3` 1.4.0. Adding
  any of them is a catalog entry with no `version.ref`, and no upgrade of anything else, except
  `adaptive-navigation3` (section 3).
- **None of it needs Navigation Compose.** `adaptive`, `adaptive-layout` and
  `material3-adaptive-navigation-suite` have no navigation dependency at all. `adaptive-navigation`
  brings its own `ThreePaneScaffoldNavigator`, but only `activity-compose` (1.10.1, which we already
  ship), never a `NavController`. Only `adaptive-navigation3` ties itself to a navigation library
  (Navigation 3).
- **Recommendation: adopt `adaptive` now. Use `adaptive-layout` only if a prototype shows its pane
  motion can sit under `ShellMotion`. Don't adopt `adaptive-navigation`, `adaptive-navigation3` or
  `NavigationSuiteScaffold`.** The reasons are in section 4.
- **Breakpoints.** Width: compact < 600, medium 600–840, expanded 840–1200, large 1200–1600,
  extra-large ≥ 1600 dp. Height: compact < 480, medium 480–900, expanded ≥ 900 dp. The map's four
  groups line up with these exactly: compact width, compact height ("short"), medium width, and
  expanded-or-wider ("wide").
- **Android 16/17 at target 37.** On any display with smallest width ≥ 600dp, `screenOrientation`,
  `resizeableActivity`, `minAspectRatio`, `maxAspectRatio` and `setRequestedOrientation()` are
  ignored, and the app fills the window. The `PROPERTY_COMPAT_ALLOW_RESTRICTED_RESIZABILITY`
  opt-out is gone at 37. Below sw600dp the portrait lock still holds, so **phones keep it**.
  Desktop windowing resizes even a portrait-locked app freely.
- **Play.** Tier 3 ("Adaptive ready") is Play's baseline for large screens: full window, not
  letterboxed, state kept across rotation, fold and resize, plus basic keyboard and mouse. Tier 2
  ("Adaptive optimized") is what earns the large-screen badge. It asks for window-size-class
  layouts, a navigation rail in place of the bar on large screens, bottom sheets and buttons that
  don't stretch full width, and keyboard navigation and shortcuts.

---

## 2. The building blocks

### 2.1 Window size classes: `adaptive`

`currentWindowAdaptiveInfo()` returns a `WindowAdaptiveInfo` holding `windowSizeClass` (an
`androidx.window.core.layout.WindowSizeClass`) and a `Posture` (hinges, tabletop). It recomposes
when the window crosses a breakpoint. 1.3.0 adds `currentWindowAdaptiveInfoV2()`, which "is meant to
replace `currentWindowAdaptiveInfo` and support L and XL width size classes by default". On V1 that
takes `supportLargeAndXLargeWidth = true`. `currentWindowDpSize()` and `calculatePosture()` are
stable since 1.2.0. Queries are `isWidthAtLeastBreakpoint(...)` and `isHeightAtLeastBreakpoint(...)`
against constants such as `WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND`.
[Use window size classes][wsc], [currentWindowAdaptiveInfoV2][v2], [release notes 1.2.0/1.3.0][rel]

| Class            | Breakpoint             | Google's "device representation"                        |
| ---------------- | ---------------------- | ------------------------------------------------------- |
| Compact width    | w < 600dp              | 99.96% of phones in portrait                            |
| Medium width     | 600 ≤ w < 840dp        | 93.73% of tablets in portrait, large unfolded portrait  |
| Expanded width   | 840 ≤ w < 1200dp       | 97.22% of tablets in landscape                          |
| Large width      | 1200 ≤ w < 1600dp      | Large tablet displays                                   |
| Extra-large width| w ≥ 1600dp             | Desktop displays                                        |
| Compact height   | h < 480dp              | 99.78% of phones in landscape                           |
| Medium height    | 480 ≤ h < 900dp        | 96.56% of tablets in landscape, 97.59% of phones portrait|
| Expanded height  | h ≥ 900dp              | 94.25% of tablets in portrait                           |

Source: [Use window size classes][wsc]. The page is explicit that the classes "are not intended for
*isTablet*-type logic", which is the map's "window sizes, not devices" rule in Google's words. Its
note on height matches the map's "short" group: "consider the height window size class for scenarios
such as phones or open flippables in landscape orientation; the window width is typically medium,
but window height is compact, in which case two pane layouts are not practical."

The map's groups in these terms: **compact** = width compact; **short** = height compact, whatever
the width; **medium** = width medium; **wide** = width ≥ expanded. Large and extra-large only matter
if a desktop window wants a third column, and V2 reports them for free.

### 2.2 Navigation bar ↔ rail: `material3-adaptive-navigation-suite`

`NavigationSuiteScaffold(navigationSuiteItems = { item(selected, onClick, icon, label, …) }) { content }`.
By default it shows a **navigation bar "if the width or height is compact or if the device is in
tabletop posture", and a navigation rail for everything else**. `layoutType` overrides it, with
`NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(adaptiveInfo)` as the default. It tracks
nothing itself: you pass `selected` and `onClick`, so it fits any navigator. It draws a `Surface`
over its whole area, with `containerColor` and `contentColor`, and `NavigationSuiteDefaults.itemColors`
for the items. [Build adaptive navigation][navsuite]

1.4.0's POM depends on `material3` 1.4.0 and `adaptive` 1.1.0, which resolves up to 1.3.0 under
our BOM.

### 2.3 List-detail and supporting pane: `adaptive-layout`

`ListDetailPaneScaffold` and `SupportingPaneScaffold` lay out up to three panes (list, detail,
optional extra) and decide from a `PaneScaffoldDirective` how many show side by side. They come in
**two overloads**: one takes a `ThreePaneScaffoldState` (seekable, for animated and predictive
transitions), the other a plain `ThreePaneScaffoldValue`. Both are `@ExperimentalMaterial3AdaptiveApi`.
[ListDetailPaneScaffold][ldps]

The value overload can be driven **with no navigator at all**. The pieces are public top-level
functions in `adaptive-layout`, also experimental [package summary][layoutpkg]:

- `calculatePaneScaffoldDirective(windowAdaptiveInfo, verticalHingePolicy)` gives one pane on
  compact and medium width and two on expanded and wider. The `…WithTwoPanesOnMediumWidth` variant
  splits at medium too, though Google recommends against it, since it "can make your layout look
  too packed".
- `calculateThreePaneScaffoldValue(maxHorizontalPartitions, adaptStrategies, currentDestination | destinationHistory)`
  turns "which pane is the current destination" into which panes are expanded and which hidden.

So the shell's own `Navigator` could say which item is open, and the scaffold would only lay it out.

Other things 1.2–1.3 added: draggable pane split (`PaneExpansionState`, with a11y semantics on the
drag handle), **levitated** panes that float a pane as a popup with a scrim (`AdaptStrategy.Levitate`,
and underlying panes made non-interactive and hidden from accessibility while it shows), **reflow**
(`AdaptStrategy.Reflow`: a pane drops under another), and margins and edge-to-edge support in 1.3.0.
[release notes][rel]

`AnimatedPane` is the suggested root of each pane, and it brings the library's own enter and exit
motion. That is the part that would meet `ShellMotion` (section 4).

### 2.4 Navigable scaffolds: `adaptive-navigation`

`NavigableListDetailPaneScaffold` and `NavigableSupportingPaneScaffold` wrap the above with a
`ThreePaneScaffoldNavigator` (from `rememberListDetailPaneScaffoldNavigator<T>()`). The navigator
keeps **its own back stack** of `ThreePaneScaffoldDestinationItem<T>`, saved through `Parcelable`
content keys. Its navigation methods are `suspend` (`navigateTo`, `navigateBack`, `seekBack`), and it
handles predictive back itself. `BackNavigationBehavior` picks what back pops: `PopUntilScaffoldValueChange`
(the default), `PopUntilContentChange`, `PopUntilCurrentDestinationChange` or `PopLatest`.
`ThreePaneScaffoldPredictiveBackHandler(navigator, backBehavior)` is public, for custom scaffolds.
[List-detail guide][ld], [navigation package][navpkg], [release notes 1.1.0][rel]

The reference's own Navigation Compose sample runs the two side by side: "`navController` handles
navigation outside the ListDetailPaneScaffold, and `scaffoldNavigator` handles navigation within
it." Two back stacks, by design. [ListDetailPaneScaffold][ldps]

### 2.5 Navigation 3 scenes: `adaptive-navigation3`

New and stable in 1.3.0: `ListDetailSceneStrategy` and `SupportingPaneSceneStrategy` for
Navigation 3's `NavDisplay`. [release notes 1.3.0][rel] Its POM pulls `navigation3-ui` 1.0.0,
`navigationevent-compose` 1.0.1 and **`activity-compose` 1.12.2** (we pin 1.10.1).

---

## 3. What each costs

### 3.1 Bytes

`androidx.window:window` 1.5.0 and `window-core` 1.5.0 are **already on `:app`'s release runtime
classpath**, through `compose.ui:ui-android` 1.12.1 (`dependencyInsight`). So the adaptive artifacts
add only their own classes:

| Artifact (version under our BOM)               | `classes.jar`, pre-R8 | New transitive deps for us     |
| ---------------------------------------------- | --------------------- | ------------------------------ |
| `adaptive` 1.3.0                               | 30 KB                 | none                           |
| `adaptive-layout` 1.3.0                        | 433 KB                | none                           |
| `adaptive-navigation` 1.3.0                    | 35 KB                 | none (activity-compose 1.10.1) |
| `material3-adaptive-navigation-suite` 1.4.0    | 122 KB                | none                           |
| `adaptive-navigation3` 1.3.0                   | not measured          | navigation3-ui, navigationevent, activity-compose → 1.12.2 |

R8 keeps only what's reachable, so the APK delta for `adaptive` alone is a few KB. For
`adaptive-layout` it depends on how much of the three-pane machinery is used. Measure it with the
release build before and after, as the map's prototype ticket lands. Nothing here touches the
network. These are layout libraries, so the zero-data-collected claim is unaffected.

### 3.2 API stability

`currentWindowAdaptiveInfo`, `currentWindowAdaptiveInfoV2`, `WindowSizeClass` and
`NavigationSuiteScaffold` are stable. `ListDetailPaneScaffold`, `calculatePaneScaffoldDirective`,
`calculateThreePaneScaffoldValue` and the motion helpers are all `@ExperimentalMaterial3AdaptiveApi`,
so each call site needs an `@OptIn`. That is an opt-in, not a compiler warning, so it doesn't break
the zero-warning rule, but it is API that may still move: 1.4.0-alpha01 already removed the
"Component Override" APIs of `ThreePaneScaffold` and `NavigationSuiteScaffold`. [release notes][rel]

### 3.3 Toolchain fit

The 1.3.0 POMs need Kotlin stdlib 2.1.20 and Compose 1.9/1.10, all below what we already ship
(Kotlin 2.4.21, Compose 1.12.1). detekt's Kotlin 2.0.21 PSI only parses our sources, so library
bytecode doesn't touch it. Compose Multiplatform also publishes these artifacts (`Cmn` in the
reference, and `adaptive-navigation3` moved to `commonMain`), which matters only if M8 ever shares
shell UI. Today it doesn't.

---

## 4. Fit with Kettle's own back stack and predictive back

What the shell is today (read from `master` at `c93202d1`):

- `shell/nav/Navigator.kt` is the back stack: a tab, a stack of `StackEntry(id, Route)` over it,
  and the runner's slot over everything. Every move goes through one private `go`, which also holds
  the runner's "drop every navigation but `closeRunner`" rule, unsaved-changes questions (#569),
  "one screen of each destination", `saved()` / `restore()` across process death, and per-entry ids
  that key each screen's saved state (#377).
- `Route.kt`'s `Presentation` is `Tab | Sheet | Pushed | Runner`. The rule "a place you go to is
  pushed; a task or a peek is a sheet" (#489) is encoded per `Destination`.
- Predictive back is the shell's own: `ShellHost.kt`'s `SheetBack` is an
  `androidx.activity.compose.PredictiveBackHandler(enabled = navigator.place.stacked)` that drives
  `ShellMotion` (a sheet shrinks, a pushed screen slides), and settles on cancel. The runner has its
  own `BackHandler`. The manifest sets `enableOnBackInvokedCallback="true"`.
- Navigation Compose (`navigation-compose` 2.9.0) is used **only** for the three tabs' `NavHost`
  in `Shell.kt`, with transitions off. It isn't the back stack.
- The tab bar is Material 3's own `NavigationBar` / `NavigationBarItem`, with a hairline above it,
  theme colours, and a custom auto-shrinking `TabLabel` (#265).

How each building block meets that:

| Block | Works with our `Navigator`? | Predictive back | Verdict |
| --- | --- | --- | --- |
| `adaptive` (size classes) | Yes. It's a read-only value. | n/a | **Adopt.** Use one `currentWindowAdaptiveInfoV2()` at the shell, and pass the group down as state. |
| `NavigationSuiteScaffold` | Yes (selected/onClick) | n/a | **Skip.** We'd give up `TabLabel`, the hairline and our insets handling to its full-window `Surface`. Its default (bar whenever height is compact) is one `if`. `NavigationRail` / `WideNavigationRail` ship in the `material3` we already have, so we can draw the rail ourselves when the group is medium or wide. |
| `ListDetailPaneScaffold` (value overload) | Yes, if `Navigator` owns the selection and we pass a computed `ThreePaneScaffoldValue` | Ours stays the only handler. The value overload has no back handling of its own. | **Prototype first.** The layout logic is what we'd want. The risk is `AnimatedPane`'s motion against `ShellMotion` and the pushed/sheet transitions. A plain `Row` with our own split is the fallback, and it's cheap. |
| `NavigableListDetailPaneScaffold` + `ThreePaneScaffoldNavigator` | **No.** It's a second back stack beside ours, by design (see 2.4). Its moves are `suspend` and don't pass through `go`, so the runner's slot rule, unsaved-changes questions, `saved()`/`restore()` and entry ids would all miss it. | It installs its own predictive-back handler, which would contend with `SheetBack` for the same gesture. | **Don't adopt.** |
| `adaptive-navigation3` | No. It needs Navigation 3's `NavDisplay` as the back stack, so it means replacing `Navigator`. | Navigation 3's | **Don't adopt.** It also lifts `activity-compose` to 1.12.2. |

The one place a two-pane layout meets #489: today `ExerciseDetail` and `ProgramDetail` are
`Presentation.Pushed` over a Library tab. In a wide window the natural layout is Library's list with
the detail beside it, which makes the detail a pane, not a pushed screen. That is a change of
presentation, and the map says it "must not change what's a pushed screen and what's a sheet without
saying so". The library doesn't force it either way. If the value overload is used, `Navigator`
would still hold a `Pushed` entry, and the shell would render it in the detail pane rather than over
the tabs when the group is wide. Back behaves the same, popping the entry. Deciding that is the
grilling ticket's job, not this one.

---

## 5. Android 16 and 17 at `targetSdk = 37`

Kettle: `compileSdk = targetSdk = 37`, `minSdk = 26`. `MainActivity` has
`screenOrientation="portrait"` (with `tools:ignore="LockedOrientationActivity"`) and
`configChanges="keyboard|keyboardHidden|orientation|screenSize|screenLayout|uiMode|smallestScreenSize|assetsPaths|locale|layoutDirection|fontScale|fontWeightAdjustment|density"`.
There is no `PROPERTY_COMPAT_ALLOW_RESTRICTED_RESIZABILITY` and no `appCategory="game"`.

- **Android 16 (API 36):** for apps targeting 36+, "orientation, resizability, and aspect ratio
  restrictions no longer apply on displays with smallest width >= 600dp. Apps fill the entire
  display window … and pillarboxing isn't used." Ignored: `screenOrientation` (all portrait and
  landscape values), `resizeableActivity`, `minAspectRatio`, `maxAspectRatio`,
  `setRequestedOrientation()`, `getRequestedOrientation()`. Exceptions: games (`android:appCategory`),
  users who opt the app back into its default in the device's aspect-ratio settings, and screens
  under sw600dp. A temporary opt-out existed through `PROPERTY_COMPAT_ALLOW_RESTRICTED_RESIZABILITY`,
  which "won't apply when targeting API level 37". Test with the `UNIVERSAL_RESIZABLE_BY_DEFAULT`
  compat flag. [Android 16 behaviour changes][a16]
- **Android 17 (API 37):** the same rule, and "Android 17 removes the temporary developer opt-out".
  Same exceptions. [Android 17 behaviour changes][a17], [restrictions ignored][a17ff]
- **Desktop windowing:** "apps with locked orientation are freely resizable", and
  `resizeableActivity=false` apps are scaled rather than resized. A header bar is always present, and
  its inset is `WindowInsets.captionBar`. Multi-instance is opt-in through
  `PROPERTY_SUPPORTS_MULTI_INSTANCE_SYSTEM_UI`. Don't set it: one `singleTask` window suits a single
  live session. `ActivityOptions#setLaunchBounds()` sets a default window size.
  [Desktop windowing][desk]
- **Predictive back:** at target 36+, back-to-home, cross-activity and cross-task animations are on
  by default, and `onBackPressed` / `KEYCODE_BACK` are no longer delivered. Kettle already uses
  `PredictiveBackHandler` / `BackHandler`, so nothing changes. [Android 16 behaviour changes][a16]

What that means here. The portrait lock is still honoured on phones (sw < 600dp), which is what the
map wants. On a tablet, an unfolded foldable, a desktop window or a connected display, it's
ignored. The `configChanges` list already covers `orientation|screenSize|smallestScreenSize|screenLayout`,
so rotation, fold and resize recompose rather than recreate the activity. The platform docs' warning
that "allowing device rotation results in more activity re-creation" mostly doesn't apply to us.
The state question moves into Compose instead: what a layout keeps when its group changes, which is
the map's "state across fold and unfold". A split-screen half on a large display can be narrower
than 600dp while the *display* is still sw ≥ 600, so the app gets a compact-width window there too.
The compact layout has to keep working in that case, and it does today.

---

## 6. Play's adaptive app quality tiers

Google replaced the "large screen app quality guidelines" with **adaptive app quality guidelines**
in three tiers. [Overview][q]

- **Tier 3 (Adaptive ready)** is "the baseline quality standard for apps on foldables and large
  screens on Google Play". [Tier 3][q3]
  - `Config_Changes`: fills the window, never letterboxed or in compatibility mode, and keeps state
    through rotation, fold and unfold, and split-screen and desktop resize. That means scroll
    position, typed text and keyboard state.
  - `Config_Combinations`: chains of those changes.
  - `Multi-Window_Functionality`, `Multi-Resume`: keeps updating while not focused. A running
    session's clock has to keep ticking in a split-screen half.
  - `Keyboard_Input`: switches between hardware and soft keyboards without a relaunch. Our
    `keyboard|keyboardHidden` configChanges covers it.
  - `Mouse_Trackpad_Basic`, `Stylus_Basic`, `Stylus_Text_Input`: click, select and scroll. These
    come with Compose.
  - Camera and media projection: n/a.
- **Tier 2 (Adaptive optimized)**, which with Tier 1 earns "enhanced promotion and store badging"
  (the Google Play Large Screen Badge, applied for by form). [Tier 2][q2]
  - `Responsive_adaptive_layouts`: layouts by window size class. "For Jetpack Compose apps, use
    adaptive layouts (such as `ListDetailPaneScaffold`) to build multi-pane UIs."
  - `UI_Secondary_Elements`: "Bottom sheets are not full width on large screens", buttons and text
    fields don't stretch, and "Navigation rails replace navigation bars".
  - `Touch_Targets`: at least 48dp.
  - `Drawable_Focus`: custom interactive drawables get a focused state.
  - `Keyboard_Navigation` (Tab and arrows), `Keyboard_Shortcuts`, `Keyboard_Exit` (Esc closes
    sheets and dialogs).
  - `Context_Menus` on right-click, `Content_Zoom` (Ctrl+wheel, pinch), and `Hover_States`.
- **Tier 1 (Adaptive differentiated):** multitasking, postures, drag and drop, stylus. Not read in
  depth, and outside the map's scope.

Test sizes Google lists: 1:1 foldable inner (802×802dp), 4:3 foldable inner (1024×768dp), 8" tablet
(1024×640dp), 10.5" tablet (1280×800dp), 13" Chromebook (1600×900dp). The map's baseline set
(841×701, 1280×800, 800×1280, freeform…) covers most of them. Adding 802×802 would exercise the
medium/expanded edge on a square window. Play's listing guidance asks for tablet and foldable
screenshots (1:1 and 4:3 or 3:4 inner, plus outer). [Overview][q]

---

## 7. Open points this note does not settle

- Whether `AnimatedPane`'s motion can be turned off or matched to `ShellMotion` well enough for the
  value-overload `ListDetailPaneScaffold`. That needs a prototype on the `Resizable_API_37` AVD.
- The real R8'd APK delta of `adaptive-layout`. Measure it in the prototype.
- Whether pushed detail screens become panes in wide windows: a presentation change under #489,
  for the grilling ticket.
- Side note, out of scope: `libs.versions.toml` says material3 "1.4.0 is its only stable line
  (#342)". The release notes now show **1.5.0 stable (2026-11-18)**. Whether Compose Multiplatform
  supports it yet wasn't checked.

[wsc]: https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes
[v2]: https://developer.android.com/reference/kotlin/androidx/compose/material3/adaptive/currentWindowAdaptiveInfoV2.composable
[rel]: https://developer.android.com/jetpack/androidx/releases/compose-material3-adaptive
[navsuite]: https://developer.android.com/develop/ui/compose/layouts/adaptive/build-adaptive-navigation
[ldps]: https://developer.android.com/reference/kotlin/androidx/compose/material3/adaptive/layout/ListDetailPaneScaffold.composable
[layoutpkg]: https://developer.android.com/reference/kotlin/androidx/compose/material3/adaptive/layout/package-summary
[ld]: https://developer.android.com/develop/ui/compose/layouts/adaptive/list-detail
[navpkg]: https://developer.android.com/reference/kotlin/androidx/compose/material3/adaptive/navigation/package-summary
[a16]: https://developer.android.com/about/versions/16/behavior-changes-16
[a17]: https://developer.android.com/about/versions/17/behavior-changes-17
[a17ff]: https://developer.android.com/about/versions/17/changes/ff-restrictions-ignored
[desk]: https://developer.android.com/develop/ui/compose/layouts/adaptive/support-desktop-windowing
[q]: https://developer.android.com/docs/quality-guidelines/adaptive-app-quality
[q2]: https://developer.android.com/docs/quality-guidelines/adaptive-app-quality/tier-2
[q3]: https://developer.android.com/docs/quality-guidelines/adaptive-app-quality/tier-3
