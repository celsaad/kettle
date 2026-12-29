package com.casco.kettle.shell.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A card's surface: the raised fill, a hairline border, rounded [radius]. One privileged object, per
 * AGENTS.md's card-versus-rows rule; a list of peers is rows instead. Padding is the caller's, since
 * RN's cards each set their own. A card that is itself a control (Support's tips) passes `lineStrong` as
 * its [edge]: the hairline is decoration, and the fill is only 1.09:1 against the page (#718).
 */
@Composable
fun Modifier.card(
    radius: Dp = CardRadius,
    edge: Color = KettleTheme.colors.border,
): Modifier {
    val shape = RoundedCornerShape(radius)
    return clip(shape)
        .background(KettleTheme.colors.backgroundElement)
        .border(1.dp, edge, shape)
}

/** RN's `borderRadius: 14` on Stats' tiles and chart cards. */
val CardRadius = 14.dp

/**
 * The card an empty list shows in place of rows, a search's or a first run's: RN's `borderRadius: 16`
 * on both, with their padding, and the gap above it from the list's header rule.
 */
@Composable
fun Modifier.emptyStateCard(): Modifier =
    padding(top = Spacing.three)
        .fillMaxWidth()
        .card(16.dp)
        .padding(Spacing.three)
