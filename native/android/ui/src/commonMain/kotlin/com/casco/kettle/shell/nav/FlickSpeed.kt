package com.casco.kettle.shell.nav

import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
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
    private var tracker: VelocityTracker? = null

    /** The speed down the screen, in px/s, of the finger that last held the grabber; none if it was cancelled. */
    val downward: Float get() = tracker?.calculateVelocity()?.y ?: 0f

    /** An event over the area, before the grabber in it hears it. */
    fun moved(changes: List<PointerInputChange>) =
        changes.forEach { change ->
            if (change.changedToDownIgnoreConsumed()) fingers[change.id] = VelocityTracker()
            fingers[change.id]?.addPointerInputChange(change)
            if (!change.pressed) fingers -= change.id
        }

    /** An event on the grabber itself, after [moved] heard it. */
    fun held(changes: List<PointerInputChange>) {
        // An up already taken before anything here could: the system's cancel, and no flick.
        if (changes.any { it.changedToUpIgnoreConsumed() && it.isConsumed }) tracker = null
        // A new touch can come with an old one's id on iOS, so a landing is never the holder still there.
        if (changes.any { it.id == holder && it.pressed && !it.changedToDownIgnoreConsumed() }) return
        changes.firstOrNull { it.pressed }?.let {
            holder = it.id
            tracker = fingers[it.id]
        }
    }
}

/** Has [speed] read the fingers in this area, which has to stay still while the sheet inside it moves. */
internal fun Modifier.readsFlick(speed: FlickSpeed) = hears(speed, speed::moved)

/**
 * Has [speed] follow the finger that holds this grabber, since another may rest on the sheet meanwhile. As the
 * drag does, it keeps to the first to land there until that one lifts, then goes to one still down.
 */
internal fun Modifier.holdsFlick(speed: FlickSpeed) = hears(speed, speed::held)

/** On an event's way down, so the parent hears each before the grabber, and both before the drag ends. */
private fun Modifier.hears(
    speed: FlickSpeed,
    event: (List<PointerInputChange>) -> Unit,
) = pointerInput(speed) {
    awaitPointerEventScope { while (true) event(awaitPointerEvent(PointerEventPass.Initial).changes) }
}
