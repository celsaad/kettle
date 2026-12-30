package com.casco.kettle.shell.nav

import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange

/**
 * How fast a finger dragging a sheet by its grabber moves, read where the sheet doesn't: a grabber's own
 * drag measures against the sheet it is moving, which goes with the finger, and on iOS a flick then read
 * as no speed at all and never closed anything (CMP-10830, #770).
 */
@Stable
internal class FlickSpeed {
    private val tracker = VelocityTracker()
    private var finger: PointerId? = null

    /** The last finger's speed down the screen, in px/s. */
    val downward: Float get() = tracker.calculateVelocity().y

    /** Reads the fingers in the area this is on, which has to stay still while the sheet inside it moves. */
    fun read(area: Modifier): Modifier =
        area.pointerInput(this) {
            awaitPointerEventScope {
                while (true) {
                    // On the way down to the grabber, so the speed is known by the time its drag ends.
                    val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                    changes.singleOrNull()?.takeIf { it.changedToDownIgnoreConsumed() }?.let { finger = it.id }
                    changes.firstOrNull { it.id == finger }?.let(tracker::addPointerInputChange)
                }
            }
        }
}
