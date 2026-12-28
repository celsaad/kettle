package com.casco.kettle.shell.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.casco.kettle.shell.files.LibraryWrites
import com.casco.kettle.shell.files.SessionWrites
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * When the home-screen widget is drawn again (#703): after every write to the log or the library, as the app
 * comes to the foreground, and as the day turns ([nextDayTurn]). Nothing polls.
 */
object NextUpWidgetRefresh {
    /** For the life of the process: a write may outlive the activity that made it. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val asked = MutableStateFlow(0)

    /**
     * How many refreshes this process has asked for, which the widget's content reads the files again on.
     * Glance keeps a widget's composition alive for a while after it draws, and an update that lands
     * meanwhile only recomposes it: without this it would draw what it had already read.
     */
    val requests: StateFlow<Int> = asked.asStateFlow()

    /** Counts a refresh, for one Glance has been asked to draw some other way. */
    fun count() = asked.update { it + 1 }

    /**
     * Every write from here on refreshes the widget. Called by whatever can be the first in a process to
     * write, the activity and the runner's service, and the same each time.
     */
    fun followWrites(context: Context) {
        val app = context.applicationContext
        val refresh: () -> Unit = { request(app) }
        SessionWrites.onLanded = refresh
        LibraryWrites.onLanded = refresh
    }

    /**
     * Draws every placed widget again, off the caller's thread, each by [draw], and sets the day's alarm again:
     * a force-stop cancels it, and the app opening after one may be the first anything hears. With none
     * placed it is one question to the system.
     */
    fun request(
        context: Context,
        draw: suspend (Context, Int) -> Unit = ::drawWidget,
    ): Job {
        val app = context.applicationContext
        count()
        return scope.launch {
            // The question too: nothing else catches in this scope, and what escaped would end a running workout.
            attempt {
                val placed = placed(app)
                if (placed.isNotEmpty()) attempt { scheduleDayTurn(app) }
                for (id in placed) attempt { draw(app, id) }
            }
        }
    }

    private suspend fun drawWidget(
        context: Context,
        id: Int,
    ) = NextUpWidget().update(context, GlanceAppWidgetManager(context).getGlanceIdBy(id))

    /** One part of a refresh. A launcher or a WorkManager that refuses it costs that part, never the write. */
    @Suppress("TooGenericExceptionCaught") // Whatever it is, the next refresh is the way back.
    private inline fun attempt(part: () -> Unit) {
        try {
            part()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("NextUpWidget", "Couldn't refresh the widget", e)
        }
    }

    /** The placed widgets' ids. Empty on a device with no launcher widgets, where there is no manager either. */
    fun placed(context: Context): IntArray =
        context
            .getSystemService(AppWidgetManager::class.java)
            ?.getAppWidgetIds(ComponentName(context, NextUpWidgetReceiver::class.java))
            ?: IntArray(0)

    /**
     * The one alarm for the next turn of the day, replacing any set before. It doesn't wake the phone, since
     * nobody is looking at a widget while it sleeps, and it may come up to [WINDOW_MS] late, the least the
     * platform takes without the exact-alarm permission.
     */
    fun scheduleDayTurn(
        context: Context,
        now: Instant = Clock.System.now(),
        zone: TimeZone = TimeZone.currentSystemDefault(),
    ) = context.getSystemService(AlarmManager::class.java).setWindow(
        AlarmManager.RTC,
        nextDayTurn(now, zone).toEpochMilliseconds(),
        WINDOW_MS,
        dayTurnIntent(context),
    )

    /** The last widget is gone. */
    fun cancelDayTurn(context: Context) =
        context.getSystemService(AlarmManager::class.java).cancel(dayTurnIntent(context))

    private fun dayTurnIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, NextUpWidgetReceiver::class.java).setAction(ACTION_DAY_TURNED),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    const val ACTION_DAY_TURNED = "com.casco.kettle.shell.widget.DAY_TURNED"

    private const val WINDOW_MS = 10 * 60 * 1000L
}
