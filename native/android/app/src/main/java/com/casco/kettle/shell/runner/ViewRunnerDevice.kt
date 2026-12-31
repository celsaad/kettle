package com.casco.kettle.shell.runner

import android.content.Context
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.accessibility.AccessibilityManager

/** [RunnerDevice] through the window [view] is in. */
internal class ViewRunnerDevice(
    private val view: View,
) : RunnerDevice {
    override fun keepAwake(awake: Boolean) {
        view.keepScreenOn = awake
    }

    override fun buzz() {
        view.performHapticFeedback(ADVANCE_HAPTIC)
    }

    override val screenReaderOn: Boolean
        get() {
            val manager = view.context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            return manager?.isTouchExplorationEnabled == true
        }

    override fun announce(words: String) {
        // Deprecated from API 36 for live regions, which speak a node's own changing text; this
        // sentence is on no node, and a hidden one for it would be one more stop to swipe past.
        @Suppress("DEPRECATION")
        view.announceForAccessibility(words)
    }
}

/** CONFIRM is the medium tick from 30; below it, the closest the platform has. */
private val ADVANCE_HAPTIC =
    if (Build.VERSION.SDK_INT >=
        Build.VERSION_CODES.R
    ) {
        HapticFeedbackConstants.CONFIRM
    } else {
        HapticFeedbackConstants.VIRTUAL_KEY
    }
