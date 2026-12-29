package com.casco.kettle.shell.runner

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.casco.kettle.domain.RunnerCommand
import com.casco.kettle.domain.RunnerStart
import com.casco.kettle.domain.preferencesOrDefault
import com.casco.kettle.domain.resolveRunnerPlan
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.shell.i18n.deviceUnitSystem
import com.casco.kettle.shell.i18n.readerLocale
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.LocalNavigator
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.system.LocalSystemPickers
import kotlinx.coroutines.delay

/**
 * What the runner's slot draws (#302, #306), opened with [start], or with none for the library's first
 * workout. A session already running is attached to, whatever the start.
 */
@Composable
fun RunnerRoute(start: RunnerStart?) {
    val runner = LocalRunnerControls.current
    val files = LocalLatestFiles.current
    val navigator = LocalNavigator.current
    val view by runner.view.collectAsState()
    val plan = remember(start, files.library) { files.library?.let { resolveRunnerPlan(start, it) } }
    // Saved, so a configuration change mid-wait can't ask the service a second time.
    var opened by rememberSaveable { mutableStateOf(false) }
    // Whether this route ever showed the service's session, started here or attached to. After Done or a
    // leave the view is Idle again until the slot's pop has composed: that mustn't start a session for a
    // route that attached, nor time out into a second close.
    var answered by rememberSaveable { mutableStateOf(false) }
    val entry = runnerEntry(view, plan, opened, answered)
    SideEffect { if (entry is RunnerEntry.Attach || entry is RunnerEntry.Complete) answered = true }
    // Never blocking: a refusal only costs the shade's notification and the step alerts.
    val askToNotify = LocalSystemPickers.current.rememberNotificationAsk()
    val ask = {
        opened = true
        askToNotify()
    }
    LaunchedEffect(entry) {
        when (entry) {
            RunnerEntry.Start -> {
                ask()
                runner.open(start)
            }

            // The service refused the start, which publishes nothing (the library changed under it, or
            // it couldn't read the file): leave rather than wait on a blank screen.
            RunnerEntry.Waiting -> {
                delay(SERVICE_ANSWER_MS)
                if (!answered && runner.view.value == RunnerView.Idle) runner.leaveThen(navigator::closeRunner)
            }

            else -> {}
        }
    }
    // The alert's gate and the state file's flush both hang on this (#305).
    LifecycleStartEffect(runner) {
        runner.setRunnerVisible(true)
        onStopOrDispose { runner.setRunnerVisible(false) }
    }
    // Set when this screen sends Finish, so the completion it leads to doesn't buzz as an advance would.
    val finishing = remember { Finishing() }
    val preferences = preferencesOrDefault(files.preferences, deviceUnitSystem(readerLocale()))
    RunnerWindow(
        keepAwake = entry is RunnerEntry.Attach || entry is RunnerEntry.Complete,
        finishing,
        soundsOn = preferences.sessionSounds,
    )
    RunnerScreen(
        entry,
        RunnerEnvironment(
            priorSessions = files.sessionLog?.logged.orEmpty(),
            units = preferences.unitSystem,
            soundsOn = preferences.sessionSounds,
            library = files.library,
            backupFolder = preferences.backupFolderUri,
        ),
        rememberSecond(runner, view),
        runner.routeActions(finishing, navigator::closeRunner, navigator::push) { anyway ->
            ask()
            runner.open(start, anyway)
        },
    )
}

/**
 * The shell's half of [RunnerActions]. [close] pops the runner's slot; [start] asks the service, "Start
 * anyway" with true.
 */
private fun RunnerControls.routeActions(
    finishing: Finishing,
    close: () -> Unit,
    push: (Route) -> Unit,
    start: (anyway: Boolean) -> Unit,
) = RunnerActions(
    send = { command ->
        if (command is RunnerCommand.Finish) finishing.sent = true
        send(command)
    },
    startAnyway = { start(true) },
    leave = { leaveThen(close) },
    done = {
        dismiss()
        close()
    },
    // Done's way out, then the editor on what was just logged: the runner owns no file once it's done.
    editLog = { id ->
        dismiss()
        close()
        push(Route(Destination.SessionEditor, mapOf("id" to id)))
    },
)

/** Leaving before a session runs: the service stops with nothing written, and [close] pops the slot. */
private fun RunnerControls.leaveThen(close: () -> Unit) {
    if (leave() == Leave.RUNNING) return
    dismiss()
    close()
}

/**
 * The window and the device while a session is up: the screen stays on from the count-in through
 * completion; one medium haptic on each advance, while sounds are on ([AdvanceHaptics]); and a screen
 * reader hears each new step once (§3.10).
 */
@Composable
private fun RunnerWindow(
    keepAwake: Boolean,
    finishing: Finishing,
    soundsOn: Boolean,
) {
    val runner = LocalRunnerControls.current
    val device = LocalRunnerDevice.current
    // Read at each view, not when the collection started: Settings can turn sounds off mid-session.
    val sounds by rememberUpdatedState(soundsOn)
    DisposableEffect(device, keepAwake) {
        device.keepAwake(keepAwake)
        onDispose { device.keepAwake(false) }
    }
    val lifecycle by rememberUpdatedState(LocalLifecycleOwner.current.lifecycle)
    LaunchedEffect(runner, device) {
        // Collected here rather than read in composition, which pauses while the app is stopped and then
        // sees every advance since at once: an advance made while nobody watches buzzes nobody.
        val haptics = AdvanceHaptics()
        var spoken: Pair<String, Long>? = null
        runner.view.collect { shown ->
            val watching = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            val buzz = haptics.buzzes(shown, watching = watching, finishing = finishing.sent, soundsOn = sounds)
            if (buzz) device.buzz()
            val snapshot = (shown as? RunnerView.Running)?.snapshot ?: return@collect
            val step = snapshot.step ?: return@collect
            // Once per visit, not whenever the sentence changes: it carries the reps the set opened on,
            // and keyed on the words, every −/+ tap would read the whole line again.
            val visit = snapshot.sessionId to snapshot.visit
            if (visit != spoken && device.screenReaderOn) {
                spoken = visit
                device.announce(Strings().announcement(step, snapshot.inputs.reps))
            }
        }
    }
}

/**
 * The wall-clock time, moved on at each of the step's own second boundaries, so the seconds drawn turn
 * over when the engine's floor does. Draw-only: the service owns what is logged and when a step ends.
 */
@Composable
private fun rememberSecond(
    runner: RunnerControls,
    view: RunnerView,
): Long {
    val offset =
        when (view) {
            is RunnerView.Running -> view.snapshot.clock.let { it.phaseStartedAt + it.pausedMs }
            is RunnerView.CountingIn -> view.countIn.startedAt
            else -> 0L
        }
    val ticking = view is RunnerView.Active
    return produceState(runner.now(), offset, ticking) {
        value = runner.now()
        while (ticking) {
            val now = runner.now()
            value = now
            delay(MS_PER_SECOND - (now - offset).mod(MS_PER_SECOND))
        }
    }.value
}

/** Whether this screen has sent Finish. Read and set on the main thread only, and drawn by nothing. */
private class Finishing {
    var sent = false
}

private const val SERVICE_ANSWER_MS = 5000L
