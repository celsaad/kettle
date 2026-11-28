package com.casco.kettle.shell.runner

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * The step-end alert is silent whatever the sounds preference (#569): with sounds on the service has
 * played the cue, and with sounds off nothing may sound or buzz. Its channel is IMPORTANCE_HIGH, so
 * what keeps the channel's sound and vibration from playing is the notification's own silence, read
 * here off the built notification. On API 26+ a notification's own sound and vibration fields are
 * ignored for its channel's, so NotificationCompat's `setSilent` mutes it the one way left: in a group,
 * not its summary, alerting only for the summary, which never comes. #296's sounds-off alert,
 * `setSilent(false)`, fails this.
 */
@RunWith(RobolectricTestRunner::class)
class StepEndNotificationTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test
    fun `builds the alert silent, whatever the sounds preference`() {
        val open = PendingIntent.getActivity(context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
        val notification = stepEndNotification(context, StepEndAlert(StepEndTitle.HOLD, "Row"), open)

        assertEquals(CUES_CHANNEL, notification.channelId)
        assertEquals(Notification.GROUP_ALERT_SUMMARY, notification.groupAlertBehavior)
        assertNotNull(notification.group)
        assertEquals(0, notification.flags and Notification.FLAG_GROUP_SUMMARY)
    }
}
