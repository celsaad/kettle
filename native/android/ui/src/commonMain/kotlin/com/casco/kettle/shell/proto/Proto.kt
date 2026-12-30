// PROTOTYPE for #763. Throwaway: never merged. The switches the shell's marked lines read.
package com.casco.kettle.shell.proto

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.casco.kettle.shell.nav.Navigator
import com.casco.kettle.shell.nav.StackEntry

object Proto {
    /** Off: Kettle's own Compose sheet. On: Apple's, each presented by UIKit with its screen inside. */
    var appleSheets by mutableStateOf(false)

    /** Off: Android's edge swipe (a nudge, sheets shrink). On: the page follows the finger, sheets ignore it. */
    var iphoneSwipe by mutableStateOf(true)

    /** What the last hand did, for the floating bar. */
    var note by mutableStateOf("")

    /** The editor being asked about before it closes, for Kettle's own dialog. */
    var asking by mutableStateOf<StackEntry?>(null)
}

/** Back, asking first where the top holds unsaved changes. True when it went or there was nothing to hold. */
fun Navigator.protoBack(): Boolean {
    val top = entries.lastOrNull()
    if (top != null && protoUnsaved(top.id) != null) {
        Proto.asking = top
        return false
    }
    back()
    return true
}
