package com.casco.kettle.ios

import com.casco.kettle.shell.runner.RunnerDevice
import platform.UIKit.UIAccessibilityIsVoiceOverRunning
import platform.UIKit.UIApplication
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle

/** [RunnerDevice] on the phone Kettle runs on. */
internal object IosRunnerDevice : RunnerDevice {
    override fun keepAwake(awake: Boolean) {
        UIApplication.sharedApplication.idleTimerDisabled = awake
    }

    override fun buzz() = UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleMedium).impactOccurred()

    override val screenReaderOn: Boolean get() = UIAccessibilityIsVoiceOverRunning()

    override fun announce(words: String) =
        com.casco.kettle.ios
            .announce(words)
}
