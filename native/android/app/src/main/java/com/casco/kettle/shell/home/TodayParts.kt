package com.casco.kettle.shell.home

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.casco.kettle.shell.i18n.formatLongDate
import com.casco.kettle.shell.list.ListRow
import com.casco.kettle.shell.list.RowStartButton
import com.casco.kettle.shell.list.StartGlyph
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.shell.theme.TypeIcon
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.common_settings
import com.casco.kettle.ui.res.icon_settings
import com.casco.kettle.ui.res.today_allWorkouts
import com.casco.kettle.ui.res.today_emptySession
import com.casco.kettle.ui.res.today_emptySessionDetail
import com.casco.kettle.ui.res.today_offThePlan
import com.casco.kettle.ui.res.today_startEmpty
import com.casco.kettle.ui.res.today_title
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

// Today's own pieces (#412): the date over the title, "Off the plan"'s heading and its empty session.

/**
 * The date, "Today", and the gear that is the app's only way to Settings: a hairline 44dp circle inside
 * a 48dp target, icon-only, so it carries the name. The date in the locale's order, read at [now].
 */
@Composable
internal fun TitleRow(
    now: Instant,
    onSettings: () -> Unit,
) {
    val colors = KettleTheme.colors
    val settings = stringResource(Res.string.common_settings)
    val locale = LocalConfiguration.current.locales[0]
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                formatLongDate(now, locale, TimeZone.currentSystemDefault()),
                style = KettleType.small,
                color = colors.textSecondary,
            )
            Text(
                stringResource(Res.string.today_title),
                Modifier.semantics { heading() },
                style = KettleType.subtitle,
                color = colors.text,
            )
        }
        Box(
            Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                // The press ripple the circle's shape, not the target's square around it.
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onSettings)
                .semantics { contentDescription = settings },
            contentAlignment = Alignment.Center,
        ) {
            // The board's 44dp circle, edged and unfilled (#486): a filled square read as a second card. The
            // edge is lineStrong, a control's 3:1, not the board's decorative hairline (#718).
            Box(
                Modifier
                    .size(GEAR_SIZE)
                    .border(1.dp, colors.lineStrong, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                TypeIcon(Res.drawable.icon_settings, KettleType.default, colors.text)
            }
        }
    }
}

/** "Off the plan", and "All workouts" beside it once there are any, opening Library's Workouts. */
@Composable
internal fun OffThePlanHeader(
    hasWorkouts: Boolean,
    onAllWorkouts: () -> Unit,
) {
    Row(Modifier.padding(top = Spacing.four), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(Res.string.today_offThePlan),
            Modifier.weight(1f).semantics { heading() },
            style = KettleType.heading,
            color = KettleTheme.colors.text,
        )
        if (hasWorkouts) HomeLink(stringResource(Res.string.today_allWorkouts), Modifier, onAllWorkouts)
    }
}

/** Empty session, as a row like the workouts beside it, its start a plus: it begins with nothing. */
@Composable
internal fun EmptySessionRow(onStart: () -> Unit) {
    val colors = KettleTheme.colors
    ListRow {
        Column(
            Modifier.weight(1f).heightIn(min = 48.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(stringResource(Res.string.today_emptySession), style = KettleType.rowTitle, color = colors.text)
            Text(
                stringResource(Res.string.today_emptySessionDetail),
                style = KettleType.small,
                color = colors.textSecondary,
            )
        }
        RowStartButton(stringResource(Res.string.today_startEmpty), StartGlyph.Plus, onStart)
    }
}

private val GEAR_SIZE = 44.dp
