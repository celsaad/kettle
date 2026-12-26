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
import org.robolectric.annotation.Config

/**
 * The alert a forgotten session's end posts (#723): on the cues' channel and silent, as the step-end
 * alert is (`StepEndNotificationTest`), and in `pt`, since an English assertion passes a hardcoded
 * English string.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt")
class IdleEndNotificationTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test
    fun `says the workout ended and the logged sets are saved, silently, on the cues channel`() {
        val open = PendingIntent.getActivity(context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
        val notification = idleEndNotification(context, open)

        assertEquals("Treino encerrado", notification.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(
            "Nada aconteceu por um tempo, então ele foi encerrado. As séries registradas foram salvas.",
            notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
        )
        assertEquals(CUES_CHANNEL, notification.channelId)
        assertEquals(Notification.GROUP_ALERT_SUMMARY, notification.groupAlertBehavior)
        assertNotNull(notification.group)
        assertEquals(open, notification.contentIntent)
    }
}
