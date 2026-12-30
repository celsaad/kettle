# Research: what Compose Multiplatform gives an iOS host of the shell

> Throwaway research note for #762 (part of #397). Lives on the branch only, never merged. It makes **no
> decision**: the choice between the shared Compose sheet and SwiftUI's `.sheet` is the owner's, after the
> prototype (#763). Gathered 2026-12-30 against the tree at 3cb8967a and Compose Multiplatform (CMP) source at
> tag `v1.12.2`, our pin.
>
> **Nothing here was compiled or run.** Every claim is read from source or docs and linked. **(Inferred)** marks
> what follows from those sources but isn't stated by them.

## The answer in brief

1. **Hosting: given.** `ComposeUIViewController` is stable and needs a small SwiftUI wrapper, one `Info.plist`
   key (without it the app stops at launch) and a launch screen.
2. **Back: mostly given.** The edge swipe is built in and reports progress; VoiceOver's escape arrives as a back
   with no gesture. Kettle writes three small adapters, with no new library to download. The swipe takes only
   drags that start at the screen's edge.
3. **Sheets: SwiftUI's `.sheet` works, but as a second composition.** Locals, saved state and back handling don't
   cross by themselves, and what the shell draws above a sheet today (the runner, pushed screens, dialogs) would
   be behind it. A drag can be refused on iOS 15+; asking about it takes UIKit, or SwiftUI on iOS 27. The shared
   Compose sheet has a risk of its own: at 1.12.2 a quick flick on the grabber probably won't close it.
4. **Insets: given.** The insets `:ui` reads map to safe areas and the keyboard, if SwiftUI is told to ignore its own safe areas.
   The status bar's style is not given: Kettle writes it.
5. **State: nothing survives the system killing the app.** Restoring `Navigator.saved()` is a little host code,
   and gives what Android gives today.
6. **Haptics: given.** Both of Kettle's haptics have a match. Only an iPhone can check them.

### What bears on the sheet choice

| | Shared Compose sheet | SwiftUI `.sheet` |
| --- | --- | --- |
| Composition | The shell's own | A second one; locals provided again |
| Runner, pushed screen or dialog over a sheet | As on Android | Behind the sheet unless it is dismissed first or they are hosted in it (inferred) |
| Where a drag can start | Grabber only, Kettle's rule | Anywhere that doesn't scroll, unless disabled |
| Asking before closing | Ordinary shared code | UIKit delegate (iOS 13+), or a SwiftUI dialog (iOS 27+) |
| Known bugs at 1.12.2 | Flick velocity, [CMP-10830] | Insets over-reported, [CMP-10230] |
| VoiceOver focus after closing | No public way to return it, [CMP-11226] | UIKit presents it; not checked |
| Look and motion | Kettle's | The system's |

## 1. Hosting

**What exists**

- [`ComposeUIViewController(configure, content)`][cuivc] is stable. It takes content and configuration, but no
  parent composition and no saved state. `ComposeUIView` also exists and is experimental.
- In SwiftUI it goes inside a `UIViewControllerRepresentable`, as [JetBrains' SwiftUI guide][swiftui] shows.
- [Configuration][config]:

  | Option | Default | Status |
  | --- | --- | --- |
  | `onFocusBehavior` | `FocusableAboveKeyboard` (see section 4) | stable |
  | `enforceStrictPlistSanityCheck` | `true` | stable |
  | `opaque` | `true` | experimental |
  | `parallelRendering` | `true` | experimental |
  | `endEdgePanGestureBehavior` | `Disabled` | experimental |

**Info.plist**

- `CADisableMinimumFrameDurationOnPhone` must be `true`: the [sanity check][plist] fails at start without it.
- A launch screen is required by Apple; [`UILaunchScreen`][launch] declares one with no storyboard.

**Lifecycle**

- The Compose lifecycle follows both the [view's appearance and the scene's state][lifecycle-src]. JetBrains'
  [lifecycle page][lifecycle] has the mapping: `didEnterBackground` gives `ON_STOP`, `didBecomeActive` gives `ON_RESUME`.
- The composition is made when the view enters a window and disposed after it leaves the hierarchy. Its saved state
  is [kept in memory][container-saved] and given to the next one.

**First frame**

- On entering a window the view [draws synchronously][first-draw]. `Res` strings and images also
  [load blocking on iOS][res-blocking]. So the launch screen should give way to a drawn first screen, with no
  blank frame between **(inferred)**.
- The cost is that whatever the host does before that (preparing the library) holds the main thread **(inferred)**.
- The launch screen can follow the system's light or dark mode, but not one pinned in Settings **(inferred)**.

**Open bugs worth knowing**

- [CMP-10835]: the container's background is hard-coded white or black, and flashes on rotation. The workaround is
  `opaque = false` with the window's own background colour.
- [CMP-8821]: `containerSize` is (0,0) at first, which matters to anything choosing a layout from it.
- [CMP-10614]: the first dialog after a rotation can be misframed.
- [CMP-10284]: under Reduce Motion, timed animations cut instead of being reduced.
- [CMP-11262]: `parallelRendering` adds a frame of latency on 120 Hz screens.

## 2. Back

**What exists**

- Every Compose container adds an [edge-pan input][nav-input], with no configuration. The leading edge means back,
  and it is on only while some back handler is enabled. At a tab's root there is none, so nothing is swallowed.
- Progress is the finger's travel over the width. On release it [completes][release] when moving forward faster than
  100 pt/s, cancels when moving back, and otherwise completes from 30% of the width.
- The API is Navigation Event. `BackHandler` and `PredictiveBackHandler` are
  [deprecated in its favour since 1.10][whats-new-110], and `:ui` treats warnings as errors.
- **No new artifact**: `ui` 1.12.2 already brings in `navigationevent-compose` 1.1.0 (read from its published module
  metadata). Declaring it explicitly in the host is still tidier.

**Kettle's three seams**

| Seam | What the host writes |
| --- | --- |
| `LocalPredictiveBack` | A [`NavigationEventHandler`][nav-handler] that feeds a channel, as CMP's own [`ProgressBackEventHandler`][progress-handler] does. Its contract is Kettle's: the flow ends on letting go, throws `CancellationException` on cancel, and is empty for a back with no gesture. |
| `LocalBackHandler` | [`NavigationBackHandler`][nav-compose]. The last enabled one composed wins, which is the order Kettle relies on. |
| `LocalSystemBack` | A [`DirectNavigationEventInput`][direct-input] on the current dispatcher, calling `backCompleted()`. |

- **Clamp the progress to 1.** On 1.12.x it can go over ([CMP-10696], fixed in 1.13.0-alpha01).
- **The swipe won't look like iOS unless Kettle changes its motion.** The input reports the finger 1:1, but
  `ShellMotion` moves a pushed screen only 10% of the way and shrinks a sheet to 90%, which is Android's predictive
  back. Following the finger would need a per-platform setting in `:ui`.
- iOS 26 lets a native back swipe start [anywhere in the content][content-pop]. CMP's is edge-only ([CMP-11074], open).

**Horizontal scrolls and drags**

- The back recogniser [can't be prevented and prevents the others][recogniser], and [Compose's touches wait for it to
  fail][input-views]. A drag starting at the very edge is a back; any other is the scroll's.
- Kettle's horizontal scrolls (`ProgramWeeks`, `YamlCode`, `UnderlineTabs`) are therefore affected only at the edge **(inferred)**.

**VoiceOver escape**

- It reaches Compose: the escape is [sent as an Escape key][escape], which [completes a back][escape-back] with no
  progress. A CMP `Dialog` takes it first.
- That code reports the escape as handled **even when no handler is enabled**. So UIKit would never see an escape
  made inside Compose content in a native sheet, and that content must close the sheet itself **(inferred)**.

## 3. Sheets

### SwiftUI's `.sheet` hosting Compose

**It is a second composition.** Each `ComposeUIViewController` makes its [own recomposer][recomposer] and
[its own scene, saved state and view models][container-owns].

- **Locals** don't cross. The host provides them again around the sheet's content, with the same Kotlin objects.
  [`currentCompositionLocalContext`][local-context] can carry a whole set into another composition, but it
  would also carry the platform's own, such as density and the back dispatcher, so providing Kettle's by name looks
  safer **(inferred)**.
- **One back stack** can still be shared: `Navigator` is an object holding snapshot state, readable from both
  **(inferred)**. Each sheet needs its own back handlers, since its swipe goes to its own dispatcher.
- **Screen state** can't move between the two. The shell keeps stacked screens as `movableContentOf` so a draft
  survives being covered. Across compositions that wouldn't hold, so a covered sheet has to stay presented
  **(inferred)**.

**What sits above a sheet today would be below it.** The shell draws the runner, pushed screens opened from a sheet,
`RecoveryPrompt` and `ArrivalConfirm` over the sheet, in one composition. CMP attaches dialogs to the
[presentation their own view belongs to][layers], not above other modals. So all four would be behind a native sheet, and each needs
an answer: dismiss first, present it natively too, or host it inside the sheet **(inferred)**.

**Refusing and asking**

| Way | Since | Notes |
| --- | --- | --- |
| [`interactiveDismissDisabled`][idd] | iOS 15 | Blocks the drag silently. Closing from code still works. |
| [`presentationControllerDidAttemptToDismiss`][attempt] with [`isModalInPresentation`][modal] | iOS 13 | UIKit. Tells the host the user tried, so Kettle can show its own dialog. |
| [`dismissalConfirmationDialog`][dcd] | iOS 27 | SwiftUI's own dialog, so its words come from Swift. The docs speak of the window; whether it covers a sheet's drag has to be tried. |

- All three need to know whether the editor is dirty. The navigator learns that only by asking when something
  arrives, so it would have to become observable state.
- **Asking is new behaviour on either sheet.** Today the editors ask only when an arrival would remove them, never on
  back, × or drag.
- A third route exists: presenting a [`UISheetPresentationController`][uisheet] from Kotlin, with no SwiftUI. It is
  still a second composition **(inferred)**.

**Drag against scroll**

- Content that doesn't scroll can be [dragged down to close][whats-new-180] (since 1.8.0). A stall when scrolling inside a native
  sheet, [CMP-9938], is fixed.
- A Compose list isn't a `UIScrollView`, and its [overscroll takes the leftover drag][overscroll]. So pulling down
  from the top of a list probably bounces it instead of closing the sheet, unlike a native list **(inferred)**.
- A native sheet drags from anywhere that doesn't scroll. Kettle allows only the grabber, so an edit isn't lost.

**Detents, keyboard, insets**

- [`presentationDetents`][detents] needs iOS 16; the default is full height. Kettle's sheet has one height, so it needs none.
- The keyboard's inset is measured [when the keyboard's frame changes][keyboard], not while the sheet moves. A fix for geometry changes
  is in 1.13.0 ([#3407]).
- [CMP-10230] (in progress): insets are over-reported when the view isn't full screen. Kettle's sheet screens don't
  pad the status bar, so today it should be harmless **(inferred)**.

### The shared Compose sheet

- Everything above stays as it is on Android: one composition, one stack, one place to ask.
- **A flick on the grabber probably won't close it.** Since 1.12.0, a dragged node that moves with the finger
  reports a release velocity about ten times too small on iOS ([CMP-10830]). Kettle's grabber sits inside the frame
  it moves, so only the quarter-height distance rule would close the sheet **(inferred)**. The runner's sheets have
  the same kind of grabber.
  - The fix is targeted at 1.14.0-alpha01.
  - Until then: set [`isDragNodeOffsetDoubleCountingFixEnabled`][drag-flag] to `false` at start on iOS, the
    issue's workaround, or put the `draggable` on a node that doesn't move.
- VoiceOver can't be told to return to the control that opened the sheet ([CMP-11226], open).

## 4. Insets

[CMP's mapping][insets], unchanged for `commonMain` code:

| `WindowInsets` | On iOS |
| --- | --- |
| `statusBars` | Safe area, top |
| `navigationBars` | Safe area, bottom (home indicator) |
| `ime` | The keyboard's overlap, animated with it |
| `systemBars` | Safe area, all sides |
| `displayCutout` | Safe area on the cutout's side, by orientation |

- So `statusBarsPadding`, `navigationBarsPadding`, `imePadding` and `safeDrawingPadding` work as they are, if the
  SwiftUI side uses [`.ignoresSafeArea()`][ignore] with its default regions, which include the keyboard.
- **A possible double move.** By default CMP also [shifts the whole scene][focus-shift] to keep a focused field above the keyboard.
  The editors already use `imePadding`. `OnFocusBehavior.DoNothing` turns the shift off; try both **(inferred)**.
- [CMP-11277]: `ime` stays 0 if an iPad rotates while the keyboard opens.
- Not in common code: `imeNestedScroll` ([CMP-3694]) and `isImeVisible` ([CMP-9906]). Kettle uses neither.

**Status bar style**

- It isn't part of `WindowInsets`, and the configuration's delegate for it is [deprecated][config]. The way left is a parent
  view controller that overrides [`preferredStatusBarStyle`][status-style], updated from `LocalBarIcons`.
- SwiftUI's `preferredColorScheme` would probably also flip `isSystemInDarkTheme()`, and the runner needs icons that
  differ from the theme **(inferred)**.
- Neither vendor documents whether a controller inside a representable is asked for its style. A UIKit root controller
  that owns the status bar avoids the question **(inferred)**.

## 5. State

- **Nothing in Compose survives the system killing the app** ([CMP-9367], open). Off Android, `SavedState` is an
  [in-memory map][savedstate]. It does cover the view being re-created while the app lives.
- **Restoring the back stack** is host code only. `Navigator.saved()` is a list of strings and `savedIds()` a list
  of longs; the host stores them and calls `restore` before the first composition. Places to keep them:
  - [`@SceneStorage`][scene-storage] (iOS 14+): the least code, but the system decides when it saves, and it goes with the scene.
  - A [state restoration activity][restoration] on the scene: UIKit's way, needing a scene delegate.
  - A small file beside the runner's: Kettle decides when it is written.
- **That matches Android**, which also restores only the back stack. Its activity passes no saved state to Compose,
  so drafts are lost there too.
- The runner's recovery is its own files and doesn't depend on this.
- To test it, iOS's Developer settings have "Fast App Termination" (named in [CMP-9367]).

## 6. Haptics

[`LocalHapticFeedback` on iOS][haptics]:

| Type | UIKit |
| --- | --- |
| `Confirm`, `Reject` | Notification: success, error |
| `LongPress`, `ContextClick` | Medium impact |
| `ToggleOn`, `ToggleOff`, `VirtualKey`, `GestureEnd`, `GestureThresholdActivate` | Light impact |
| `SegmentTick`, `SegmentFrequentTick` | Selection |
| `TextHandleMove` | None |

- The workout editor's reorder uses `LongPress`: medium impact, with no change.
- The runner's `RunnerDevice.buzz()` is the host's to write. `Confirm` is the match by name for Android's `CONFIRM`. The success pattern
  may feel like more than a tick; a light or medium impact is the alternative, and it's a matter of feel **(inferred)**.
- One report of most types doing nothing, [CMP-10932], was declined.

## CMP 1.13

[1.13.0] is out (2026-12-01); 1.14 is in alpha. Its minimum Kotlin fits our 2.4.21. For this work:

- **Text size.** 1.12.2 [reads the system text size][font-scale] but doesn't follow a change while the screen is up
  ([CMP-10365]). 1.13.0 does ([#3306]). Its scale is linear and stops at 1.8, not `UIFontMetrics`' curve.
- **Fixes:** back progress clamped, keyboard insets after geometry changes.
- **Not fixed:** the grabber's flick (1.14.0-alpha01).
- **New bugs:** [CMP-11241], a crash on returning to the app, and [CMP-11276], a dialog closed before its first
  layout. Neither fix is released.

## What the sources couldn't settle: for the prototype (#763)

**Either way**

1. Does the launch screen give way to a drawn first screen, in light, dark and with a pinned scheme?
2. Edge swipe on a pushed screen, a sheet, the runner and a tab's root: let go, cancelled, flicked. Does 10% motion
   feel wrong next to 1:1?
3. A swipe starting on a horizontal scroll, at the edge and just inside it.
4. VoiceOver's escape on each of those, and where focus lands after closing.
5. Status bar icons with a pinned scheme and in the runner, under a SwiftUI root and a UIKit one.
6. The editors with the keyboard up, under both `onFocusBehavior` values.
7. Reduce Motion: are the hard cuts acceptable?
8. Kill the app with Fast App Termination and restore the stack.

**The shared Compose sheet**

9. Flick the grabber with the foundation flag at its default, then `false`. Same for the runner's sheets.

**SwiftUI's `.sheet`**

10. Pull down from the top of a list: does it close or bounce?
11. Ask on dismissal: the UIKit delegate, and iOS 27's dialog. Does the latter cover a drag?
12. A sheet opened from a sheet: does the first one's draft survive?
13. A pushed screen, the runner and `ArrivalConfirm` while a sheet is up.
14. The keyboard and the insets while the sheet is dragged.

**Only on an iPhone:** the haptics.

[#3306]: https://github.com/JetBrains/compose-multiplatform-core/pull/3306
[#3407]: https://github.com/JetBrains/compose-multiplatform-core/pull/3407
[1.13.0]: https://github.com/JetBrains/compose-multiplatform/releases/tag/v1.13.0
[whats-new-110]: https://kotlinlang.org/docs/multiplatform/whats-new-compose-110.html
[whats-new-180]: https://kotlinlang.org/docs/multiplatform/whats-new-compose-180.html
[swiftui]: https://kotlinlang.org/docs/multiplatform/compose-swiftui-integration.html
[lifecycle]: https://kotlinlang.org/docs/multiplatform/compose-lifecycle.html
[launch]: https://developer.apple.com/documentation/bundleresources/information-property-list/uilaunchscreen
[content-pop]: https://developer.apple.com/documentation/uikit/uinavigationcontroller/interactivecontentpopgesturerecognizer
[idd]: https://developer.apple.com/documentation/swiftui/view/interactivedismissdisabled(_:)
[attempt]: https://developer.apple.com/documentation/uikit/uiadaptivepresentationcontrollerdelegate/presentationcontrollerdidattempttodismiss(_:)
[modal]: https://developer.apple.com/documentation/uikit/uiviewcontroller/ismodalinpresentation
[dcd]: https://developer.apple.com/documentation/swiftui/view/dismissalconfirmationdialog(_:shouldpresent:actions:)
[uisheet]: https://developer.apple.com/documentation/uikit/uisheetpresentationcontroller
[detents]: https://developer.apple.com/documentation/swiftui/view/presentationdetents(_:)
[ignore]: https://developer.apple.com/documentation/swiftui/view/ignoressafearea(_:edges:)
[status-style]: https://developer.apple.com/documentation/uikit/uiviewcontroller/preferredstatusbarstyle
[scene-storage]: https://developer.apple.com/documentation/swiftui/scenestorage
[restoration]: https://developer.apple.com/documentation/uikit/uiscenedelegate/staterestorationactivity(for:)
[cuivc]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/window/ComposeUIViewController.ios.kt#L34-L53
[config]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/uikit/ComposeContainerConfiguration.ios.kt#L26-L92
[plist]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/uikit/PlistSanityCheck.ios.kt#L29-L50
[lifecycle-src]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/window/ComposeContainerLifecycleDelegate.ios.kt#L98-L107
[container-saved]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/scene/ComposeContainer.ios.kt#L291-L311
[container-owns]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/scene/ComposeContainer.ios.kt#L216-L289
[first-draw]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/window/ComposeContainerView.ios.kt#L129-L197
[nav-input]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/navigationevent/UIKitNavigationEventInput.ios.kt#L54-L146
[release]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/navigationevent/UIKitNavigationEventInput.ios.kt#L255-L278
[recogniser]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/navigationevent/UIKitNavigationEventInput.ios.kt#L296-L316
[input-views]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/window/InputViews.ios.kt#L272-L330
[escape]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/scene/ComposeSceneMediator.ios.kt#L374-L379
[recomposer]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/scene/ComposeSceneMediator.ios.kt#L231
[focus-shift]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/scene/ComposeSceneMediator.ios.kt#L680-L697
[layers]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/scene/ComposeLayersViewController.ios.kt#L178-L197
[keyboard]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/window/ComposeSceneKeyboardOffsetManager.ios.kt#L96-L128
[insets]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/platform/UIKitWindowInsetsManager.ios.kt#L114-L173
[haptics]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/hapticfeedback/HapticFeedback.ios.kt#L28-L56
[font-scale]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/iosMain/kotlin/androidx/compose/ui/uikit/Extensions.ios.kt#L42-L59
[escape-back]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui/src/skikoMain/kotlin/androidx/compose/ui/navigationevent/BackNavigationEventInput.kt
[progress-handler]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/ui/ui-backhandler/src/jbMain/kotlin/androidx/compose/ui/backhandler/ProgressBackEventHandler.kt
[nav-handler]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/navigationevent/navigationevent/src/commonMain/kotlin/androidx/navigationevent/NavigationEventHandler.kt
[nav-compose]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/navigationevent/navigationevent-compose/src/commonMain/kotlin/androidx/navigationevent/compose/NavigationEventHandler.kt
[direct-input]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/navigationevent/navigationevent/src/commonMain/kotlin/androidx/navigationevent/DirectNavigationEventInput.kt
[savedstate]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/savedstate/savedstate/src/nonAndroidMain/kotlin/androidx/savedstate/SavedState.nonAndroid.kt
[local-context]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/runtime/runtime/src/commonMain/kotlin/androidx/compose/runtime/CompositionLocal.kt#L372-L450
[drag-flag]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/foundation/foundation/src/commonMain/kotlin/androidx/compose/foundation/ComposeFoundationFlags.kt#L176-L184
[overscroll]: https://github.com/JetBrains/compose-multiplatform-core/blob/v1.12.2/compose/foundation/foundation/src/iosMain/kotlin/androidx/compose/foundation/cupertino/CupertinoOverscrollEffect.ios.kt#L223-L253
[res-blocking]: https://github.com/JetBrains/compose-multiplatform/blob/v1.12.2/components/resources/library/src/blockingMain/kotlin/org/jetbrains/compose/resources/ResourceState.blocking.kt
[CMP-10230]: https://youtrack.jetbrains.com/issue/CMP-10230
[CMP-10284]: https://youtrack.jetbrains.com/issue/CMP-10284
[CMP-10365]: https://youtrack.jetbrains.com/issue/CMP-10365
[CMP-10614]: https://youtrack.jetbrains.com/issue/CMP-10614
[CMP-10696]: https://youtrack.jetbrains.com/issue/CMP-10696
[CMP-10830]: https://youtrack.jetbrains.com/issue/CMP-10830
[CMP-10835]: https://youtrack.jetbrains.com/issue/CMP-10835
[CMP-10932]: https://youtrack.jetbrains.com/issue/CMP-10932
[CMP-11074]: https://youtrack.jetbrains.com/issue/CMP-11074
[CMP-11226]: https://youtrack.jetbrains.com/issue/CMP-11226
[CMP-11241]: https://youtrack.jetbrains.com/issue/CMP-11241
[CMP-11262]: https://youtrack.jetbrains.com/issue/CMP-11262
[CMP-11276]: https://youtrack.jetbrains.com/issue/CMP-11276
[CMP-11277]: https://youtrack.jetbrains.com/issue/CMP-11277
[CMP-3694]: https://youtrack.jetbrains.com/issue/CMP-3694
[CMP-8821]: https://youtrack.jetbrains.com/issue/CMP-8821
[CMP-9367]: https://youtrack.jetbrains.com/issue/CMP-9367
[CMP-9906]: https://youtrack.jetbrains.com/issue/CMP-9906
[CMP-9938]: https://youtrack.jetbrains.com/issue/CMP-9938
