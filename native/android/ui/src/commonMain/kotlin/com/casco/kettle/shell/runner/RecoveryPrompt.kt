package com.casco.kettle.shell.runner

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.casco.kettle.domain.RunnerRecovery
import com.casco.kettle.domain.recoveredStart
import com.casco.kettle.domain.workoutNameFor
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.i18n.strings
import com.casco.kettle.shell.nav.LocalNavigator
import com.casco.kettle.shell.theme.DialogAction
import com.casco.kettle.shell.theme.KettleAlertDialog
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.common_saveFailed
import com.casco.kettle.ui.res.session_recovery_finish
import com.casco.kettle.ui.res.session_recovery_finishOnlyBody
import com.casco.kettle.ui.res.session_recovery_resume
import com.casco.kettle.ui.res.session_recovery_resumeBody
import com.casco.kettle.ui.res.session_recovery_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The launch's prompt after process death (#307), while [SessionRecovery] holds a session. Composed once,
 * in the shell, over whatever is showing; the dialog is its own window, so it covers RN's surface and
 * the tab bar too.
 *
 * - **Resume** has the service rebuild the session. The prompt stays up, inert, until the service says
 *   how that went, so nothing can be tapped in between, then the runner opens on what it published: it
 *   attaches rather than seeing nothing running and starting a session of its own.
 * - **Finish** writes the session finished, deletes its state file, and runs the finish backup.
 */
@Composable
fun RecoveryPrompt() {
    // Before anything returns early: a Resume's wait for the runner outlives the prompt it was tapped in.
    val scope = rememberCoroutineScope()
    val recoveries = LocalSessionRecovery.current
    val files = LocalLatestFiles.current
    val navigator = LocalNavigator.current
    val interrupted by recoveries.changes.collectAsState(recoveries.current)
    val found = interrupted?.recovery
    var failure by remember(found) { mutableStateOf<String?>(null) }
    var finishing by remember(found) { mutableStateOf(false) }
    if (found == null) return
    val inert = finishing || interrupted?.resuming == true
    val session = found.session
    val library = files.library
    val name = strings().sessionName(library?.let { workoutNameFor(session, it) } ?: session.workout)
    RecoveryDialog(
        found,
        name,
        failure,
        inert,
        RecoveryAnswers(
            resume = {
                recoveries.resume()
                // A resume that failed puts the prompt back instead.
                scope.launch { if (recoveries.resumed()) navigator.openRunner(recoveredStart(session)) }
            },
            finish = {
                finishing = true
                scope.launch {
                    failure = recoveries.finish(found, files::writeSession)
                    finishing = false
                }
            },
        ),
    )
}

/** What the prompt's two buttons do. */
class RecoveryAnswers(
    val resume: () -> Unit,
    val finish: () -> Unit,
)

/**
 * Resume or Finish for [recovery]'s session, called [workoutName] (the user's, verbatim). Nothing
 * dismisses it but an answer: one session at a time, and this one is still open (#295). [failure] is
 * why the disk refused a Finish. [inert] while an answer is under way: both buttons disabled, so a
 * second tap can't land, and a screen reader says so rather than offering two that do nothing.
 */
@Composable
fun RecoveryDialog(
    recovery: RunnerRecovery.Finishable,
    workoutName: String,
    failure: String?,
    inert: Boolean,
    answers: RecoveryAnswers,
) {
    val resumable = recovery is RunnerRecovery.Prompt
    val body =
        stringResource(
            if (resumable) Res.string.session_recovery_resumeBody else Res.string.session_recovery_finishOnlyBody,
            workoutName,
        )
    val refused = failure?.let { stringResource(Res.string.common_saveFailed, it) }
    val finish =
        DialogAction(stringResource(Res.string.session_recovery_finish), enabled = !inert, onClick = answers.finish)
    KettleAlertDialog(
        title = stringResource(Res.string.session_recovery_title),
        body = listOfNotNull(body, refused).joinToString("\n\n"),
        onDismissRequest = null,
        confirm =
            if (resumable) {
                DialogAction(
                    stringResource(Res.string.session_recovery_resume),
                    enabled = !inert,
                    onClick = answers.resume,
                )
            } else {
                finish
            },
        dismiss = finish.takeIf { resumable },
    )
}
