package com.casco.kettle.shell.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.nav.LocalNavigator
import com.casco.kettle.shell.runner.LocalRunningSession
import com.casco.kettle.shell.system.LocalAppServices
import com.casco.kettle.shell.system.LocalSystemActions
import com.casco.kettle.shell.system.LocalSystemPickers

/** What the route table draws at `/settings`: the screen on the real files, the system's own and the shell. */
@Composable
fun SettingsRoute() {
    val files = LocalLatestFiles.current
    val navigator = LocalNavigator.current
    val app = LocalAppServices.current
    val system = LocalSystemActions.current
    val runner = LocalRunningSession.current
    val askNotifications = LocalSystemPickers.current.rememberNotificationAsk()
    val actions =
        remember(files, navigator, app, system, runner, askNotifications) {
            SettingsActions(
                ContactActions(openLink = system::openLink, copy = system::copy),
                app.reminder?.let { reminder ->
                    ReminderActions(
                        askNotifications = askNotifications,
                        // Kept in step with the setting just written, once the log has been read (#236): before the
                        // first read there's no newest session to anchor on, and that read reconciles instead.
                        changed = { preferences -> files.sessionLog?.let { reminder.reconcile(it, preferences) } },
                    )
                },
                open = navigator::push,
                idleEndChanged = runner::idleEndChanged,
            )
        }
    SettingsScreen(files, app.tips?.supporter, app.version, actions)
}
