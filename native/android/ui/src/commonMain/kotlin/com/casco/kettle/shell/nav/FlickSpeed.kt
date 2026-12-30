package com.casco.kettle.shell.nav

import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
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
    /** Every finger down in the area, since which one takes the grabber is only known below it. */
    private val fingers = mutableMapOf<PointerId, VelocityTracker>()
    private var holder: PointerId? = null
    private var held: VelocityTracker? = null

    /** The speed down the screen, in px/s, of the finger that last held the grabber; none if it was cancelled. */
    val downward: Float get() = held?.calculateVelocity()?.y ?: 0f

    /** Reads the fingers in the area this is on, which has to stay still while the sheet inside it moves. */
    fun read(area: Modifier): Modifier =
        area.pointerInput(this) {
            awaitPointerEventScope {
                while (true) {
                    // On the way down to the grabber, so the speed is known by the time its drag ends.
                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { change ->
                        if (change.changedToDownIgnoreConsumed()) fingers[change.id] = VelocityTracker()
                        fingers[change.id]?.addPointerInputChange(change)
                        if (!change.pressed) fingers -= change.id
                    }
                }
            }
        }

    /**
     * Follows the finger that holds [grabber], since another may rest on the sheet meanwhile. As the drag does,
     * it keeps to the first to land there until that one lifts, then goes to one still down.
     */
    fun grab(grabber: Modifier): Modifier =
        grabber.pointerInput(this) {
            awaitPointerEventScope {
                while (true) {
                    val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                    // An up already taken before anything here could: the system's cancel, and no flick.
                    if (changes.any { it.changedToUpIgnoreConsumed() && it.isConsumed }) held = null
                    // A new touch can come with an old one's id on iOS, so a landing is never the holder still there.
                    if (changes.any { it.id == holder && it.pressed && !it.changedToDownIgnoreConsumed() }) continue
                    changes.firstOrNull { it.pressed }?.let {
                        holder = it.id
                        held = fingers[it.id]
                    }
                }
            }
        }
}
