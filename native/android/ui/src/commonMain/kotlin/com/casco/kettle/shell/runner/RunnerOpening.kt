package com.casco.kettle.shell.runner

import com.casco.kettle.domain.IDLE_END_DEFAULT_MINUTES
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.RunnerContext
import com.casco.kettle.domain.RunnerPlan
import com.casco.kettle.domain.RunnerRecovery
import com.casco.kettle.domain.RunnerStart
import com.casco.kettle.domain.RunnerTransition
import com.casco.kettle.domain.idleLimitMsOf
import com.casco.kettle.domain.preferencesOrDefault
import com.casco.kettle.domain.recoveredStart
import com.casco.kettle.domain.resolveRunnerPlan
import com.casco.kettle.domain.resumeRunner
import com.casco.kettle.domain.resumedPlan
import com.casco.kettle.shell.files.StoredFiles
import com.casco.kettle.shell.i18n.PlatformLocale
import com.casco.kettle.shell.i18n.deviceUnitSystem
import com.casco.kettle.shell.system.ShellLog

/** What the runner is asked to run: [plan] to count into, or, with [rebuilt], the launch's Resume. */
class RunnerOpening(
    val plan: RunnerPlan.Runnable,
    val start: RunnerStart?,
    val context: RunnerContext,
    val rebuilt: RunnerTransition? = null,
)

/** [start] read against the library as it is now, so the screen and the runner's host can't run different plans. */
fun StoredFiles.startOpening(
    start: RunnerStart?,
    anyway: Boolean,
    locale: PlatformLocale,
    log: ShellLog,
): RunnerOpening? {
    val plan =
        when (val resolved = library()?.let { resolveRunnerPlan(start, it) }) {
            is RunnerPlan.Runnable -> resolved
            is RunnerPlan.TooLong -> resolved.plan.takeIf { anyway }
            else -> null
        }
    return plan?.let { RunnerOpening(it, start, runnerContext(it, locale, log)) }
}

/**
 * The session the launch's prompt is resuming (#307), rebuilt from its snapshot, caught up to [now]
 * and paused. The plan's name and pickers come from the library as it is now; its steps are the
 * snapshot's. Null for anything else, which leaves the files as they are for the prompt's Finish.
 */
fun StoredFiles.resumeOpening(
    now: Long,
    locale: PlatformLocale,
    log: ShellLog,
): RunnerOpening? {
    val resuming = LaunchRecovery.state.value as? RecoveryState.Resuming
    val prompt = resuming?.found?.recovery as? RunnerRecovery.Prompt ?: return null
    val plan = resumedPlan(prompt.session, prompt.snapshot, library() ?: NO_LIBRARY)
    val context = runnerContext(plan, locale, log)
    return RunnerOpening(plan, recoveredStart(prompt.session), context, resumeRunner(prompt, now, context))
}

/**
 * What [plan]'s sets open from: the log as it is now, which can't hold the session being run since it
 * has no end yet, and the units as the screen reads them. A log that can't be read opens every set on
 * its target rather than refusing the session: last time is a nicety, the workout isn't.
 */
private fun StoredFiles.runnerContext(
    plan: RunnerPlan.Runnable,
    locale: PlatformLocale,
    log: ShellLog,
): RunnerContext =
    RunnerContext(
        runCatching { sessionLog().logged }
            .onFailure { log.warn(TAG, "Couldn't read the log; sets open on their targets", it) }
            .getOrDefault(emptyList()),
        preferencesOrDefault(preferences(), deviceUnitSystem(locale)).unitSystem,
        plan.loadsSetByProgram,
    )

/**
 * A forgotten session's limit in ms: the debug build's [override] while set (#744), which beats Settings'
 * Off too, else Settings' minutes, read only then, else the default where there's no preferences file.
 */
fun idleLimitMs(
    override: Long?,
    minutes: () -> Int?,
): Long = override ?: idleLimitMsOf(minutes() ?: IDLE_END_DEFAULT_MINUTES)

/** What a resume names its workout from when the library can't be read: the snapshot still has every step. */
private val NO_LIBRARY = Library(1, emptyList(), emptyList(), emptyList())

// The service's, whose log lines these were.
private const val TAG = "RunnerService"
