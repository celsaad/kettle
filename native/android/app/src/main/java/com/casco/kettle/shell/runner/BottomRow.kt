package com.casco.kettle.shell.runner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.RunnerCommand
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.shell.theme.TypeIcon
import com.casco.kettle.shell.theme.rememberWidestText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.icon_back
import com.casco.kettle.ui.res.icon_pause
import com.casco.kettle.ui.res.icon_play
import com.casco.kettle.ui.res.icon_skip
import com.casco.kettle.ui.res.icon_stop
import com.casco.kettle.ui.res.session_done
import com.casco.kettle.ui.res.session_pause
import com.casco.kettle.ui.res.session_prev
import com.casco.kettle.ui.res.session_resume
import com.casco.kettle.ui.res.session_skip
import org.jetbrains.compose.resources.stringResource

/**
 * The runner's one bottom row (#409): Back on the left, the main action in the middle, and the step's
 * way out (Skip or Done) on the right. On a screen the clock runs, the main action is Pause, the safe
 * thing to hit from the floor, and the way out moves to the side. [back] null leaves its slot out,
 * which only the rest screen does, and only while Undo is there to step back with instead.
 *
 * Back is the engine's Prev, so on a work screen reached straight from a logged step (a set with no rest
 * after it, the next member of a circuit) it takes that step's log back as it returns to it. It has to:
 * going back is going back to redo the step, and logging it again over its old log would record it twice.
 */
@Composable
internal fun BottomRow(
    main: RowAction,
    back: (() -> Unit)?,
    side: RowAction? = null,
) {
    val backAction = back?.let { RowAction(stringResource(Res.string.session_prev), Res.drawable.icon_back, it) }
    val slots = listOfNotNull(backAction, side)
    val backWidth = backAction?.let { slotWidth(it) }
    val sideWidth = side?.let { slotWidth(it) }
    val mainWidth = rememberWidestText(main.sizedFor, KettleType.heading) + MAIN_INSET * 2
    BoxWithConstraints {
        // At 200% text "Voltar", "Continuar" and "Concluir" can't share one line at any split, and the
        // main action's word broke mid-word (#469). Then it takes a line of its own, over the slots.
        val need = listOfNotNull(backWidth, sideWidth).fold(mainWidth) { sum, width -> sum + width + Spacing.two }
        if (need <= maxWidth) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.two),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                backAction?.let { SlotButton(it, Modifier.width(backWidth!!)) }
                MainButton(main, Modifier.weight(1f))
                side?.let { SlotButton(it, Modifier.width(sideWidth!!)) }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.two)) {
                MainButton(main, Modifier.fillMaxWidth())
                if (slots.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.two)) {
                        // Back stays on the left and the way out on the right, as on one line.
                        backAction?.let { SlotButton(it, Modifier.weight(1f)) }
                        side?.let { SlotButton(it, Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/** A side slot's width: 64dp, or what the widest of its words needs. */
@Composable
private fun slotWidth(action: RowAction): Dp =
    maxOf(SLOT_WIDTH, rememberWidestText(action.sizedFor, SlotLabel) + SLOT_INSET * 2)

/**
 * The filled one, the field's inverse: its ink with the field's colour on it, never orange. Its symbol
 * sits beside the words, or above them when the two can't share a line: at 200% text, between two
 * side slots, "Pausar" beside its symbol broke as "Pausa / r" (#469).
 */
@Composable
private fun MainButton(
    action: RowAction,
    modifier: Modifier,
) {
    val words = rememberWidestText(listOf(action.label), KettleType.heading)
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier
            .heightIn(min = ROW_HEIGHT)
            .clip(RowShape)
            .background(runnerColors.accent)
            .clickable(role = Role.Button, onClick = action.onClick)
            .padding(horizontal = MAIN_INSET, vertical = Spacing.one),
        contentAlignment = Alignment.Center,
    ) {
        val symbol = with(density) { KettleType.heading.fontSize.toDp() }
        val beside = action.icon == null || words + symbol + Spacing.two <= maxWidth
        val icon = @Composable { action.icon?.let { TypeIcon(it, KettleType.heading, runnerColors.onAccent) } }
        val label =
            @Composable {
                Text(
                    action.label,
                    style = KettleType.heading,
                    color = runnerColors.onAccent,
                    textAlign = TextAlign.Center,
                )
            }
        if (beside) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.two, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                icon()
                label()
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                icon()
                label()
            }
        }
    }
}

/**
 * A side slot: a symbol over its word, 64dp wide unless a translation needs more, and named by that
 * word, so Voice Control matches what's on screen.
 */
@Composable
private fun SlotButton(
    action: RowAction,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .widthIn(min = SLOT_WIDTH)
            .heightIn(min = ROW_HEIGHT)
            .clip(RowShape)
            .border(SLOT_BORDER, runnerColors.outline, RowShape)
            .clickable(role = Role.Button, onClick = action.onClick)
            // 8dp, not 4: at 200% text the word grew to the slot's edge and touched its outline (#469).
            // The slot widens past 64dp instead, which the main button gives up.
            .padding(horizontal = SLOT_INSET, vertical = Spacing.two),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.one, Alignment.CenterVertically),
    ) {
        action.icon?.let { TypeIcon(it, KettleType.heading, runnerColors.text) }
        Text(
            action.label,
            style = SlotLabel,
            color = runnerColors.text,
            textAlign = TextAlign.Center,
        )
    }
}

/** The Done side slot: the way out of a step only a tap ends, or one ended early. */
@Composable
internal fun doneAction(context: StepContext) =
    RowAction(stringResource(Res.string.session_done), Res.drawable.icon_stop, context::advance)

/** The Skip side slot: leaving early a step whose clock would end it. */
@Composable
internal fun skipAction(context: StepContext) =
    RowAction(stringResource(Res.string.session_skip), Res.drawable.icon_skip, context::advance)

/**
 * Pause, or Resume while paused: the main action on a clock's screen and on a paused rest, and the side
 * slot on an AMRAP. Sized for both words, so the tap that flips it doesn't move it.
 */
@Composable
internal fun pauseAction(context: StepContext): RowAction {
    val toggle = { context.send(RunnerCommand.TogglePause) }
    val pause = stringResource(Res.string.session_pause)
    val resume = stringResource(Res.string.session_resume)
    val both = listOf(pause, resume)
    return if (context.paused) {
        RowAction(resume, Res.drawable.icon_play, toggle, both)
    } else {
        RowAction(pause, Res.drawable.icon_pause, toggle, both)
    }
}

/**
 * The runner's small outlined action, Undo's, Try's, End's and Remove's: a 44dp pill centred in its
 * 48dp target, as the canvas draws them, and never filled, so none can be taken for the main action.
 * Named by its own words.
 */
@Composable
internal fun OutlinedPill(
    label: String,
    onClick: () -> Unit,
    minWidth: Dp = 0.dp,
    onClickLabel: String? = null,
) = Pill(label, onClick, minWidth, filled = false, onClickLabel)

/** The pill filled, for the one place it is a sheet's own main action: the Sets sheet's Done. */
@Composable
internal fun FilledPill(
    label: String,
    onClick: () -> Unit,
) = Pill(label, onClick, 0.dp, filled = true)

/**
 * The pill both draw. The words are centred by the box: a Text stretched to a minimum height draws its
 * line at the top of it.
 */
@Composable
private fun Pill(
    label: String,
    onClick: () -> Unit,
    minWidth: Dp,
    filled: Boolean,
    onClickLabel: String? = null,
) {
    Box(
        Modifier
            .sizeIn(minWidth = MinTarget, minHeight = MinTarget)
            .clickable(role = Role.Button, onClickLabel = onClickLabel, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .heightIn(min = PILL_HEIGHT)
                .widthIn(min = minWidth)
                .clip(CircleShape)
                .then(
                    if (filled) {
                        Modifier.background(runnerColors.accent)
                    } else {
                        Modifier.border(SLOT_BORDER, runnerColors.outline, CircleShape)
                    },
                ).padding(horizontal = Spacing.three),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = SlotLabel, color = if (filled) runnerColors.onAccent else runnerColors.text)
        }
    }
}

/** The canvas's 72dp row: taller than the 48dp minimum, being the controls a hand lands on unlooking. */
internal val ROW_HEIGHT = 72.dp
private val SLOT_WIDTH = 64.dp

/** The bottom area's and the End pill's outline: one weight, so the controls read as one set. */
internal val SLOT_BORDER = 1.5.dp

/** The side slots' words and Undo's: one style, so the controls in the bottom area can't drift apart. */
internal val SlotLabel: TextStyle
    @Composable
    @ReadOnlyComposable
    get() = KettleType.smallMedium.copy(fontWeight = FontWeight.SemiBold)

/** The canvas's pill, inside its 48dp target. */
private val PILL_HEIGHT = 44.dp
private val RowShape = RoundedCornerShape(20.dp)

/** The side slot's and the main button's side padding, read by the row's fit check as by their layout. */
private val SLOT_INSET = Spacing.two
private val MAIN_INSET = Spacing.two
