package com.casco.kettle.shell.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.MatchedBy
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.matchSpans
import com.casco.kettle.domain.rankByNameThen
import com.casco.kettle.shell.describe.equipmentListText
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.i18n.deviceUnitSystem
import com.casco.kettle.shell.list.FieldShape
import com.casco.kettle.shell.list.ListHeaderRule
import com.casco.kettle.shell.list.ListRow
import com.casco.kettle.shell.list.ListRowSeparator
import com.casco.kettle.shell.list.NoResults
import com.casco.kettle.shell.list.ScrollsIntoView
import com.casco.kettle.shell.list.SearchBar
import com.casco.kettle.shell.list.fieldFill
import com.casco.kettle.shell.list.selectedRow
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.LocalDetailPane
import com.casco.kettle.shell.nav.LocalNavigator
import com.casco.kettle.shell.nav.LocalTabReselects
import com.casco.kettle.shell.nav.Route
import com.casco.kettle.shell.nav.ScrollsToTopOnReselect
import com.casco.kettle.shell.nav.Tab
import com.casco.kettle.shell.theme.KettleDropdownMenu
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.MaxContentWidth
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.shell.theme.TypeIcon
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.icon_filter
import com.casco.kettle.ui.res.library_filterAll
import com.casco.kettle.ui.res.library_filterAllTypes
import com.casco.kettle.ui.res.library_filterAmrap
import com.casco.kettle.ui.res.library_filterCardio
import com.casco.kettle.ui.res.library_filterEmom
import com.casco.kettle.ui.res.library_filterForTime
import com.casco.kettle.ui.res.library_filterHiit
import com.casco.kettle.ui.res.library_filterHold
import com.casco.kettle.ui.res.library_filterLoaded
import com.casco.kettle.ui.res.library_filterReps
import com.casco.kettle.ui.res.library_filterType
import com.casco.kettle.ui.res.library_searchPlaceholder
import com.casco.kettle.ui.res.library_searchPlaceholder_zero
import com.casco.kettle.ui.res.library_typedSummary
import com.casco.kettle.ui.res.library_withEquipment
import kotlinx.coroutines.flow.Flow
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.reflect.KClass

/** What the Library tab draws in its Exercises section. */
@Composable
fun LibraryRoute() {
    val pane = LocalDetailPane.current
    val navigator = LocalNavigator.current
    LibraryScreen(LocalLatestFiles.current, LocalTabReselects.current, pane?.open ?: navigator::push, pane?.shown)
}

/**
 * The library's exercises as rows (#234), under Library's tabs (#413), which hold its title and New
 * exercise: a search, the Type filter beside it, and rows that name each one's type before its target
 * and its equipment after it. The search finds names first, then equipment as the row shows it (#394).
 * [open] is a push, a parameter so a test hears each one; beside Library's pane it opens into the pane,
 * and [shown] is the route the pane shows, whose row is drawn selected (#686).
 *
 * [reselected] carries taps on the tab already showing; one on Library scrolls back to the top.
 */
@Composable
fun LibraryScreen(
    files: LatestFiles,
    reselected: Flow<Tab>,
    open: (Route) -> Unit,
    shown: Route? = null,
) {
    val listState = rememberLazyListState()
    ScrollsToTopOnReselect(Tab.Library, reselected, listState)
    val units = files.preferences?.unitSystem ?: deviceUnitSystem(LocalConfiguration.current.locales[0])

    var query by rememberSaveable { mutableStateOf("") }
    // An index into Filters, since a class doesn't survive saved state.
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val library = files.library
    val all = remember(library) { library?.exercises.orEmpty().filter { it.config !is ExerciseConfig.Rest } }
    // Each exercise's equipment as its row says it, in the reader's language, which is also what the
    // search reads: a reader searches the words on screen, never the file's keys. Built on every
    // recomposition, since the names are resources read in composition; a library is small, and the
    // map's equality keeps the ranking below from rerunning unless a name changed.
    val equipment = all.associate { it.id to equipmentListText(it.equipment) }
    val visible =
        remember(all, filter, query, equipment) {
            val type = Filters[filter].type
            val kept = if (type == null) all else all.filter { type.isInstance(it.config) }
            rankByNameThen(kept, query, { it.name }) { equipment[it.id].orEmpty() }
        }

    val openId = shown?.takeIf { it.destination == Destination.ExerciseDetail }?.params?.get(EXERCISE_PARAM)
    // After the header, which is item 0.
    ScrollsIntoView(listState, openId) { visible.indexOfFirst { it.item.id == openId }.takeIf { it >= 0 }?.plus(1) }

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
            item(key = "header") { SearchAndFilter(query, { query = it }, visible.size, filter) { filter = it } }
            itemsIndexed(visible, key = { _, ranked -> ranked.item.id }) { index, ranked ->
                val exercise = ranked.item
                if (index > 0) ListRowSeparator()
                ExerciseRow(
                    exercise,
                    units,
                    equipment[exercise.id].orEmpty(),
                    Found(query, ranked.by),
                    Modifier
                        .selectedRow(exercise.id == openId, KettleTheme.colors.backgroundSelected)
                        .clickable(role = Role.Button) {
                            open(Route(Destination.ExerciseDetail, mapOf(EXERCISE_PARAM to exercise.id)))
                        },
                )
            }
            // No first-run card, unlike Programs: a library with no exercises is reachable only by deleting
            // every seeded one, and RN never had one. A search or a filter that empties the list does say
            // so, since a blank body under intact chrome reads as a broken screen.
            if (all.isNotEmpty() && visible.isEmpty()) item(key = "no-results") { NoResults(query) }
        }
    }
}

/**
 * The search, the Type filter beside it, and the rule that starts the list. The placeholder counts [found],
 * what the filter left rather than the whole library: with Reps chosen and nothing typed, it describes
 * that subset, and the honest count is its own.
 */
@Composable
private fun SearchAndFilter(
    query: String,
    onQuery: (String) -> Unit,
    found: Int,
    filter: Int,
    onFilter: (Int) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.two)) {
        SearchBar(
            query,
            onQuery,
            pluralText(Res.plurals.library_searchPlaceholder, Res.string.library_searchPlaceholder_zero, found),
            Modifier.weight(1f),
        )
        TypeFilter(filter, onFilter)
    }
    ListHeaderRule()
}

/** A type chip: its label and the config class it keeps, null for All. */
private class Filter(
    val label: StringResource,
    val type: KClass<out ExerciseConfig>?,
)

/**
 * The type shortcuts, in the order a library tends to hold them: every type but rest, which is block
 * structure rather than something anyone browses for, and never lists here.
 */
private val Filters =
    listOf(
        Filter(Res.string.library_filterAll, null),
        Filter(Res.string.library_filterHiit, ExerciseConfig.Hiit::class),
        Filter(Res.string.library_filterReps, ExerciseConfig.Reps::class),
        Filter(Res.string.library_filterHold, ExerciseConfig.TimedHold::class),
        Filter(Res.string.library_filterLoaded, ExerciseConfig.LoadedDistance::class),
        Filter(Res.string.library_filterEmom, ExerciseConfig.Emom::class),
        Filter(Res.string.library_filterAmrap, ExerciseConfig.Amrap::class),
        Filter(Res.string.library_filterForTime, ExerciseConfig.ForTime::class),
        Filter(Res.string.library_filterCardio, ExerciseConfig.Cardio::class),
    )

/**
 * The Type button and its menu (#413), where seven chips scrolled sideways: "Type" until one is chosen,
 * then that type's name, so a filtered list says so. Its visible words are its name, which Voice Access
 * matches; what it's set to is its state ("all types", "Hold"), and it says whether the menu is open. Each
 * item is selectable, so a reader hears which is on.
 */
@Composable
private fun TypeFilter(
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val colors = KettleTheme.colors
    var open by remember { mutableStateOf(false) }
    val all = selected == ALL
    val chosen = stringResource(Filters[selected].label)
    val state = if (all) stringResource(Res.string.library_filterAllTypes) else chosen
    Box(Modifier.padding(top = Spacing.three)) {
        Row(
            Modifier
                .heightIn(min = 48.dp)
                .clip(FieldShape)
                .background(fieldFill())
                .clickable(role = Role.Button) { open = true }
                .semantics {
                    stateDescription = state
                    if (open) {
                        collapse {
                            open = false
                            true
                        }
                    } else {
                        expand {
                            open = true
                            true
                        }
                    }
                }.padding(horizontal = Spacing.two + 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.one + 2.dp),
        ) {
            // Decorative: the button is named by its words and its state; the icon says filter (#486).
            TypeIcon(Res.drawable.icon_filter, KettleType.smallMedium, colors.text)
            Text(
                if (all) stringResource(Res.string.library_filterType) else chosen,
                style = KettleType.smallMedium,
                color = colors.text,
            )
        }
        KettleDropdownMenu(open, { open = false }, containerColor = colors.backgroundElement) {
            Filters.forEachIndexed { index, item ->
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(item.label),
                            style = KettleType.default,
                            color = colors.text,
                            fontWeight = if (index == selected) FontWeight.Bold else null,
                        )
                    },
                    onClick = {
                        onSelect(index)
                        open = false
                    },
                    modifier = Modifier.semantics { this.selected = index == selected },
                )
            }
        }
    }
}

/** What a search found a row by, so the row can draw the match: [by] is null when nothing was typed. */
private class Found(
    val query: String,
    val by: MatchedBy?,
) {
    /** Where the search matched [name], if it found the row by its name. */
    fun inName(name: String): List<IntRange> =
        if (by == MatchedBy.Name) matchSpans(name, query, MatchedBy.Name) else emptyList()

    /**
     * Where it matched [equipment] within [line], if it found the row by its equipment only. The bundle
     * places the list, so it's found by where it lands rather than assumed to come last.
     */
    fun inLine(
        line: String,
        equipment: String,
    ): List<IntRange> {
        if (by != MatchedBy.Also || equipment.isEmpty()) return emptyList()
        val at = line.lastIndexOf(equipment)
        return matchSpans(equipment, query, MatchedBy.Also).map { (it.first + at)..(it.last + at) }
    }
}

/**
 * One exercise: its name, then its type, its target in the reader's units and its equipment, "Reps · 4 ×
 * 8–12 · 48.5 lb · Dumbbell, Bench". With equipment the line is held to one line, ending in an ellipsis,
 * so tagged and untagged rows stand the same height; the whole line still reaches TalkBack and Exercise
 * detail lists it whole. A row with no equipment is as it was. [found] marks what the search matched: an
 * underline in the name, or the matched words in ink on the line, so a row found only by its equipment
 * shows why it's there. [modifier] makes it the button that opens the exercise, drawn selected while
 * Library's pane shows it (#686).
 */
@Composable
private fun ExerciseRow(
    exercise: Exercise,
    units: UnitSystem,
    equipment: String,
    found: Found,
    modifier: Modifier = Modifier,
) {
    val colors = KettleTheme.colors
    val type = typeLabel(exercise.config)
    val summary = exerciseTarget(exercise.config, units)
    // Placeholders are numbered alphabetically: summary, then type; equipment, then summary.
    val typed = type?.let { stringResource(Res.string.library_typedSummary, summary, stringResource(it)) } ?: summary
    val line = if (equipment.isEmpty()) typed else stringResource(Res.string.library_withEquipment, equipment, typed)
    Box(modifier) {
        ListRow {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    marked(
                        exercise.name,
                        found.inName(exercise.name),
                        SpanStyle(textDecoration = TextDecoration.Underline),
                    ),
                    style = KettleType.rowTitle,
                    color = colors.text,
                )
                Text(
                    marked(
                        line,
                        found.inLine(line, equipment),
                        SpanStyle(color = colors.text, fontWeight = FontWeight.SemiBold),
                    ),
                    style = KettleType.small,
                    color = colors.textSecondary,
                    maxLines = if (equipment.isEmpty()) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** [text] with [style] over each of [spans]. */
private fun marked(
    text: String,
    spans: List<IntRange>,
    style: SpanStyle,
): AnnotatedString =
    buildAnnotatedString {
        append(text)
        spans.forEach { addStyle(style, it.first, it.last + 1) }
    }

/** A type's short name, "Reps" or "Hold", as the filter and the rows name it; null for rest, never listed. */
internal fun typeLabel(config: ExerciseConfig): StringResource? =
    Filters.firstOrNull { it.type?.isInstance(config) == true }?.label

/** [Filters]' index for All, the filter that keeps everything. */
private const val ALL = 0
