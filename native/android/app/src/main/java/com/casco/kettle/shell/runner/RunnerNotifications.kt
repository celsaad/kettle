package com.casco.kettle.shell.runner

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.casco.kettle.shell.R
import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.session_notification_cuesChannel
import com.casco.kettle.ui.res.session_notification_holdTitle
import com.casco.kettle.ui.res.session_notification_idleEndBody
import com.casco.kettle.ui.res.session_notification_idleEndTitle
import com.casco.kettle.ui.res.session_notification_intervalTitle
import com.casco.kettle.ui.res.session_notification_ongoingChannel
import com.casco.kettle.ui.res.session_notification_restTitle
import com.casco.kettle.ui.res.session_notification_timeUpTitle
import com.casco.kettle.ui.res.session_notification_workoutComplete

// The runner's two notifications (#296): the ongoing one the foreground service has to show, and the
// alert posted when a step ends by itself while the runner isn't on screen. Local only: nothing here
// transmits (AGENTS.md → "Platform constraints").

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

/** The ongoing notification, built from [content]. Tapping it reopens the runner, attached ([open]). */
fun ongoingNotification(
    context: Context,
    content: OngoingContent,
    open: PendingIntent,
): Notification {
    val builder =
        NotificationCompat
            .Builder(context, ONGOING_CHANNEL)
            .setSmallIcon(R.drawable.notification_icon)
            .setColor(ContextCompat.getColor(context, R.color.notification_icon_color))
            .setContentTitle(content.title)
            .setContentText(content.text)
            .setSubText(content.subText)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            // A Live Update on Android 16+, which is what bridges it to a Wear OS 7 watch: an ongoing,
            // foreground-service notification otherwise never leaves the phone. Below 16, or with Live
            // Updates turned off for Kettle, it stays an ordinary ongoing notification, actions and all.
            // Never setColorized: it blocks promotion.
            .setRequestPromotedOngoing(true)
    content.shortText?.let(builder::setShortCriticalText)
    content.aim?.let { aim ->
        content.actions.forEach { builder.addAction(0, it.label, controlIntent(context, aim, it.control)) }
    }
    val chronometer = content.chronometer
    if (chronometer == null) {
        builder.setShowWhen(false)
    } else {
        builder
            .setWhen(chronometer.baseWallMs)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(chronometer.countDown)
    }
    return builder.build()
}

/** A button's tap: a broadcast to [SessionControlReceiver], its aim in the intent's identity. */
private fun controlIntent(
    context: Context,
    aim: SessionAim,
    control: SessionControl,
): PendingIntent =
    PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, SessionControlReceiver::class.java).setData(sessionControlUri(aim, control)),
        PendingIntent.FLAG_IMMUTABLE,
    )

/**
 * The step-end alert, always silent: no sound and no vibration from its channel. With sounds on the
 * service has played the cue, so it sounds once, not twice; with sounds off nothing may sound or buzz,
 * since one switch quiets the whole runner (#569, reversing #296's alert that sounded itself).
 */
fun stepEndNotification(
    context: Context,
    alert: StepEndAlert,
    open: PendingIntent,
): Notification =
    NotificationCompat
        .Builder(context, CUES_CHANNEL)
        .setSmallIcon(R.drawable.notification_icon)
        .setColor(ContextCompat.getColor(context, R.color.notification_icon_color))
        .setContentTitle(alertTitle(Strings(), alert.title))
        .setContentText(alertBody(Strings(), alert))
        .setContentIntent(open)
        .setAutoCancel(true)
        .setSilent(true)
        // No category: an alarm's would let it through Do Not Disturb, which the cues respect (#296).
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .build()

/**
 * A forgotten session ended by itself (#723), in the step-end alert's place and on its channel: silent
 * for the same reasons, and tapping it opens the completion screen.
 */
fun idleEndNotification(
    context: Context,
    open: PendingIntent,
): Notification =
    NotificationCompat
        .Builder(context, CUES_CHANNEL)
        .setSmallIcon(R.drawable.notification_icon)
        .setColor(ContextCompat.getColor(context, R.color.notification_icon_color))
        .setContentTitle(Strings().getString(Res.string.session_notification_idleEndTitle))
        .setContentText(Strings().getString(Res.string.session_notification_idleEndBody))
        .setStyle(
            NotificationCompat.BigTextStyle().bigText(Strings().getString(Res.string.session_notification_idleEndBody)),
        ).setContentIntent(open)
        .setAutoCancel(true)
        .setSilent(true)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .build()

/**
 * Both channels, made or renamed. The cues' keeps the id expo-notifications' fallback channel has, which
 * RN's background cues went out on, so a user's settings for it carry over (#296); renaming it is how
 * "Workout cues" (or a new locale's name) reaches it, and the importance only takes on a fresh install,
 * as the platform keeps the user's.
 */
fun createRunnerChannels(context: Context) {
    val manager = NotificationManagerCompat.from(context)
    manager.createNotificationChannel(
        NotificationChannelCompat
            .Builder(ONGOING_CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName(Strings().getString(Res.string.session_notification_ongoingChannel))
            .setShowBadge(false)
            .build(),
    )
    manager.createNotificationChannel(
        NotificationChannelCompat
            .Builder(CUES_CHANNEL, NotificationManagerCompat.IMPORTANCE_HIGH)
            .setName(Strings().getString(Res.string.session_notification_cuesChannel))
            .build(),
    )
}

const val ONGOING_CHANNEL = "workout-in-progress"

/**
 * expo-notifications' fallback channel's id (`BaseNotificationBuilder.kt`), on purpose.
 * scripts/session-check.sh checks the step-end alert is on it, so a change here goes into it too.
 */
const val CUES_CHANNEL = "expo_notifications_fallback_notification_channel"
