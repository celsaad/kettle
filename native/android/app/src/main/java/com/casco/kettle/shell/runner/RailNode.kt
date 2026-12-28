package com.casco.kettle.shell.runner

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.SessionEntry
import com.casco.kettle.domain.StopState
import com.casco.kettle.domain.TimelineStop
import com.casco.kettle.shell.i18n.strings
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.RunnerPalette
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.shell.timeline.circuitWord
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.session_comingUp_circuitRound
import org.jetbrains.compose.resources.stringResource

// Coming up's line (#415): the rail every stop hangs on, its nodes, and the circuit loop on it. All
// decorative: each stop's words carry its state for a reader ("Now", or Done as its state).

/** What sits on the rail at a stop. */
internal enum class RailNode { Stop, Now, Tick, End }

/**
 * One stop: the rail beside [content], the line drawn the stop's whole height so it meets the next
 * whatever the text's length. The line is the text's ink as far as the session has come and dim beyond:
 * above a stop when it's reached, below it once it's done. The circuit you're in draws its own
 * ([LoopCard]).
 */
@Composable
internal fun RailRow(
    node: RailNode,
    state: StopState,
    first: Boolean,
    last: Boolean,
    content: @Composable () -> Unit,
) {
    val colors = runnerColors
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(RAIL_GAP)) {
        Box(
            Modifier.width(RAIL_WIDTH).fillMaxHeight().drawBehind {
                val x = size.width / 2
                val middle = NODE_CENTER.toPx()
                val stroke = LINE.toPx()
                val reached = if (state == StopState.NEXT) colors.outline else colors.text
                val beyond = if (state == StopState.DONE) colors.text else colors.outline
                if (!first) drawLine(reached, Offset(x, 0f), Offset(x, middle), stroke)
                if (!last) drawLine(beyond, Offset(x, middle), Offset(x, size.height), stroke)
                drawNode(node, state, Offset(x, middle), colors)
            },
        )
        Box(Modifier.weight(1f).padding(bottom = if (last) 0.dp else STOP_GAP)) { content() }
    }
}

/** A node at [center]: ticked when done, ringed and dotted for the stop on screen, an empty ring ahead. */
internal fun DrawScope.drawNode(
    node: RailNode,
    state: StopState,
    center: Offset,
    colors: RunnerPalette,
) {
    val stroke = LINE.toPx()
    when (node) {
        RailNode.Tick -> {
            val half = TICK_HALF.toPx()
            val ink = if (state == StopState.NEXT) colors.outline else colors.text
            drawLine(ink, Offset(center.x - half, center.y), Offset(center.x + half, center.y), stroke)
        }

        RailNode.End -> {
            val side = STOP_NODE.toPx()
            val topLeft = Offset(center.x - side / 2, center.y - side / 2)
            val corner = CornerRadius(END_CORNER.toPx())
            drawRoundRect(colors.backgroundElement, topLeft, Size(side, side), corner)
            drawRoundRect(colors.outline, topLeft, Size(side, side), corner, style = Stroke(stroke))
        }

        RailNode.Now -> {
            drawCircle(colors.backgroundElement, NOW_NODE.toPx() / 2, center)
            drawCircle(colors.text, (NOW_NODE.toPx() - stroke) / 2, center, style = Stroke(stroke))
            drawCircle(colors.text, NOW_DOT.toPx() / 2, center)
        }

        RailNode.Stop -> {
            val radius = STOP_NODE.toPx() / 2
            if (state == StopState.DONE) {
                drawCircle(colors.text, radius, center)
                drawCheck(center, radius, colors)
            } else {
                drawCircle(colors.backgroundElement, radius, center)
                drawCircle(colors.outline, radius - stroke / 2, center, style = Stroke(stroke))
            }
        }
    }
}

private fun DrawScope.drawCheck(
    center: Offset,
    radius: Float,
    colors: RunnerPalette,
) {
    val start = Offset(center.x - CHECK_LEFT * radius, center.y)
    val elbow = Offset(center.x - CHECK_ELBOW * radius, center.y + CHECK_RISE * radius)
    val end = Offset(center.x + CHECK_RIGHT * radius, center.y - CHECK_RISE * radius)
    val path =
        Path().apply {
            moveTo(start.x, start.y)
            lineTo(elbow.x, elbow.y)
            lineTo(end.x, end.y)
        }
    drawPath(path, colors.onAccent, style = Stroke(CHECK.toPx()))
}

/**
 * The circuit you're in, as the canvas draws it: a loop on the line, open on its left, where the rail
 * itself is its edge and each member's node sits on it (#479). Inside, the round and its dots, the rests
 * it runs, each member done (with this round's logged value), now or next, and the rounds after. The rail
 * runs the loop's whole height in the reached ink, since the loop is where the session is.
 */
@Composable
internal fun LoopCard(
    stop: TimelineStop.Loop,
    last: Boolean,
    entryOf: (String) -> SessionEntry?,
) {
    val strings = strings()
    val colors = runnerColors
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                val stroke = LOOP_STROKE.toPx()
                val x = RAIL_WIDTH.toPx() / 2
                val inset = stroke / 2
                val right = size.width - inset
                val bottom = size.height - (if (last) 0f else STOP_GAP.toPx()) - inset
                val radius = CornerRadius(LOOP_CORNER.toPx())
                // Square on the left, where the rail drawn over it is the loop's edge.
                val outline =
                    Path().apply {
                        addRoundRect(
                            RoundRect(
                                Rect(x, inset, right, bottom),
                                topRight = radius,
                                bottomRight = radius,
                            ),
                        )
                    }
                drawPath(outline, colors.outline, style = Stroke(stroke))
                drawLine(colors.text, Offset(x, 0f), Offset(x, size.height), LINE.toPx())
            }
            // The gap to the next stop is inside what's drawn, so the rail runs on through it.
            .padding(bottom = if (last) 0.dp else STOP_GAP)
            .padding(top = Spacing.three, end = Spacing.three, bottom = Spacing.three),
        verticalArrangement = Arrangement.spacedBy(Spacing.two),
    ) {
        Row(Modifier.padding(start = TEXT_INSET), verticalAlignment = Alignment.CenterVertically) {
            Text(
                loopTitle(stop),
                Modifier.weight(1f),
                style = KettleType.default.copy(fontWeight = FontWeight.Bold),
                color = colors.text,
            )
            RoundDots(stop.round, stop.rounds)
        }
        Box(Modifier.padding(start = TEXT_INSET)) { Secondary(strings.loopRests(stop)) }
        stop.members.forEach { member ->
            Row(horizontalArrangement = Arrangement.spacedBy(RAIL_GAP)) {
                Canvas(Modifier.size(RAIL_WIDTH)) {
                    drawNode(nodeFor(member.state), member.state, Offset(size.width / 2, NODE_CENTER.toPx()), colors)
                }
                StateLine(
                    member.state,
                    member.step.exerciseName,
                    done = { strings.roundValue(entryOf(member.memberKey), stop.round) },
                    now = { strings.loopNowDetail(member.step, entryOf(member.memberKey)) },
                    next = { strings.aheadTarget(member.step) },
                )
            }
        }
        strings.thenRounds(stop)?.let { Box(Modifier.padding(start = TEXT_INSET)) { Secondary(it) } }
    }
}

/** A dot per round: filled behind, ringed for the one under way, dim ahead. Decorative: the line says it. */
@Composable
private fun RoundDots(
    round: Long,
    rounds: Long,
) {
    if (rounds > MAX_DOTS) return
    val colors = runnerColors
    Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(DOT_GAP)) {
        for (index in 1..rounds) {
            Canvas(Modifier.size(DOT)) {
                val radius = size.minDimension / 2
                val stroke = LINE.toPx()
                when {
                    index < round -> drawCircle(colors.text, radius)
                    index == round -> drawCircle(colors.text, radius - stroke / 2, style = Stroke(stroke))
                    else -> drawCircle(colors.outline, radius - stroke / 2, style = Stroke(stroke))
                }
            }
        }
    }
}

private val RAIL_WIDTH = 24.dp

/** The canvas's 12dp between the rail and a stop's words, on the scale. */
private val RAIL_GAP = Spacing.two + Spacing.one

/** The gap under a stop's words before the next stop's node. */
internal val STOP_GAP = Spacing.three
private val NODE_CENTER = 12.dp
private val LINE = 2.dp
private val STOP_NODE = 16.dp
private val NOW_NODE = 24.dp
private val NOW_DOT = 10.dp
private val TICK_HALF = 5.dp
private val END_CORNER = 3.dp
private val CHECK = 1.75.dp

// The tick's points, as fractions of the node's radius from its centre.
private const val CHECK_LEFT = 0.45f
private const val CHECK_ELBOW = 0.1f
private const val CHECK_RISE = 0.35f
private const val CHECK_RIGHT = 0.5f
private val LOOP_STROKE = 1.5.dp
private val LOOP_CORNER = 18.dp
private val DOT = 10.dp
private val DOT_GAP = Spacing.one

/** The loop's own lines start where its members' words do, past the rail and its gap. */
private val TEXT_INSET = RAIL_WIDTH + RAIL_GAP

/** Past this many rounds the dots stop reading as a count; the line's "round 2 of 12" carries it. */
private const val MAX_DOTS = 12

/** "Finisher · round 2 of 3", or "Circuit · round 2 of 3" for a circuit with no name (#699). */
@Composable
private fun loopTitle(stop: TimelineStop.Loop): String =
    stringResource(
        Res.string.session_comingUp_circuitRound,
        circuitWord(stop.name),
        "${stop.round}",
        "${stop.rounds}",
    )
