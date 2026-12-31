package com.casco.kettle.ios

import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.shell.runner.AwayAlert
import com.casco.kettle.shell.runner.alertBody
import com.casco.kettle.shell.runner.alertTitle
import com.casco.kettle.shell.runner.idleEndBody
import com.casco.kettle.shell.runner.idleEndTitle
import platform.Foundation.NSError
import platform.UIKit.UIApplication
import platform.UIKit.UIBackgroundTaskInvalid
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationInterruptionLevel
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.decrementAndFetch

/** The session's alerts while Kettle isn't running, handed to iOS ahead of time: it shows them by itself. */
internal interface AheadAlerts {
    /** [now] is the clock the alerts' moments are read on, the session's own. */
    fun schedule(
        alerts: List<AwayAlert>,
        now: Long,
    )

    /** Every one of them gone, waiting or shown. */
    fun clear()
}

/**
 * [AheadAlerts] on iOS's notifications (#777), local ones only. A step's end carries the sound its cue would have
 * made, since nothing runs to play it, and none with Sounds off. It is time-sensitive, which needs an entitlement
 * to get past a Focus (#406) and is an ordinary alert without.
 *
 * With Kettle in view iOS shows none of them, having no delegate to ask. Nobody asked for permission, or refused,
 * and they are dropped by iOS: the session catches up without them.
 */
internal class LockedAlerts(
    private val soundsOn: () -> Boolean,
) : AheadAlerts {
    private val center get() = UNUserNotificationCenter.currentNotificationCenter()

    override fun schedule(
        alerts: List<AwayAlert>,
        now: Long,
    ) {
        if (alerts.isEmpty()) return
        val strings = Strings()
        val sound = if (soundsOn()) UNNotificationSound.soundNamed(STEP_END_SOUND) else null
        stayingUp(alerts.size) { added ->
            alerts.forEachIndexed { index, alert ->
                val trigger =
                    UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(
                        maxOf(alert.at - now, SOONEST_MS) / MS_PER_SECOND,
                        repeats = false,
                    )
                val content = content(alert, strings, sound)
                val request = UNNotificationRequest.requestWithIdentifier(idOf(index), content, trigger)
                center.addNotificationRequest(request, added)
            }
        }
    }

    private fun content(
        alert: AwayAlert,
        strings: Strings,
        sound: UNNotificationSound?,
    ) = UNMutableNotificationContent().apply {
        val step = alert.step
        if (step == null) {
            setTitle(idleEndTitle(strings))
            setBody(idleEndBody(strings))
        } else {
            setTitle(alertTitle(strings, step.title))
            setBody(alertBody(strings, step))
            setSound(sound)
            setInterruptionLevel(UNNotificationInterruptionLevel.UNNotificationInterruptionLevelTimeSensitive)
        }
    }

    override fun clear() {
        val ids = List(ALERT_ROOM, ::idOf)
        center.removePendingNotificationRequestsWithIdentifiers(ids)
        center.removeDeliveredNotificationsWithIdentifiers(ids)
    }
}

/** iOS asks once, at the first session started; after that it answers for the user without asking. */
internal fun askToNotify() =
    UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
        UNAuthorizationOptionAlert or UNAuthorizationOptionSound,
    ) { _, error -> if (error != null) SystemLog.warn("Couldn't ask to notify: ${error.localizedDescription}") }

/** Keeps iOS from freezing the app until each of [count] additions has been answered: it is on its way out. */
@OptIn(ExperimentalAtomicApi::class)
private fun stayingUp(
    count: Int,
    add: (added: (NSError?) -> Unit) -> Unit,
) {
    val app = UIApplication.sharedApplication
    val left = AtomicInt(count)
    var task = UIBackgroundTaskInvalid
    task = app.beginBackgroundTaskWithName("Session alerts") { app.endBackgroundTask(task) }
    add { error ->
        if (error != null) SystemLog.warn("Couldn't schedule an alert: ${error.localizedDescription}")
        if (left.decrementAndFetch() == 0) app.endBackgroundTask(task)
    }
}

private fun idOf(index: Int) = "runner-$index"

/** iOS keeps an app's 64 soonest requests and drops the rest: these, and one for the rest-day reminder (#764). */
internal const val ALERT_ROOM = 63

/** In the bundle's root, the only place in it iOS looks for one. */
private const val STEP_END_SOUND = "exercise-change.wav"

/** iOS refuses a wait of nothing. */
private const val SOONEST_MS = 100L
private const val MS_PER_SECOND = 1000.0
