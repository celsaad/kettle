package com.casco.kettle.shell.files

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The write gate the editors share (#612): one write in flight at a time, and none once a closing
 * write has landed. The editors keep their drafts, validation, delete policy and how they word a
 * refusal; this keeps only when a tap may write. [R] is the editor's refusal, whatever it words.
 *
 * [closed] is needed past the close itself, which is not instant: the sheet animates out, and
 * `rememberCloseThis` falls back to `back()`, so a second close would pop the screen under the sheet.
 * Meanwhile a Save after a Delete would write the deleted item back, and Program's `deleted`, which
 * closes the stack past its detail, isn't idempotent.
 *
 * Pure Kotlin and coroutines, with no Compose state and nothing of Android's, so it can move to common
 * code unchanged. Confined to the main thread, like the editors that create it from their
 * composition's scope.
 */
internal class EditorWrites<R : Any>(
    private val scope: CoroutineScope,
) {
    private var writing = false

    /** Set once, by a closing write that landed unrefused, and never cleared. */
    var closed = false
        private set

    /**
     * One slot: a later tap replaces an earlier one, which is the newer intent. Taken behind any write,
     * but run only once that write lands unrefused, and past a closing one [closed] drops it.
     */
    private var queued: (() -> Unit)? = null

    /**
     * [action] now; or once a write that won't close lands unrefused; never behind one that will, after
     * one has closed, or after a refusal. Behind a closing write, a tap is a double tap, or a Save after
     * a Delete; behind a refusal, the follow-up would replace the reason before it was read.
     */
    fun whenFree(action: () -> Unit) {
        if (closed) return
        if (writing) {
            queued = action
            return
        }
        action()
    }

    /**
     * Starts [write] unless one is in flight or the editor has closed. NonCancellable once started: a
     * write that lands is shown only by the call that made it, so one cut off after the disk would leave
     * the old file on screen, and the sheet closing cancels its scope. [done] gets the refusal, or null
     * once it landed; a landed [closes] write sets [closed] before [done] runs. [done] runs inside the
     * same NonCancellable span, so what follows a landed write (Program's log carry) isn't cut off by the
     * close it makes.
     *
     * ATOMIC, a delicate API because its body runs even once cancelled, which here is the point: the body
     * is NonCancellable throughout.
     */
    @OptIn(DelicateCoroutinesApi::class)
    fun write(
        closes: Boolean,
        write: suspend () -> R?,
        done: suspend (R?) -> Unit,
    ) {
        if (closed || writing) return
        writing = true
        // Atomic, so a write launched just before the scope is cancelled still starts: the tap that made
        // it has already been taken, and a write that never ran would leave the gate held.
        scope.launch(start = CoroutineStart.ATOMIC) {
            withContext(NonCancellable) {
                val refused = write()
                if (refused == null && closes) closed = true
                done(refused)
                // Held until [done] has finished, so a tap while a suspending [done] runs queues behind it
                // rather than starting a write in the middle of it.
                writing = false
                val next = queued
                queued = null
                // Dropped after a refusal: the reason would be replaced before it was read, and a retry is
                // one tap.
                if (refused == null && next != null) whenFree(next)
            }
        }
    }
}
