package com.casco.kettle.shell.runner

import com.casco.kettle.domain.RunnerCue
import com.casco.kettle.domain.RunnerEffect
import com.casco.kettle.domain.RunnerSnapshot
import com.casco.kettle.domain.Session
import com.casco.kettle.shell.files.SessionWrites
import com.casco.kettle.shell.files.Stamped
import com.casco.kettle.shell.system.ShellLog
import kotlinx.coroutines.runBlocking

/** The session's sounds, and whether the user has them on (`sessionSounds`), asked at each cue. */
interface CueSounds {
    fun on(): Boolean

    fun play(cue: RunnerCue)
}

/**
 * Carries out the engine's effects (#305), in the order it returns them, on the runner's thread. The
 * service is the running session's only writer, of its session file and its state file both (#295).
 *
 * - [writeSession] is `:shared`'s atomic write, taken under [SessionWrites] so a screen's session write
 *   can't interleave, then [onSessionWritten] hands the screens the session, stamped, to show (#324).
 * - [sounds]' preference is read at each cue, so a toggle mid-session applies on the next one (#296).
 * - [backUp] starts the finish backup, which the caller runs off this thread.
 * - [adopt] hands a logged pick's load to the library (#410), which writes it off this thread: the
 *   engine decides it, so a set logged from the session card adopts as one logged on the phone does.
 *
 * Each effect is tried on its own: one that throws is logged and the rest still run, so a disk that
 * refuses the session file still gets the state file, and the clock keeps going (#297).
 */
@Suppress("LongParameterList") // one adapter per kind of RunnerEffect, each a test's to replace
class RunnerEffects(
    private val writeSession: (Session) -> Unit,
    private val onSessionWritten: (Stamped<Session>) -> Unit,
    private val stateFile: RunnerStateFile,
    private val sounds: CueSounds,
    val alerts: StepAlerts,
    private val backUp: () -> Unit,
    private val adopt: (exerciseId: String, weightKg: Double) -> Unit,
    val log: ShellLog,
) {
    /** [effects] from one transition, with [after], the snapshot it left. */
    fun carryOut(
        effects: List<RunnerEffect>,
        after: RunnerSnapshot,
    ) {
        val alerted = effects.any { it is RunnerEffect.StepEnded }
        for (effect in effects) guarded { carryOut(effect, after, alerted) }
    }

    /** A cue from outside a transition: the count-in's, which share the one sound path (#297). */
    fun cue(cue: RunnerCue) = guarded { if (sounds.on()) sounds.play(cue) }

    /** A debounced state-file write, now: the runner has left the screen. */
    fun flushState() = guarded { stateFile.flush() }

    private inline fun guarded(block: () -> Unit) {
        try {
            block()
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            // Any failure, not just the disk's: the session outlives a bug in one effect (#297).
            log.warn(TAG, "An effect failed; the session runs on", e)
        }
    }

    private fun carryOut(
        effect: RunnerEffect,
        after: RunnerSnapshot,
        alerted: Boolean,
    ) {
        when (effect) {
            is RunnerEffect.WriteSession -> {
                val written =
                    runBlocking {
                        SessionWrites.write {
                            writeSession(effect.session)
                            effect.session
                        }
                    }
                onSessionWritten(written)
            }

            is RunnerEffect.PlayCue -> {
                if (sounds.on()) sounds.play(effect.cue)
            }

            is RunnerEffect.StepEnded -> {
                alerts.stepEnded(stepEndAlert(effect.step, effect.next, after))
            }

            is RunnerEffect.SaveSnapshot -> {
                stateFile.save(after, effect.debounce)
            }

            is RunnerEffect.Completed -> {
                stateFile.delete(after.sessionId)
                // A last step that ended by itself has just posted "Workout complete", which is the
                // news; a Finish was tapped on the screen, where there's nothing to tell. A forgotten
                // session that ended by itself is news too, posted in the alert's place (#723).
                when {
                    effect.idle -> alerts.idleEnded()
                    !alerted -> alerts.clear()
                }
                backUp()
            }

            is RunnerEffect.AdoptLoad -> {
                adopt(effect.exerciseId, effect.weightKg)
            }
        }
    }
}

private const val TAG = "RunnerEffects"
