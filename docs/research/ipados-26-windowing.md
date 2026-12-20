# Research: how iPadOS 26 windowing treats a portrait-locked app

> Throwaway research note for #658 (child of map #656). Lives only on the
> `research/ipados-26-windowing` branch and is never merged. Facts with sources; the only opinion
> is the short "Implications for Kettle" list at the end. Gathered 2026-12-20, when iOS/iPadOS 27
> (WWDC26) is current. M8 will build with the iOS 27 SDK, so 27's behaviour is included next to 26's.

**Question (from #658).** On iPadOS 26, does an app that declares portrait-only orientation still
get it on iPad, or does the new windowing (and Stage Manager) resize it freely? What is the
smallest window an app can be given? What do `supportsTablet` and `UIRequiresFullScreen` still mean?
How does Compose Multiplatform, at the version the planned iOS app would use, report window size and
size class on iPad?

## Short answer

- **Portrait-only is no longer a lock on iPad.** Apple deprecated `UIRequiresFullScreen`, the only
  documented opt-out of resizing, in iPadOS 26. Uploading a portrait-only iPad app now gets the
  warning "Support for all orientations will soon be required", and Apple's DTS ties that warning
  to the deprecation. In iOS/iPadOS 27 Apple says outright that supported orientations are "a
  preference" that is "ignored when your app is running in a resizable environment".
- **With `UIRequiresFullScreen` still set, iPadOS 26 scales the app instead of resizing it.** In
  Windowed Apps mode or Stage Manager, the system keeps the scene at one size, shows it next to
  other apps rather than full screen, scales it when it is resized, and doesn't visually rotate it.
  Built with the iOS 27 SDK, the same key gives *discrete* resizing instead: the scene snaps to the
  new size when the drag ends, and supported orientations are honoured.
- **Apple publishes no minimum window size.** An app can ask for one through
  `UIWindowScene.sizeRestrictions.minimumSize`, which Apple's own example sets to a 500pt width. It
  is a preference: the property can be `nil`, and rotation can override it. The HIG shows iPad
  windows at compact width × compact height, so design for that.
- **`prefersInterfaceOrientationLocked` (iOS 26+) is a temporary lock, not a replacement.** The
  system considers it only while the scene is centred, as big as the screen and not covered, and
  Apple says it may not honour it.
- **`supportsTablet` was Expo's key and disappeared with React Native.** The native equivalent is
  Xcode's `TARGETED_DEVICE_FAMILY`, which writes `UIDeviceFamily`. Leaving it off doesn't keep a
  fixed iPhone-sized app on iPad any more: from iOS 27 an iPhone-only app on iPad is "fully
  resizable like any other iPad app", though it keeps the phone idiom. I couldn't confirm from a
  primary source what iPadOS 26 itself does with iPhone-only apps in Windowed Apps mode.
- **Compose Multiplatform reports the UIWindow's size in points, used as dp.** The target is CMP
  1.12.x: the repo's Compose BOM 2026.09.00 is Jetpack Compose UI 1.12.1, which CMP 1.12.2 is
  built on. On iOS, `LocalWindowInfo.current.containerDpSize` is the hosting `UIWindow`'s `bounds`
  in points, because the density is the screen's `scale`. It updates on layout and animates through
  `viewWillTransitionToSize`. `currentWindowAdaptiveInfoV2()` (material3-adaptive) builds the size
  class from that size, so Android's 600/840dp width and 480/900dp height breakpoints apply to iPad
  points without change. UIKit's own size classes aren't used.

## 1. Orientation and resizing

### `UIRequiresFullScreen`, deprecated in iPadOS 26

The key's reference page marks it **deprecated in iOS/iPadOS 26.0** and describes the
compatibility mode it now gives
([UIRequiresFullScreen](https://developer.apple.com/documentation/bundleresources/information-property-list/uirequiresfullscreen)):

> In iPadOS 26 and later on an iPad that supports the Windowed Apps multitasking mode, or in iPadOS
> 16 or later on an iPad that supports Stage Manager, the system:
> - Maintains a consistent scene size for your app, but doesn't present your app's scene full screen
> - Allows your app's scene to be on screen with other apps' scenes
> - Scales your app's presentation when the user resizes it, rather than changing the size of your
>   app's scene
> - Consults the supported interface orientations of your app and adjusts the interface orientation
>   of your scene accordingly, but doesn't visually rotate your scene

In iPadOS 18 and earlier with Split View & Slide Over, the same key meant full screen, no sharing,
no resizing, and a visual rotation to a supported orientation. The page goes on: "Opting out of iPad
multitasking and dynamic resizing is deprecated. Use a combination of `UISceneSizeRestrictions` and
`prefersInterfaceOrientationLocked` to replace some of the behaviors of `UIRequiresFullScreen`."

WWDC25 session 282, *Make your UIKit app more flexible*
([video](https://developer.apple.com/videos/play/wwdc2025/282/)): "UIRequiresFullscreen is
deprecated and will be ignored in a future release. Apps that are adaptable do not need this key,
and should remove it." Also, for apps built with the iOS 26 SDK: "The system will no longer scale or
letterbox your app's UI for a new screen size."

### iOS/iPadOS 27: discrete resizing, and orientation as a preference

[TN3192: Migrating your app from the deprecated UIRequiresFullScreen key](https://developer.apple.com/documentation/technotes/tn3192-migrating-your-app-from-the-deprecated-uirequiresfullscreen-key)
(revised 2026-10-09):

> Starting in iOS 27 and iPadOS 27, `UIRequiresFullScreen` no longer opts your app out of resizing
> on either platform. Instead, the system resizes your app's scene discretely. This behavior applies
> when you build your app with the iOS 27 SDK or later and set `UIRequiresFullScreen` to `YES` […]

> Even with discrete resizing, the system still determines your scene's supported interface
> orientations by comparing the orientations your app declares […] against the orientations the
> device itself supports.

TN3192 also says that from iOS/iPadOS 27 a launch screen is required for App Store submission.
`UIRequiresFullScreenIgnoredStartingWithVersion` (iOS 26.2+) lets an app keep the old key for
earlier systems
([reference](https://developer.apple.com/documentation/bundleresources/information-property-list/uirequiresfullscreenignoredstartingwithversion)).

WWDC26 session 278, *Modernize your UIKit app*
([video](https://developer.apple.com/videos/play/wwdc2026/278/)):

> In iOS 27, an app's supported interface orientation is a preference provided to the system. It
> will be ignored when your app is running in a resizable environment. You should not consider
> interface orientation for any layout calculations.

> UIRequiresFullscreen is honored on iPhone in resizable environments starting in iOS 27. […] it
> enables discrete resizing that honors your supported interface orientations.

The same session: "UIScene lifecycle is now required when building with the latest SDKs. Without
it, your application will no longer launch."

### A portrait-only app *without* `UIRequiresFullScreen`

- UIKit's `supportedInterfaceOrientations` page still carries the old rule: "If your app supports
  multitasking, the system doesn't call this method […] because multitasking apps must support all
  orientations. You can opt out of multitasking by enabling Requires full screen on your iOS target
  or by not declaring support for all possible orientations within the `Info.plist` file."
  ([reference](https://developer.apple.com/documentation/uikit/uiviewcontroller/supportedinterfaceorientations))
- Uploads are now warned off that second route. An iPad app that declares only some orientations
  gets "Update the Info.plist: Support for all orientations will soon be required." at
  upload/validation. In a reply on the developer forums, Apple DTS said: "This warning is triggered
  on iPadOS 26 with the deprecation of the `UIRequiresFullScreen` key. Apps are strongly encouraged
  to support dynamic resizing as the compatibility mode will be removed in future releases."
  ([forum thread 810952](https://developer.apple.com/forums/thread/810952), DTS reply, March 2026)
- **Not confirmed from a primary source:** exactly what iPadOS 26 does at runtime with an app that
  declares portrait-only and has no `UIRequiresFullScreen`. Developers on the forums report both
  directions: portrait-only apps shown in landscape, and landscape-only apps shown in portrait when
  the device's orientation lock is off
  ([811216](https://developer.apple.com/forums/thread/811216),
  [801140](https://developer.apple.com/forums/thread/801140)). Those are reports, not Apple
  statements. The Phase 1 simulator check in `docs/ios-plan.md` is the way to see it.
- The HIG answers the design question whatever the runtime does: "Even if your app is locked to a
  certain orientation, such as a landscape-only game, it's still important to ensure your interface
  resizes well to provide the best experience across devices and window sizes."
  ([HIG: Layout](https://developer.apple.com/design/human-interface-guidelines/layout))

### `prefersInterfaceOrientationLocked`: the temporary lock

iOS/iPadOS 26.0+
([reference](https://developer.apple.com/documentation/uikit/uiviewcontroller/prefersinterfaceorientationlocked)).
The system considers locking only when:

> The scene is centered on the screen · The scene is the same size as the screen · The scene is not
> occluded by another scene

"The system continuously monitors the state and when the app no longer satisfies the requirements,
it disables the interface orientation lock." TN3192: "The system does not guarantee that the
`prefersInterfaceOrientationLocked` preference will be honored." Apple's own examples are a driving
game while steering and a camera during capture. It locks the *current* orientation; it can't force
portrait.

### Windowing modes, from the user's side

- HIG [Windows](https://developer.apple.com/design/human-interface-guidelines/windows), iPadOS:
  windows are either **Full screen** (switch between them in the app switcher) or **Windowed**
  ("People can freely resize app windows"). The user picks in Settings › Multitasking & Gestures.
- HIG [Multitasking](https://developer.apple.com/design/human-interface-guidelines/multitasking):
  "Apps don't control multitasking configurations or receive any indication of the ones that people
  choose." Apple's support article says windowed apps "must be turned on" in Settings, and that
  Slide Over came back in iPadOS 26.2
  ([Multitask on iPad with iPadOS 26](https://support.apple.com/en-us/125309)). Which mode is the
  default on which iPad model wasn't confirmed from a primary source.
- WWDC25 session 208, *Elevate the design of your iPad app*
  ([video](https://developer.apple.com/videos/play/wwdc2025/208/)): "Every app that supports
  multitasking now shows a handle in the bottom right corner." Window controls sit at the leading
  edge of the toolbar, and apps not updated for iPadOS 26 get a compatibility safe area above the
  toolbar instead.

## 2. The smallest window

- **No system minimum is published.** None of the HIG (Layout, Windows, Multitasking), TN3192,
  WWDC25 sessions 208 and 282, WWDC26 session 278, or the `UISceneSizeRestrictions` reference gives
  a number for the smallest iPad window. **Unconfirmed**; measure it in the simulator.
- **An app can request one.**
  [`UIWindowScene.sizeRestrictions`](https://developer.apple.com/documentation/uikit/uiwindowscene/sizerestrictions)
  is "The minimum and maximum size of the app's windows". "If the value of this property is `nil`,
  the system doesn't allow you to set window size restrictions."
  [`UISceneSizeRestrictions`](https://developer.apple.com/documentation/uikit/uiscenesizerestrictions):
  "The system provides this object only when it supports variable-sized windows." Apple's example in
  TN3192 and WWDC25 282 sets `minimumSize.width = 500.0`, described as "a preferred minimum width".
  TN3192: it "does not prohibit other resizing behavior like rotation", and after a rotation the
  system "will re-evaluate the size restrictions against the scene's new bounds".
- **Every size-class combination happens on iPad.** HIG Layout: "Depending on their environment,
  iOS and iPadOS apps can exist in every combination of size classes." Its iPad illustrations
  include "Compact width, compact height". Also: "windows can be very wide and short or tall and
  narrow."
- Apple's guidance on picking a minimum: don't require "a width that limits the number of columns
  that can be displayed" (WWDC25 282). The visionOS section of HIG Layout puts it more bluntly:
  "don't use minimum and maximum sizes as a way to prevent resizing."

## 3. `supportsTablet` and `UIRequiresFullScreen` today

- **`supportsTablet`** was an `app.json` key in Expo. It isn't an Apple key, and the Expo project
  left with React Native at M7. The native setting is Xcode's **Targeted Device Families**
  (`TARGETED_DEVICE_FAMILY`), from which "The build system […] set[s] the correct value for the
  `UIDeviceFamily` key"
  ([Build settings reference](https://developer.apple.com/documentation/xcode/build-settings-reference)).
  `1` is iPhone, `1,2` is iPhone and iPad.
- **iPhone-only on iPad, from iOS 27:** "an iPhone-only app running on iPad will be fully resizable
  like any other iPad app", and "it will still run under the phone user interface idiom. Stop
  checking the user interface idiom for any layout decisions in your code." (WWDC26 278). So
  shipping iPhone-only no longer keeps a fixed-size app on iPad either. It saves the iPad listing
  and screenshots, not the layouts.
- **iPhone-only on iPadOS 26:** no Apple document found that describes it under Windowed Apps.
  **Unconfirmed.**
- **`UIRequiresFullScreen`:** deprecated. On iPadOS 26 it gives the scaled, fixed-size compatibility
  mode quoted above. Built with the iOS 27 SDK it gives discrete resizing. Apple says it "will be
  ignored in a future release". It isn't a way to keep a phone layout on iPad.

## 4. Compose Multiplatform: window size and size class on iPad

### Which version

The repo pins no CMP artifact yet (`native/android/gradle/libs.versions.toml`). It caps Kotlin
(2.4.21) and the Compose BOM (2026.09.00) at "no newer than stable Compose Multiplatform supports"
(#345). BOM 2026.09.00 resolves `androidx.compose.ui:ui` and `foundation` to **1.12.1** and
`material3` to 1.4.0
([the BOM's POM on Google Maven](https://dl.google.com/android/maven2/androidx/compose/compose-bom/2026.09.00/compose-bom-2026.09.00.pom)).
CMP **1.12.2** is the release "based on" Jetpack UI/Foundation 1.12.1, with
`org.jetbrains.compose.material3.adaptive:adaptive*:1.3.0` (= Jetpack Material3 Adaptive 1.3.0) and
`org.jetbrains.androidx.window:window-core:1.5.1`
([What's new in Compose Multiplatform 1.12](https://kotlinlang.org/docs/multiplatform/whats-new-compose-112.html)).
CMP 1.13.0 has been stable since 1 December 2026, on Jetpack 1.13.0 and adaptive 1.4.0-alpha01
([What's new in 1.13](https://kotlinlang.org/docs/multiplatform/whats-new-compose-113.html),
[releases](https://github.com/JetBrains/compose-multiplatform/releases)). The code quoted below is
from the `v1.12.2` tag of
[JetBrains/compose-multiplatform-core](https://github.com/JetBrains/compose-multiplatform-core).
Neither release's notes mention iPadOS 26 windowing, `UIRequiresFullScreen`, or size classes.

### What it reports

- **`LocalWindowInfo` is the `UIWindow`'s bounds.** In
  `compose/ui/ui/src/iosMain/.../platform/PlatformWindowContext.ios.kt`:

  ```kotlin
  fun updateWindowContainerSize() {
      if (isAnimating) return
      val windowContainer = window ?: return
      val size = windowContainer.bounds.toDpRect().size
      val sizeInPx = size.toSize(windowContainer.density).roundToIntSize()
      _windowInfo.containerSize = sizeInPx
      _windowInfo.containerDpSize = size
  }
  ```

  `window` is the `UIWindow` the Compose view is attached to (`ComposeContainer.ios.kt` sets
  `windowContext.window = window` on attach), and `ComposeContainer.onLayoutSubviews()` calls
  `updateWindowContainerSize()`. So it tracks the window's size, **not** the size of the Compose
  view inside it.
- **1 dp = 1 pt.** `UIView.density` (`uikit/Extensions.ios.kt`) is
  `Density(density = screen.scale, fontScale = <map of UIContentSizeCategory>)`. A UIKit point is
  one Compose dp, so a size in iPad points can be read directly as Android dp.
- **Rotation and resizing animate.** `ComposeHostingViewController.viewWillTransitionToSize(...)`
  calls `updateInterfaceOrientationState()`. For a transition with a duration, it then lerps
  `containerSize`/`containerDpSize` from the old size to the new one frame by frame, or cross-fades
  when UIKit interop views are present.
- **The size class is built from that size.** material3-adaptive's common
  `WindowAdaptiveInfo.kt` (the same in CMP and Jetpack):

  ```kotlin
  fun currentWindowAdaptiveInfoV2(): WindowAdaptiveInfo =
      currentWindowAdaptiveInfo(supportLargeAndXLargeWidth = true)

  fun currentWindowAdaptiveInfo(supportLargeAndXLargeWidth: Boolean = false): WindowAdaptiveInfo {
      val windowSize =
          with(LocalDensity.current) { LocalWindowInfo.current.containerSize.toSize().toDpSize() }
      return WindowAdaptiveInfo(
          windowSizeClass = if (supportLargeAndXLargeWidth) WindowSizeClass.computeFromDpSizeV2(windowSize)
                            else WindowSizeClass.computeFromDpSize(windowSize),
          windowPosture = calculatePosture(),
      )
  }
  ```

  The non-Android `calculatePosture()` returns a default `Posture` ("Postures and hinges are relevant
  to android devices only"). `currentWindowSize()`/`currentWindowDpSize()` are deprecated in favour
  of `LocalWindowInfo`.
- **The breakpoints are Android's**, from `androidx.window`'s `WindowSizeClass`
  ([Use window size classes](https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes)).
  Width: compact < 600dp ≤ medium < 840dp ≤ expanded < 1200dp ≤ large < 1600dp ≤ extra-large.
  Height: compact < 480dp ≤ medium < 900dp ≤ expanded. JetBrains documents the same API for CMP
  (`currentWindowAdaptiveInfoV2().windowSizeClass`,
  `isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND)`) in
  [Adaptive layouts](https://kotlinlang.org/docs/multiplatform/compose-adaptive-layouts.html), which
  currently quotes the 1.13 artifact (`adaptive:1.4.0-alpha01`).
- **UIKit's size classes are not used.** Nothing in this path reads
  `UITraitCollection.horizontalSizeClass`. A Compose screen sees the four-group model the map
  already uses (compact, short, medium, wide), not Apple's compact/regular. The JetBrains docs say
  nothing about iOS behaviour here; the above comes from the source.

## Implications for Kettle

Opinion, for #662 and the map's iPad recommendation:

1. **A portrait-only iPad app isn't available.** iPadOS 26 deprecated the opt-out. With iOS 27 and
   the iOS 27 SDK, orientation is a preference that resizable environments ignore, and even an
   iPhone-only build is resizable on iPad. So the iPad question isn't whether Kettle can avoid
   adaptive layouts on iPad. It's only whether to list iPad (`TARGETED_DEVICE_FAMILY = 1,2`) and pay
   for the screenshots and the share-sheet popover anchor (`docs/ios-plan.md` §2.6).
2. **The Android adaptive work carries over as is.** CMP reports the iPad window in points as dp,
   and `currentWindowAdaptiveInfoV2()` uses the same 600/840/480 breakpoints, so a layout chosen by
   size group on Android is chosen the same way on iPad. The map's "nothing branches on is-this-a-
   tablet" rule is exactly what WWDC26 278 asks for ("Stop checking the user interface idiom").
3. **Size groups follow the window, not the view.** In the SwiftUI `.sheet` island chosen in #345,
   `LocalWindowInfo` reports the whole window, not the sheet. A sheet that adapts to its own width
   needs `BoxWithConstraints` (or similar), not the window size class.
4. **Plan for compact × compact on iPad.** No minimum is guaranteed, so the "short" group (under
   480dp tall) is reachable on iPad too. `sizeRestrictions.minimumSize` can request a floor, at most
   a phone width (≈ 360–400pt), but it's best-effort and can be `nil`.
5. **Don't use `prefersInterfaceOrientationLocked` for the runner.** It works only full screen, it
   isn't guaranteed, and it locks the current orientation rather than forcing portrait.
6. **Still open, for the Phase 1 simulator check:** what iPadOS 26 does at runtime with a
   portrait-only app that has no `UIRequiresFullScreen`, the real smallest window, and how
   iPhone-only apps behave in iPadOS 26's Windowed Apps mode.
