package com.casco.kettle.shell.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/**
 * The home-screen widget as the system knows it (#703). The system's own update, which it sends as one is
 * placed, after a reboot and after the app updates, also sets the day's alarm, so a reboot can't lose it.
 */
class NextUpWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = NextUpWidget()

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        when (intent.action) {
            NextUpWidgetRefresh.ACTION_DAY_TURNED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> {
                val placed = NextUpWidgetRefresh.placed(context)
                // The clock changes reach every install, and with no widget there is no alarm to move.
                if (placed.isEmpty()) return
                onUpdate(context, AppWidgetManager.getInstance(context), placed)
            }

            // Glance's: the updates, a resize, and the language change.
            else -> {
                super.onReceive(context, intent)
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        if (appWidgetIds.isNotEmpty()) NextUpWidgetRefresh.scheduleDayTurn(context)
        NextUpWidgetRefresh.count()
        super.onUpdate(context, appWidgetManager, appWidgetIds)
    }

    override fun onDisabled(context: Context) {
        NextUpWidgetRefresh.cancelDayTurn(context)
        super.onDisabled(context)
    }
}
