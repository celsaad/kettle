package com.casco.kettle.shell.runner

/** A scheduled block that hasn't run, which [cancel] stops from running. */
fun interface Cancellable {
    fun cancel()
}

/**
 * The one thread the running session lives on (#305): every command, timer firing and catch-up is a
 * block on it, one after another, so none of them can interleave with another and see half a
 * transition. An interface so a test runs it on a virtual clock.
 */
interface RunnerLoop {
    fun post(block: () -> Unit)

    fun postDelayed(
        delayMs: Long,
        block: () -> Unit,
    ): Cancellable
}
