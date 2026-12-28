package com.casco.kettle.shell.programs

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.Program
import com.casco.kettle.domain.leadingFirst
import com.casco.kettle.domain.programSessionsPerWeek
import com.casco.kettle.domain.programWeekNumbers
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.library.rememberProgramPlaces
import com.casco.kettle.shell.list.ListRow
import com.casco.kettle.shell.list.ListRowSeparator
import com.casco.kettle.shell.list.ScrollsIntoView
import com.casco.kettle.shell.list.selectedRow
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.LocalDetailPane
import com.casco.kettle.shell.nav.LocalNavigator
import com.casco.kettle.shell.nav.LocalTabReselects
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.ScrollsToTopOnReselect
import com.casco.kettle.shell.nav.Tab
import com.casco.kettle.shell.programdetail.PROGRAM_ID_PARAM
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.MaxContentWidth
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.shell.theme.emptyStateCard
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.programs_active
import com.casco.kettle.ui.res.programs_emptyBody
import com.casco.kettle.ui.res.programs_emptyTitle
import com.casco.kettle.ui.res.programs_emptyYamlLink
import com.casco.kettle.ui.res.programs_guideLink
import com.casco.kettle.ui.res.programs_noWeeks
import com.casco.kettle.ui.res.programs_rowDetail
import com.casco.kettle.ui.res.programs_sessionsPerWeek
import com.casco.kettle.ui.res.programs_sessionsPerWeek_zero
import com.casco.kettle.ui.res.programs_weekCount
import com.casco.kettle.ui.res.programs_weekCount_zero
import kotlinx.coroutines.flow.Flow
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/** What the Library tab draws in its Programs section (#411). */
@Composable
fun ProgramsRoute() {
    val pane = LocalDetailPane.current
    val navigator = LocalNavigator.current
    ProgramsScreen(
        LocalLatestFiles.current,
        LocalTabReselects.current,
        pane?.open ?: navigator::push,
        shown = pane?.shown,
    )
}

/**
 * Programs (#232), the library's programs as rows, under Library's tabs (#413), which hold its title
 * and New program: the rows, and the program guide as a link under them. The program Today runs leads
 * the list and reads "Active, week 3"; the rest keep the file's order (#488). [open] pushes a route,
 * a parameter so a test hears each one opened; beside Library's pane it opens a program into the pane,
 * and [shown] is the route the pane shows, whose row is drawn selected (#686).
 *
 * [reselected] carries taps on the tab already showing; one on Programs scrolls back to the top.
 */
@Composable
fun ProgramsScreen(
    files: LatestFiles,
    reselected: Flow<Tab>,
    open: (Route) -> Unit,
    clock: Clock = Clock.System,
    shown: Route? = null,
) {
    val library = files.library
    val position = rememberProgramPlaces(files, clock)?.today
    val listState = rememberLazyListState()
    ScrollsToTopOnReselect(Tab.Library, reselected, listState)

    val all = library?.programs.orEmpty()
    // The program Today steps through, the one "Active, week 3" names: with nothing logged that's the
    // file's first, and a program whose next slot names a deleted workout has no position, so it
    // neither leads nor reads Active (#488).
    val active = position?.program?.id
    val ordered = remember(all, active) { leadingFirst(all, listOfNotNull(active)) { it.id } }
    // No search (#488): the seed's programs and every pack's together fit on one screen, and a field
    // shown only past some count would change the tab's shape as the library grew. With nothing
    // between the tabs and the rows, the tabs' own line heads the list, so it takes no header rule of
    // its own either.
    val openGuide = { open(Route(Destination.ProgramGuide)) }
    val openId = shown?.takeIf { it.destination == Destination.ProgramDetail }?.params?.get(PROGRAM_ID_PARAM)
    ScrollsIntoView(listState, openId) { ordered.indexOfFirst { it.id == openId }.takeIf { it >= 0 } }

    Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = MaxContentWidth).fillMaxWidth(),
            state = listState,
            contentPadding =
                PaddingValues(
                    start = Spacing.three,
                    end = Spacing.three,
                    top = Spacing.two,
                    bottom = Spacing.four,
                ),
        ) {
            itemsIndexed(ordered, key = { _, program -> program.id }) { index, program ->
                if (index > 0) ListRowSeparator()
                val week = position?.takeIf { it.program.id == program.id }?.weekNumber
                ProgramRow(program, week, selected = program.id == openId) {
                    open(Route(Destination.ProgramDetail, mapOf(PROGRAM_ID_PARAM to program.id)))
                }
            }
            if (ordered.isNotEmpty()) item(key = "guide") { GuideLink(openGuide) }
            // Not before there is a library, so the screen never says "none" before it has looked.
            if (library != null && all.isEmpty()) item(key = "empty") { FirstRun(openGuide) }
        }
    }
}

/**
 * "Writing a program by hand", the guide the `?` in the old header opened: flush with the rows above it,
 * as the board puts it (#486), where the action's own side padding set it in.
 */
@Composable
private fun GuideLink(onClick: () -> Unit) {
    Text(
        stringResource(Res.string.programs_guideLink),
        Modifier
            .padding(top = Spacing.two)
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .wrapContentHeight(Alignment.CenterVertically),
        style = KettleType.smallMedium,
        color = KettleTheme.colors.accentText,
    )
}

/**
 * One program: its name, then "Active, week 3" in the text's ink when Today runs it at [activeWeek],
 * else how many weeks it runs, then how many sessions a week when every week holds the same number.
 */
@Composable
private fun ProgramRow(
    program: Program,
    activeWeek: Long?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = KettleTheme.colors
    val weeks = programWeekNumbers(program).size
    val lead =
        when {
            activeWeek != null -> stringResource(Res.string.programs_active, activeWeek)
            weeks == 0 -> stringResource(Res.string.programs_noWeeks)
            else -> pluralText(Res.plurals.programs_weekCount, Res.string.programs_weekCount_zero, weeks)
        }
    val sessions =
        programSessionsPerWeek(program)?.let {
            pluralText(Res.plurals.programs_sessionsPerWeek, Res.string.programs_sessionsPerWeek_zero, it)
        }
    val line = sessions?.let { stringResource(Res.string.programs_rowDetail, LEAD_MARK, it) } ?: LEAD_MARK
    val at = line.indexOf(LEAD_MARK)
    Box(Modifier.selectedRow(selected, colors.backgroundSelected).clickable(role = Role.Button, onClick = onClick)) {
        ListRow {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(program.name, style = KettleType.rowTitle, color = colors.text)
                Text(
                    buildAnnotatedString {
                        append(line.replace(LEAD_MARK, lead))
                        // Placed by position, so a language can put the two parts in its own order.
                        if (activeWeek != null && at >= 0) {
                            addStyle(
                                SpanStyle(color = colors.text, fontWeight = FontWeight.SemiBold),
                                at,
                                at + lead.length,
                            )
                        }
                    },
                    style = KettleType.small,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

/** A library with no programs at all: what programs are, and where to learn to write one. */
@Composable
private fun FirstRun(onYaml: () -> Unit) {
    val colors = KettleTheme.colors
    Column(Modifier.emptyStateCard(), verticalArrangement = Arrangement.spacedBy(FirstRunGap)) {
        Text(stringResource(Res.string.programs_emptyTitle), style = KettleType.heading, color = colors.text)
        Text(stringResource(Res.string.programs_emptyBody), style = KettleType.small, color = colors.textSecondary)
        Text(
            stringResource(Res.string.programs_emptyYamlLink),
            Modifier
                .padding(top = 2.dp)
                .heightIn(min = 48.dp)
                .clip(LinkShape)
                .border(1.dp, colors.lineStrong, LinkShape)
                .clickable(role = Role.Button, onClick = onYaml)
                .padding(LinkPadding)
                .wrapContentHeight(Alignment.CenterVertically),
            style = KettleType.smallMedium,
            color = colors.text,
        )
    }
}

private val FirstRunGap = Spacing.one + 2.dp
private val LinkShape = RoundedCornerShape(10.dp)
private val LinkPadding = PaddingValues(horizontal = Spacing.two + 2.dp, vertical = Spacing.one + 2.dp)

/** A private-use character standing in for the row's lead in its format until it's placed. */
private const val LEAD_MARK = "\uE000"
