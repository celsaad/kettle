package com.casco.kettle.shell.runner

import com.casco.kettle.domain.AwaySchedule
import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.session_notification_holdTitle
import com.casco.kettle.ui.res.session_notification_idleEndBody
import com.casco.kettle.ui.res.session_notification_idleEndTitle
import com.casco.kettle.ui.res.session_notification_intervalTitle
import com.casco.kettle.ui.res.session_notification_restTitle
import com.casco.kettle.ui.res.session_notification_timeUpTitle
import com.casco.kettle.ui.res.session_notification_workoutComplete

/** An alert to show [at] a moment ahead (#777): a step's end, or, with no [step], the forgotten session's own. */
data class AwayAlert(
    val at: Long,
    val step: StepEndAlert?,
)

/**
 * This schedule's alerts, at most [room] of them, since iOS keeps only so many. The first steps go before later
 * ones, but the session's own end is always among them: it is the one that says there is nothing to go back to.
 */
fun AwaySchedule.alerts(room: Int): List<AwayAlert> {
    val idle = idleEndsAt?.let { AwayAlert(it, step = null) }
    val steps = ends.take(room - if (idle == null) 0 else 1)
    return steps.map { AwayAlert(it.at, stepEndAlert(it.ended, it.next, it.after)) } + listOfNotNull(idle)
}

fun alertTitle(
    strings: Strings,
    title: StepEndTitle,
): String =
    strings.getString(
        when (title) {
            StepEndTitle.REST -> Res.string.session_notification_restTitle
            StepEndTitle.HOLD -> Res.string.session_notification_holdTitle
            StepEndTitle.INTERVAL -> Res.string.session_notification_intervalTitle
            StepEndTitle.TIME_UP -> Res.string.session_notification_timeUpTitle
        },
    )

fun alertBody(
    strings: Strings,
    alert: StepEndAlert,
): String = alert.nextName ?: strings.getString(Res.string.session_notification_workoutComplete)

fun idleEndTitle(strings: Strings): String = strings.getString(Res.string.session_notification_idleEndTitle)

fun idleEndBody(strings: Strings): String = strings.getString(Res.string.session_notification_idleEndBody)
