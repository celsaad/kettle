package com.casco.kettle.shell.runner

import com.casco.kettle.domain.Reslot
import com.casco.kettle.domain.RunnerCommand
import com.casco.kettle.domain.RunnerStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

// What the screens ask of the running session, on [RunnerHost], which either app's host answers through.

/** [RunnerControls] on [RunnerHost], where [ask] is how the app has its host start a session. */
class HostRunnerControls(
    private val ask: (start: RunnerStart?, anyway: Boolean) -> Unit,
) : RunnerControls {
    override val view: StateFlow<RunnerView> get() = RunnerHost.view

    override fun open(
        start: RunnerStart?,
        anyway: Boolean,
    ) = ask(start, anyway)

    override fun send(command: RunnerCommand) = RunnerHost.send(command)

    override fun leave(): Leave = RunnerHost.leave()

    override fun dismiss() = RunnerHost.dismiss()

    override fun setRunnerVisible(visible: Boolean) = RunnerHost.setRunnerVisible(visible)

    override fun now(): Long = RunnerHost.now()
}

/** [RunningSession] as [RunnerHost] has it. */
object HostRunningSession : RunningSession {
    override val id: String? get() = RunnerHost.runningSessionId

    override val ids: Flow<String?> =
        RunnerHost.view.map { (it as? RunnerView.Running)?.session?.id }.distinctUntilChanged()

    override fun reslot(change: Reslot) {
        RunnerHost.session?.reslot(change)
    }

    override fun idleEndChanged() {
        RunnerHost.session?.limitChanged()
    }
}
