package com.casco.kettle.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.Reslot
import com.casco.kettle.domain.RunnerRecovery
import com.casco.kettle.domain.Session
import com.casco.kettle.shell.export.FileShare
import com.casco.kettle.shell.nav.LocalBackHandler
import com.casco.kettle.shell.runner.InterruptedSession
import com.casco.kettle.shell.runner.RunningSession
import com.casco.kettle.shell.runner.SessionRecovery
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

// What stands in for the parts of iOS that later tickets of #397 build. In plain English on purpose, neither
// translated nor designed: no build reaches anyone outside this repo until all of it is gone (#764).

/** Why something didn't happen, where the screen gives the platform's reason. */
internal const val NOT_BUILT = "not built on iOS yet"

/** What the runner's slot shows until sessions run here (#776). */
@Composable
internal fun StartNotBuilt(close: () -> Unit) {
    LocalBackHandler.current(close)
    val colors = KettleTheme.colors
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .safeDrawingPadding()
            .padding(Spacing.four),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Running a workout isn't built on iOS yet.",
            style = KettleType.default,
            color = colors.text,
            textAlign = TextAlign.Center,
        )
        Box(
            Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = close).padding(Spacing.three),
            contentAlignment = Alignment.Center,
        ) {
            Text("Back", style = KettleType.default, color = colors.accentText)
        }
    }
}

/** Every share refused, for a reason the screens can say, until #771. */
internal object ShareNotBuilt : FileShare {
    override fun library() = NOT_BUILT

    override fun session(id: String) = NOT_BUILT

    override suspend fun history(sessions: List<Session>) = NOT_BUILT

    override fun logRefused(reason: String?) {
        reason?.let { SystemLog.log("Share refused: $it") }
    }
}

/** No session runs here, so none has to be kept out of a delete or an edit. */
internal object NoSession : RunningSession {
    override val id: String? = null
    override val ids: Flow<String?> = flowOf(null)

    override fun reslot(change: Reslot) = Unit

    override fun idleEndChanged() = Unit
}

/** Nor could one have been cut short. */
internal object NothingToRecover : SessionRecovery {
    override val current: InterruptedSession? = null
    override val changes: Flow<InterruptedSession?> = flowOf(null)

    override fun resume() = Unit

    override suspend fun resumed() = false

    override suspend fun finish(
        asked: RunnerRecovery.Finishable,
        write: suspend (Session) -> Unit,
    ): String? = null
}
