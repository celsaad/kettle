package com.casco.kettle.shell.runner

import android.os.Handler

/**
 * [RunnerLoop] on a `HandlerThread`'s looper. Its delays are on the uptime clock, which stops while
 * the CPU sleeps; the service holds a partial wake lock for the session, which is what keeps it
 * counting, and the engine reads the time from `elapsedRealtime()` anyway, so a late firing still
 * reads the right moment.
 */
class HandlerLoop(
    private val handler: Handler,
) : RunnerLoop {
    override fun post(block: () -> Unit) {
        handler.post(block)
    }

    override fun postDelayed(
        delayMs: Long,
        block: () -> Unit,
    ): Cancellable {
        val runnable = Runnable(block)
        handler.postDelayed(runnable, delayMs)
        return Cancellable { handler.removeCallbacks(runnable) }
    }
}
