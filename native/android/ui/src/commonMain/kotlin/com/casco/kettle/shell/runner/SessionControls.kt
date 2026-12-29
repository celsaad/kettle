package com.casco.kettle.shell.runner

import com.casco.kettle.domain.RunnerCommand

// Session controls (docs/watch-remote-plan.md): the buttons on the runner's ongoing notification, which a
// Wear OS 7 watch shows once the notification is promoted to a Live Update. A tap can arrive late, from a
// card the phone has already moved past, so every one carries the session and the step it was drawn for.

/** What a session-control button asks of the engine. */
sealed interface SessionControl {
    data object Advance : SessionControl

    data object Prev : SessionControl

    data object AddRest : SessionControl

    data object Resume : SessionControl

    /**
     * An AMRAP's or a for time's "Round N done": [rounds] is the round it names, counted only if it is
     * the next. From a for time's held finish, the round before the last is its Undo (#655).
     */
    data class Rounds(
        val rounds: Long,
    ) : SessionControl
}

/** One button: its label, the runner's own word for it, and what it does. */
data class SessionAction(
    val label: String,
    val control: SessionControl,
)

/** The session and the step ([visit]) a card's buttons were drawn for. */
data class SessionAim(
    val sessionId: String,
    val visit: Long,
)

/** A tap read back from what its button carried. */
data class SessionTap(
    val aim: SessionAim,
    val control: SessionControl,
)

/**
 * The command a tap sends to the session running as [sessionId], or null to drop it. Every step command
 * goes aimed at the card's visit, and the engine refuses it once that step is gone. One check is left to
 * here: a tap from another session, since visits start again at 0 in every one. A "Round N done" goes as
 * [RunnerCommand.RoundDone], which the engine counts only while N is the next round: the visit doesn't
 * move inside an AMRAP, and judged here, against the view, the count would lag rounds the
 * phone had already queued, and a lagging card's tap would take them back (#614). Resume can't be aimed:
 * pausing doesn't move the visit.
 */
fun SessionTap.command(sessionId: String): RunnerCommand? {
    if (aim.sessionId != sessionId) return null
    return when (control) {
        SessionControl.Advance -> {
            RunnerCommand.Advance(aim.visit)
        }

        SessionControl.Prev -> {
            RunnerCommand.Prev(aim.visit)
        }

        SessionControl.AddRest -> {
            RunnerCommand.AddRestSeconds(REST_BUMP_SEC, aim.visit)
        }

        SessionControl.Resume -> {
            RunnerCommand.TogglePause
        }

        is SessionControl.Rounds -> {
            RunnerCommand.RoundDone(control.rounds, aim.visit)
        }
    }
}
