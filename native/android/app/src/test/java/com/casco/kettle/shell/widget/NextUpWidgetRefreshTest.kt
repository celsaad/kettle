package com.casco.kettle.shell.widget

import android.app.AlarmManager
import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.os.Looper
import com.casco.kettle.shell.files.LibraryWrites
import com.casco.kettle.shell.files.SessionWrites
import com.casco.kettle.shell.runner.RunnerService
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.IOException
import kotlin.time.Instant

/** When the widget is drawn again (#703): what counts a refresh, and the one alarm for the day's turn. */
@RunWith(RobolectricTestRunner::class)
class NextUpWidgetRefreshTest {
    private val context = RuntimeEnvironment.getApplication()
    private val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val widgets = context.getSystemService(AppWidgetManager::class.java)

    private fun refreshes(block: () -> Unit): Int {
        val before = NextUpWidgetRefresh.requests.value
        block()
        return NextUpWidgetRefresh.requests.value - before
    }

    private fun place() {
        val provider = ComponentName(context, NextUpWidgetReceiver::class.java)
        shadowOf(widgets).addInstalledProvider(AppWidgetProviderInfo().apply { this.provider = provider })
        shadowOf(widgets).addBoundWidget(7, AppWidgetProviderInfo().apply { this.provider = provider })
    }

    @After
    fun unfollow() {
        SessionWrites.onLanded = null
        LibraryWrites.onLanded = null
    }

    @Test
    fun `every write that lands refreshes, and one refused doesn't`() {
        NextUpWidgetRefresh.followWrites(context)

        assertEquals(1, refreshes { runBlocking { SessionWrites.write { } } })
        assertEquals(1, refreshes { runBlocking { LibraryWrites.write { } } })
        assertEquals(
            0,
            refreshes { runCatching { runBlocking { SessionWrites.write { throw IOException("full") } } } },
        )
    }

    @Test
    fun `the runner's service follows the writes with no activity alive`() {
        val service = Robolectric.buildService(RunnerService::class.java).create()

        assertEquals(1, refreshes { runBlocking { SessionWrites.write { } } })
        service.destroy()
    }

    @Test
    fun `one alarm, at the next turn, moved with the zone`() {
        val now = Instant.parse("2026-07-24T12:00:00Z")
        NextUpWidgetRefresh.scheduleDayTurn(context, now, TimeZone.of("America/New_York"))
        NextUpWidgetRefresh.scheduleDayTurn(context, now, TimeZone.of("Asia/Tokyo"))

        val alarm = alarms.scheduledAlarms.single()
        assertEquals(Instant.parse("2026-07-24T15:00:00Z").toEpochMilliseconds(), alarm.triggerAtMs)
    }

    @Test
    fun `the day turning, the clock and the zone each refresh and set the next alarm`() {
        place()
        val moves =
            listOf(
                NextUpWidgetRefresh.ACTION_DAY_TURNED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
            )
        for (action in moves) {
            NextUpWidgetRefresh.cancelDayTurn(context)
            assertTrue(action, refreshes { context.receive(action) } > 0)
            assertEquals(action, 1, alarms.scheduledAlarms.size)
        }
    }

    @Test
    fun `with no widget placed the clock changing sets no alarm`() {
        assertEquals(0, refreshes { context.receive(Intent.ACTION_TIME_CHANGED) })
        assertEquals(0, alarms.scheduledAlarms.size)
    }

    @Test
    fun `the last widget going takes the alarm with it`() {
        NextUpWidgetRefresh.scheduleDayTurn(context)
        NextUpWidgetReceiver().onDisabled(context)

        assertEquals(0, alarms.scheduledAlarms.size)
    }

    /** Through the manifest's filter, so an action it leaves out is one this doesn't hear. */
    private fun Application.receive(action: String) {
        val intent = Intent(action)
        // Its own alarm's intent names it; the system's go by the filter.
        if (action == NextUpWidgetRefresh.ACTION_DAY_TURNED) intent.setClass(this, NextUpWidgetReceiver::class.java)
        sendBroadcast(intent)
        shadowOf(Looper.getMainLooper()).idle()
    }
}
