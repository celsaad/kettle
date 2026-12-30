package com.casco.kettle.shell.runner

import com.casco.kettle.domain.RunnerCue
import com.casco.kettle.domain.Session
import com.casco.kettle.shell.system.ShellLog
import com.casco.kettle.storage.listFileNames

/**
 * [RunnerLoop] on a virtual clock: a post runs at once, a delayed one when [advanceBy] reaches it.
 * [now] is the wall clock the runner reads, so a test moves both together.
 */
internal class FakeRunnerLoop(
    var now: Long = T0,
) : RunnerLoop {
    private class Pending(
        val at: Long,
        val block: () -> Unit,
    ) {
        var cancelled = false
    }

    private val pending = mutableListOf<Pending>()

    val scheduled: Int get() = pending.count { !it.cancelled }

    private val held = mutableListOf<() -> Unit>()
    private var holding = false

    override fun post(block: () -> Unit) {
        if (holding) held += block else block()
    }

    /**
     * Queues every post until [flushHeld], as the runner's thread does with one sent from the main thread
     * while a timer's block is due ahead of it. Timers still fire on [advanceBy].
     */
    fun hold() {
        holding = true
    }

    fun flushHeld() {
        holding = false
        held.toList().also { held.clear() }.forEach { it() }
    }

    override fun postDelayed(
        delayMs: Long,
        block: () -> Unit,
    ): Cancellable {
        val entry = Pending(now + delayMs, block)
        pending += entry
        return Cancellable { entry.cancelled = true }
    }

    /** Loses every timer not yet run, as one end wake was lost on a device (#306), leaving the clock alone. */
    fun dropPending() = pending.clear()

    fun advanceBy(ms: Long) {
        val end = now + ms
        while (true) {
            val next = pending.filter { !it.cancelled && it.at <= end }.minByOrNull { it.at } ?: break
            pending -= next
            now = next.at
            next.block()
        }
        now = end
    }
}

/** The session's effects with nothing behind them but [writeSession], [stateFile], [sounds] and [adopt]. */
internal fun testEffects(
    stateFile: RunnerStateFile,
    writeSession: (Session) -> Unit,
    sounds: CueSounds = SILENT,
    backUp: () -> Unit = {},
    adopt: (exerciseId: String, weightKg: Double) -> Unit = { _, _ -> },
) = RunnerEffects(
    writeSession = writeSession,
    onSessionWritten = {},
    stateFile = stateFile,
    sounds = sounds,
    alerts = StepAlerts(post = {}, cancel = {}, postIdleEnd = {}),
    backUp = backUp,
    adopt = adopt,
    log = NO_LOG,
)

/** A log nobody reads. */
internal val NO_LOG = ShellLog { _, _, _ -> }

private val SILENT =
    object : CueSounds {
        override fun on() = false

        override fun play(cue: RunnerCue) = Unit
    }

/** Whether a state file has been written and not since deleted, for whichever session. */
internal fun RunnerStateFile.written(): Boolean = listFileNames(dir).any { sessionIdOfStateFile(it) != null }
