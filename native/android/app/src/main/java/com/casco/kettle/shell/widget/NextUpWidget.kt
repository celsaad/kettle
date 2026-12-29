package com.casco.kettle.shell.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.glance.Button
import androidx.glance.ButtonDefaults
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.casco.kettle.domain.RunnerStart
import com.casco.kettle.shell.MainActivity
import com.casco.kettle.shell.files.DiskFiles
import com.casco.kettle.shell.files.StoragePaths
import com.casco.kettle.shell.home.weekLabel
import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.Section
import com.casco.kettle.shell.nav.routeParams
import com.casco.kettle.shell.theme.DarkColors
import com.casco.kettle.shell.theme.KettleColors
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.build_startAccessibility
import com.casco.kettle.ui.res.format_listSeparator
import com.casco.kettle.ui.res.programDetail_start
import com.casco.kettle.ui.res.today_restDayTitle
import com.casco.kettle.ui.res.widget_noWorkouts
import com.casco.kettle.ui.res.widget_openKettle
import com.casco.kettle.ui.res.widget_openLibrary
import com.casco.kettle.ui.res.widget_openPreview
import com.casco.kettle.ui.res.widget_openToday
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

/**
 * The home-screen widget (#703): Today's Next up, which opens its preview or starts it. It says what's next
 * and nothing about a session that's running: opening the app comes back to that.
 *
 * It keeps nothing of its own. What it shows is read from the files as it draws, and again on every
 * [NextUpWidgetRefresh.requests].
 *
 * Its text takes `KettleType`'s sizes and not its faces: a widget draws in the launcher, with the system's.
 */
class NextUpWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        // Counted before the read, so a refresh asked for while it runs reads again.
        val counted = NextUpWidgetRefresh.requests.value
        val first = context.readWidgetState()
        provideContent {
            RefreshedContent(first, counted, { context.readWidgetState() }) { NextUpWidgetContent(it) }
        }
    }
}

/**
 * [content] of [first], read when [counted] refreshes had been asked for, then of what [read] finds on each one
 * since. Drawn anew every time, not only when what it says has changed: a language change leaves the state as
 * it was, and Compose would then keep the old words.
 */
@Composable
internal fun RefreshedContent(
    first: WidgetState,
    counted: Int,
    read: suspend () -> WidgetState,
    content: @Composable (WidgetState) -> Unit,
) {
    val asked by NextUpWidgetRefresh.requests.collectAsState()
    val state by produceState(first, asked) { if (asked != counted) value = read() }
    key(asked) { content(state) }
}

private suspend fun Context.readWidgetState(): WidgetState =
    withContext(Dispatchers.IO) {
        widgetState(DiskFiles(StoragePaths(filesDir)), Clock.System.now(), TimeZone.currentSystemDefault())
    }

/** The widget drawn for [state], at the size it's placed at. */
@Composable
internal fun NextUpWidgetContent(state: WidgetState) {
    val context = LocalContext.current
    val strings = Strings()
    val layout = WidgetLayout.of(LocalSize.current, context.resources.configuration.fontScale)
    Box(
        GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(widgetColor { backgroundElement })
            .cornerRadius(20.dp),
    ) {
        when (state) {
            is WidgetState.Queued -> {
                Queued(state, layout)
            }

            is WidgetState.Rest -> {
                val title = strings.getString(Res.string.today_restDayTitle)
                val week = strings.weekLabel(state.weekNumber, state.weekDay)
                Words(
                    title,
                    listOf(week).filter { layout.showDetail },
                    layout.copy(start = StartPlace.None),
                    Tap(
                        strings.getString(Res.string.widget_openToday, "$title · $week"),
                        context.open(Route(Destination.Today)),
                    ),
                )
            }

            WidgetState.NoWorkouts -> {
                val line = strings.getString(Res.string.widget_noWorkouts)
                Message(
                    line,
                    layout,
                    Tap(
                        strings.getString(Res.string.widget_openLibrary, line),
                        context.open(Route.of(Section.WORKOUTS)),
                    ),
                )
            }

            WidgetState.Unreadable -> {
                val line = strings.getString(Res.string.widget_openKettle)
                Message(line, layout, Tap(line, context.open(Route(Destination.Today))))
            }
        }
    }
}

/** The words, which open the preview, and Start beside or under them: two targets, neither inside the other. */
@Composable
private fun Queued(
    queued: WidgetState.Queued,
    layout: WidgetLayout,
) {
    val context = LocalContext.current
    val strings = Strings()
    val start = RunnerStart.Planned(queued.start)
    val week = queued.weekNumber?.let { strings.weekLabel(it, queued.weekDay) }
    val equipment = strings.equipmentLine(queued, layout)
    val words: @Composable (GlanceModifier) -> Unit = { modifier ->
        Words(
            queued.workout,
            listOfNotNull(week?.takeIf { layout.showDetail }, equipment),
            layout,
            Tap(
                strings.getString(
                    Res.string.widget_openPreview,
                    listOfNotNull(queued.workout, week, equipment).joinToString(" · "),
                ),
                context.open(Route(Destination.WorkoutPreview, start.routeParams())),
            ),
            modifier,
        )
    }
    when (layout.start) {
        StartPlace.None -> {
            words(GlanceModifier.fillMaxSize())
        }

        StartPlace.Beside -> {
            Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                words(GlanceModifier.defaultWeight().fillMaxHeight())
                Box(GlanceModifier.padding(end = WidgetLayout.Padding)) { StartButton(queued) }
            }
        }

        StartPlace.Below -> {
            Column(GlanceModifier.fillMaxSize()) {
                words(GlanceModifier.defaultWeight().fillMaxWidth())
                Box(
                    GlanceModifier
                        .fillMaxWidth()
                        .padding(horizontal = WidgetLayout.Padding)
                        .padding(bottom = WidgetLayout.Padding),
                ) { StartButton(queued, GlanceModifier.fillMaxWidth()) }
            }
        }
    }
}

/** Starts [queued], as the card's Start does. A platform button, which is what gives it its role. */
@Composable
private fun StartButton(
    queued: WidgetState.Queued,
    modifier: GlanceModifier = GlanceModifier,
) {
    val context = LocalContext.current
    val strings = Strings()
    val description = strings.getString(Res.string.build_startAccessibility, queued.workout)
    Button(
        text = strings.getString(Res.string.programDetail_start),
        onClick = context.open(Route(Destination.Session, RunnerStart.Planned(queued.start).routeParams())),
        modifier =
            modifier
                .height(WidgetLayout.StartTarget)
                .cornerRadius(16.dp)
                .semantics { contentDescription = description },
        style = TextStyle(fontSize = KettleType.default.fontSize, fontWeight = FontWeight.Bold),
        colors =
            ButtonDefaults.buttonColors(
                backgroundColor = widgetColor { accent },
                contentColor = widgetColor { onAccent },
            ),
        maxLines = 1,
    )
}

/** "You'll need" as the preview names it, on one line, or null for a workout that lists none. */
private fun Strings.equipmentLine(
    queued: WidgetState.Queued,
    layout: WidgetLayout,
): String? {
    // With no week line, the equipment has its room.
    val shown = layout.showEquipment || (queued.weekNumber == null && layout.showDetail)
    if (!shown || queued.equipment.isEmpty()) return null
    return queued.equipment.joinToString(getString(Res.string.format_listSeparator))
}

/**
 * What a tap on some words does, and [description], which stands for all of them to a reader: the words and then
 * what a tap does, since a widget has no click label to put that in, nor a role to give.
 */
private class Tap(
    val description: String,
    val action: Action,
)

/**
 * [title] over [details], one target. Centred, except in a row with Start at its end, where the words lead from
 * the other end.
 */
@Composable
private fun Words(
    title: String,
    details: List<String>,
    layout: WidgetLayout,
    tap: Tap,
    modifier: GlanceModifier = GlanceModifier.fillMaxSize(),
) {
    val align = if (layout.start == StartPlace.Beside) TextAlign.Start else TextAlign.Center
    Column(
        modifier
            .clickable(tap.action)
            .semantics { contentDescription = tap.description }
            .padding(horizontal = WidgetLayout.Padding, vertical = WidgetLayout.verticalPadding(LocalSize.current)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            GlanceModifier.fillMaxWidth(),
            style =
                TextStyle(
                    widgetColor { text },
                    fontSize = KettleType.heading.fontSize,
                    fontWeight = FontWeight.Bold,
                    textAlign = align,
                ),
            maxLines = layout.nameLines,
        )
        details.forEach {
            Text(
                it,
                GlanceModifier.fillMaxWidth(),
                style =
                    TextStyle(
                        widgetColor { textSecondary },
                        fontSize = KettleType.small.fontSize,
                        textAlign = align,
                    ),
                maxLines = 1,
            )
        }
    }
}

/** One line in place of a workout, the whole widget its target. */
@Composable
private fun Message(
    line: String,
    layout: WidgetLayout,
    tap: Tap,
) {
    Column(
        GlanceModifier
            .fillMaxSize()
            .clickable(tap.action)
            .semantics { contentDescription = tap.description }
            .padding(horizontal = WidgetLayout.Padding, vertical = WidgetLayout.verticalPadding(LocalSize.current)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            line,
            GlanceModifier.fillMaxWidth(),
            style =
                TextStyle(
                    widgetColor { text },
                    fontSize = KettleType.small.fontSize,
                    textAlign = TextAlign.Center,
                ),
            maxLines = layout.messageLines,
        )
    }
}

/** [token] of `theme.json`'s dark scheme, whatever the phone's or Settings' is: the widget is always dark. */
private fun widgetColor(token: KettleColors.() -> Color) = ColorProvider(DarkColors.token())

/** [route] opened as its `kettle://` link, so the widget adds no way in of its own. */
private fun Context.open(route: Route): Action =
    actionStartActivity(Intent(Intent.ACTION_VIEW, route.link.toUri(), this, MainActivity::class.java))
