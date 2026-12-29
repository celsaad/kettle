package com.casco.kettle.shell.runner

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.MoveUpTarget
import com.casco.kettle.domain.SessionEntry
import com.casco.kettle.domain.StopState
import com.casco.kettle.domain.TimelineStop
import com.casco.kettle.domain.comingUpTimeline
import com.casco.kettle.shell.i18n.formatClock
import com.casco.kettle.shell.i18n.strings
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.shell.timeline.circuitWord
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.common_close
import com.casco.kettle.ui.res.icon_close
import com.casco.kettle.ui.res.session_comingUp_circuitRounds
import com.casco.kettle.ui.res.session_comingUp_circuitRounds_zero
import com.casco.kettle.ui.res.session_comingUp_done
import com.casco.kettle.ui.res.session_comingUp_end
import com.casco.kettle.ui.res.session_comingUp_line
import com.casco.kettle.ui.res.session_comingUp_moveUp
import com.casco.kettle.ui.res.session_comingUp_moveUpHint
import com.casco.kettle.ui.res.session_comingUp_now
import com.casco.kettle.ui.res.session_comingUp_progress
import com.casco.kettle.ui.res.session_comingUp_progress_zero
import com.casco.kettle.ui.res.session_comingUp_rest
import com.casco.kettle.ui.res.session_comingUp_title
import org.jetbrains.compose.resources.stringResource

/**
 * Coming up as a subway map (#415): the whole session on one line, done stops ticked with what was
 * logged, the stop on screen ringed with its target (no clock: the screen behind has it), what's ahead
 * dim, standalone rests as ticks, and the circuit you're in as a loop on the line. Opens scrolled to
 * the stop on screen. An ad-hoc session has no end node. A stop ahead is a button that does it now
 * (#629) through [onMoveUp], and the hint under the count says so whenever one is.
 */
@Composable
internal fun ComingUp(
    view: RunnerView.Running,
    onClose: () -> Unit,
    onMoveUp: (MoveUpTarget) -> Unit,
) {
    val snapshot = view.snapshot
    val ends = !snapshot.adhoc
    val timeline = remember(snapshot.steps, snapshot.stepIndex) { comingUpTimeline(snapshot.steps, snapshot.stepIndex) }
    val entryOf = { memberKey: String -> snapshot.entryIndex[memberKey]?.let(view.session.entries::getOrNull) }
    val title = stringResource(Res.string.session_comingUp_title)
    val now = timeline.stops.indexOfFirst { it.state == StopState.NOW }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = maxOf(0, now - 1))
    // The backdrop is hidden from a reader: the × and the sheet's grabber already close it, and a "Close"
    // covering the whole screen would only be one more stop to swipe past.
    OverlaySheet(null, onClose, title) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(title, Modifier.semantics { heading() }, style = KettleType.heading, color = runnerColors.text)
                Secondary(
                    pluralText(
                        Res.plurals.session_comingUp_progress,
                        Res.string.session_comingUp_progress_zero,
                        timeline.total,
                        "${timeline.done}",
                    ),
                )
                // The rows look alike whether or not a tap does anything, so without this nobody finds it.
                if (timeline.stops.any { it.moveUp != null }) {
                    Secondary(stringResource(Res.string.session_comingUp_moveUpHint))
                }
            }
            SymbolButton(
                Res.drawable.icon_close,
                stringResource(Res.string.common_close),
                onClose,
                look = SymbolLook.Close,
            )
        }
        LazyColumn(Modifier.heightIn(max = LIST_MAX_HEIGHT), state = list) {
            itemsIndexed(timeline.stops) { index, stop ->
                StopRow(stop, first = index == 0, last = !ends && index == timeline.stops.lastIndex, entryOf, onMoveUp)
            }
            if (ends) {
                item {
                    RailRow(RailNode.End, StopState.NEXT, first = timeline.stops.isEmpty(), last = true) {
                        Column(Modifier.semantics(mergeDescendants = true) {}) {
                            Text(
                                stringResource(Res.string.session_comingUp_end),
                                style = KettleType.default,
                                color = runnerColors.text,
                            )
                            strings().afterLastRound(timeline.stops.lastOrNull())?.let { Secondary(it) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StopRow(
    stop: TimelineStop,
    first: Boolean,
    last: Boolean,
    entryOf: (String) -> SessionEntry?,
    onMoveUp: (MoveUpTarget) -> Unit,
) {
    val strings = strings()
    val doItNow = Modifier.doItNow(stop.moveUp, stringResource(Res.string.session_comingUp_moveUp), onMoveUp)
    // The 48dp floor goes on the words, inside the row, so the rail stretches with it: on a box around
    // the row it left the line broken under each stop ahead. Less the gap the row adds below them, so a
    // stop ahead is the target's height and no taller.
    val gap = if (last) 0.dp else STOP_GAP
    val floor = if (stop.moveUp != null) Modifier.heightIn(min = MinTarget - gap) else Modifier
    when (stop) {
        is TimelineStop.Exercise -> {
            Box(doItNow) {
                RailRow(nodeFor(stop.state), stop.state, first, last) {
                    Box(floor) {
                        StateLine(
                            stop.state,
                            stop.step.exerciseName,
                            done = { strings.doneDetail(stop, entryOf(stop.memberKey)) },
                            now = { strings.nowDetail(stop.step) },
                            next = { strings.nextDetail(stop) },
                        )
                    }
                }
            }
        }

        is TimelineStop.Rest -> {
            RailRow(RailNode.Tick, stop.state, first, last) {
                val done = stringResource(Res.string.session_comingUp_done)
                Text(
                    stringResource(Res.string.session_comingUp_rest, formatClock(stop.seconds)),
                    // A tick says nothing to a reader, so a rest behind says so, as a done exercise does.
                    Modifier.semantics { if (stop.state == StopState.DONE) stateDescription = done },
                    style = KettleType.small,
                    color = if (stop.state == StopState.NOW) runnerColors.text else runnerColors.textSecondary,
                )
            }
        }

        // On the rail rather than beside it (#479): the loop's left edge is the line, its members' nodes on it.
        is TimelineStop.Loop -> {
            LoopCard(stop, last, entryOf)
        }

        is TimelineStop.Circuit -> {
            Box(doItNow) {
                RailRow(RailNode.Stop, stop.state, first, last) {
                    val kicker =
                        pluralText(
                            Res.plurals.session_comingUp_circuitRounds,
                            Res.string.session_comingUp_circuitRounds_zero,
                            stop.rounds,
                            circuitWord(stop.name),
                        )
                    val names = stop.names.joinToString(" · ")
                    Box(floor) {
                        if (stop.state == StopState.DONE) DoneLine(kicker, names) else NextLine(kicker, names)
                    }
                }
            }
        }
    }
}

/**
 * A stop that can be done now as a button, its words its name and [label] what a tap does; the row as
 * it was otherwise, so a stop behind, the one on screen and a rest aren't announced as buttons. Its
 * height is the floor's, which goes on the words rather than here.
 */
private fun Modifier.doItNow(
    target: MoveUpTarget?,
    label: String,
    onMoveUp: (MoveUpTarget) -> Unit,
): Modifier =
    if (target == null) {
        this
    } else {
        clickable(role = Role.Button, onClickLabel = label) { onMoveUp(target) }
    }

/** A stop's node on the rail: ringed and dotted for the one on screen, a plain stop otherwise. */
internal fun nodeFor(state: StopState): RailNode = if (state == StopState.NOW) RailNode.Now else RailNode.Stop

/** A stop's words by its state, the sheet's and the loop's alike: ticked and logged, Now and its target, or ahead. */
@Composable
internal fun StateLine(
    state: StopState,
    name: String,
    done: () -> String?,
    now: () -> String,
    next: () -> String?,
) {
    when (state) {
        StopState.DONE -> DoneLine(name, done())
        StopState.NOW -> NowStop(name, now())
        StopState.NEXT -> NextLine(name, next())
    }
}

/** "✓ Inverted Rows · 3 sets · 10, 9, 8": the name in the text's ink, the rest secondary. Read as done. */
@Composable
internal fun DoneLine(
    name: String,
    detail: String?,
) {
    val done = stringResource(Res.string.session_comingUp_done)
    StopText(name, detail, Modifier.semantics(mergeDescendants = true) { stateDescription = done })
}

/**
 * A stop ahead, as one text. No merge boundary of its own, which a single text doesn't need: one would
 * keep its words out of a tappable row's button, which would then be announced with no name (#629).
 */
@Composable
internal fun NextLine(
    name: String,
    detail: String?,
) = StopText(name, detail, Modifier)

@Composable
private fun StopText(
    name: String,
    detail: String?,
    modifier: Modifier,
) {
    val ink = runnerColors.text
    // The bundle's own "name · detail", so a language can order the two its way. The name goes in as a
    // mark and is put back where the mark landed, so it takes the ink by position, whatever the detail says.
    val line = if (detail == null) NAME_MARK else stringResource(Res.string.session_comingUp_line, detail, NAME_MARK)
    val start = line.indexOf(NAME_MARK)
    Text(
        buildAnnotatedString {
            append(line.replace(NAME_MARK, name))
            if (start >=
                0
            ) {
                addStyle(SpanStyle(color = ink, fontWeight = FontWeight.SemiBold), start, start + name.length)
            }
        },
        modifier,
        style = KettleType.default,
        color = runnerColors.textSecondary,
    )
}

/** The stop on screen: "Now", its name large, and its target. */
@Composable
internal fun NowStop(
    name: String,
    detail: String,
) {
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(Spacing.half)) {
        Text(
            stringResource(Res.string.session_comingUp_now),
            style = KettleType.small.copy(fontWeight = FontWeight.Bold),
            color = runnerColors.text,
        )
        Text(name, style = KettleType.heading, color = runnerColors.text)
        Text(detail, style = KettleType.small, color = runnerColors.textSecondary)
    }
}

private val LIST_MAX_HEIGHT = 520.dp

/** A private-use character standing in for the name in the line's format until it's placed. */
private const val NAME_MARK = "\uE000"
