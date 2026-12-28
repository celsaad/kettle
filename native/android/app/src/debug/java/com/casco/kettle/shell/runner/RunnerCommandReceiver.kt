package com.casco.kettle.shell.runner

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.casco.kettle.domain.RunnerCommand
import org.json.JSONObject

/**
 * Lets adb drive a running session, for `scripts/session-check.sh` (#315): the commands a tap would
 * send, with the screen off and the phone locked, and a report of where the session is.
 *
 *     adb shell am broadcast --es cmd report \
 *         -n com.casco.kettle.dev/com.casco.kettle.shell.runner.RunnerCommandReceiver
 *
 * `cmd` is one of advance, prev, pause, add30, finish, tap (with `--es uri`), visible (with `--ez value`),
 * idle-seconds (with `--ei value`) or report. `idle-seconds` sets a forgotten session's limit in seconds
 * over Settings' minutes, and 0 clears it (#744): session-check's check of the idle end then takes
 * seconds, not a real 15 minutes. It reschedules a running session's deadline at once, as a change in
 * Settings does. `tap` hands a session-control URI to what the notification's buttons reach
 * ([sendSessionTap]), answering ok or dropped, so the script can fire the URI a superseded card would
 * carry and check the session doesn't move: a non-exported receiver can't be reached from adb. A stale
 * "Round N done" answers ok all the same: it goes, and the engine refuses it (#614). So a check on one
 * has to read the round count, not the answer; none does yet, and `report` doesn't carry the count (the
 * session's state file does). The answer comes back as the broadcast's result data, which
 * `am broadcast` prints. There's no Done or leave: each also closes the runner's route, which only the
 * screen can, so the script presses Back, which is Done on the completion and leaves a count-in.
 * Dismissing from here alone left an empty runner on top that dropped every navigate after it.
 *
 * Nothing opens a session from here: a foreground service may only start from the visible runner, so
 * the script opens one with a navigate message, as a tap on Start would. And advance, prev, add30 and
 * finish take the visit of the session as it stands ([RunnerHost.active]), unless `--el visit` names
 * one: then the engine refuses a stale Advance, Prev or +30s, and ends a stale Finish's session without
 * logging the step on screen, as it would a late tap, which is what lets the script check it does.
 *
 * Debug only, and behind the same permission as `NavigateReceiver`. The script parses `report`'s keys
 * and these command names, so a rename goes into it too.
 */
class RunnerCommandReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        resultData =
            when (val cmd = intent.getStringExtra("cmd")) {
                "advance" -> {
                    sendAimed(intent) { RunnerCommand.Advance(it) }
                }

                "prev" -> {
                    sendAimed(intent) { RunnerCommand.Prev(it) }
                }

                "pause" -> {
                    send(RunnerCommand.TogglePause)
                }

                "add30" -> {
                    sendAimed(intent) { RunnerCommand.AddRestSeconds(REST_BUMP_SEC, it) }
                }

                "finish" -> {
                    sendAimed(intent) { RunnerCommand.Finish(it) }
                }

                "tap" -> {
                    if (sendSessionTap(intent.getStringExtra("uri")?.let(Uri::parse))) "ok" else "dropped"
                }

                "visible" -> {
                    RunnerHost.setRunnerVisible(intent.getBooleanExtra("value", true))
                    "ok"
                }

                "idle-seconds" -> {
                    val seconds = intent.getIntExtra("value", 0)
                    RunnerHost.idleLimitOverrideMs = seconds.takeIf { it > 0 }?.let { it * MS_PER_SECOND }
                    RunnerHost.session?.limitChanged()
                    "ok"
                }

                "report" -> {
                    report()
                }

                else -> {
                    "unknown cmd: $cmd"
                }
            }
    }

    private fun sendAimed(
        intent: Intent,
        command: (visit: Long) -> RunnerCommand,
    ): String {
        val running = RunnerHost.active as? RunnerView.Running ?: return "refused: not running"
        val visit = if (intent.hasExtra("visit")) intent.getLongExtra("visit", 0) else running.snapshot.visit
        return send(command(visit))
    }

    private fun send(command: RunnerCommand): String {
        if (RunnerHost.session == null) return "refused: no session"
        RunnerHost.send(command)
        return "ok"
    }

    private fun report(): String {
        val json = JSONObject()
        when (val view = RunnerHost.view.value) {
            RunnerView.Idle -> {
                json.put("view", "Idle")
            }

            is RunnerView.CountingIn -> {
                json.put("view", "CountingIn")
            }

            is RunnerView.Running -> {
                val snapshot = view.snapshot
                json
                    .put("view", "Running")
                    .put("sessionId", snapshot.sessionId)
                    .put("stepIndex", snapshot.stepIndex)
                    .put("step", snapshot.step?.let { it::class.simpleName } ?: "None")
                    .put("visit", snapshot.visit)
                    .put("paused", snapshot.clock.paused)
            }

            is RunnerView.Completed -> {
                json.put("view", "Completed").put("backup", view.backup.name)
            }
        }
        return json
            .put("visible", RunnerHost.visible)
            .put("recovery", LaunchRecovery.state.value?.let { it::class.simpleName } ?: "None")
            .toString()
    }
}
