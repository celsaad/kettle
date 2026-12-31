package com.casco.kettle.ios

import com.casco.kettle.shell.runner.Cancellable
import com.casco.kettle.shell.runner.RunnerLoop
import kotlinx.cinterop.ExperimentalForeignApi
import platform.darwin.DISPATCH_SOURCE_TYPE_TIMER
import platform.darwin.DISPATCH_TIMER_STRICT
import platform.darwin.DISPATCH_TIME_FOREVER
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.dispatch_async
import platform.darwin.dispatch_queue_create
import platform.darwin.dispatch_resume
import platform.darwin.dispatch_semaphore_create
import platform.darwin.dispatch_semaphore_signal
import platform.darwin.dispatch_semaphore_wait
import platform.darwin.dispatch_source_cancel
import platform.darwin.dispatch_source_create
import platform.darwin.dispatch_source_set_event_handler
import platform.darwin.dispatch_source_set_timer
import platform.darwin.dispatch_suspend
import platform.darwin.dispatch_time

/** The running session's thread (`RunnerLoop`), and its sounds': a serial queue, which can be [stop]ped. */
@OptIn(ExperimentalForeignApi::class)
internal class QueueLoop : RunnerLoop {
    private val queue = dispatch_queue_create("com.casco.kettle.runner", null)

    /** On the main thread only, as [stop] and [start] are: a queue suspended twice has to be resumed twice. */
    private var stopped = false

    override fun post(block: () -> Unit) = dispatch_async(queue, block)

    /**
     * Its delay is time awake: a phone that slept fires it late, which `RunnerSession.catchUp` makes up for.
     * A strict timer, since `dispatch_after` may run a tenth of the delay late, which a countdown is heard to be.
     */
    override fun postDelayed(
        delayMs: Long,
        block: () -> Unit,
    ): Cancellable {
        val timer = dispatch_source_create(DISPATCH_SOURCE_TYPE_TIMER, 0u, DISPATCH_TIMER_STRICT.toULong(), queue)
        val at = dispatch_time(DISPATCH_TIME_NOW, delayMs * NS_PER_MS)
        dispatch_source_set_timer(timer, at, DISPATCH_TIME_FOREVER, 0u)
        dispatch_source_set_event_handler(timer) {
            dispatch_source_cancel(timer)
            block()
        }
        dispatch_resume(timer)
        return Cancellable { dispatch_source_cancel(timer) }
    }

    /**
     * Runs what is posted so far, then nothing more until [start]. Waited for, since iOS may freeze the app as
     * soon as the caller returns, but not for ever: a block can itself wait on a write the main thread holds.
     */
    fun stop() {
        if (stopped) return
        stopped = true
        settle()
        dispatch_suspend(queue)
    }

    /** Waits for what is posted so far, a second at most. Never from the queue itself. */
    fun settle() {
        val done = dispatch_semaphore_create(0)
        post { dispatch_semaphore_signal(done) }
        dispatch_semaphore_wait(done, dispatch_time(DISPATCH_TIME_NOW, SETTLE_MS * NS_PER_MS))
    }

    /** What was posted meanwhile runs, in order. */
    fun start() {
        if (!stopped) return
        stopped = false
        dispatch_resume(queue)
    }
}

private const val NS_PER_MS = 1_000_000L
private const val SETTLE_MS = 1000L
