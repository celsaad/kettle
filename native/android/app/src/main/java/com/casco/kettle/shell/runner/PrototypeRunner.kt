package com.casco.kettle.shell.runner

// PROTOTYPE (#661, "The runner in a wide or landscape window"): throwaway, lives only on the
// prototype/adaptive-runner branch and is never merged. Three runner layouts for windows 600dp and
// wider, switched by the pill at the top (debug builds only); compact windows are untouched:
//   A: one column, scaled up: today's layout with the whole runner scaled to the window's height
//   B: two columns: the step (name, note, load) left; the counter or clock and the controls right
//   C: big number: the step and the controls left; the counter or clock alone on the right, scaled up
//   D: fill the window: reps as C with everything ~1.25x and the counter ~2.5x; hold, interval and rest
//      unsplit, the clock centred as large as the height allows
//   E: fit to space, after the timer-app and workout-app research (#679, #680): the number sized to fit
//      its region (capped), controls at 1x; timed steps one centred clock; reps split only from 840dp

import android.content.pm.ApplicationInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object ProtoRunner {
    val variants =
        listOf("A" to "One column, scaled up", "B" to "Two columns", "C" to "Big number", "D" to "Fill the window", "E" to "Fit to space")
    var variant by mutableStateOf("E")
    var wide by mutableStateOf(false)
    var widthDp by mutableStateOf(0)
    var heightDp by mutableStateOf(0)

    fun cycle(step: Int) {
        val i = variants.indexOfFirst { it.first == variant }
        variant = variants[(i + step + variants.size) % variants.size].first
    }

    val split get() = wide && variant != "A"
}

/** Variant A's scale: the runner's column fitted to the window's height, 1x at 640dp tall. */
internal fun scaleFor(heightDp: Int) = (heightDp / 640f).coerceIn(1f, 1.5f)

/** Draws [content] with every dp and sp multiplied by [scale]. */
@Composable
internal fun Scaled(
    scale: Float,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
        content()
    }
}

@Composable
internal fun ProtoRunnerSwitcher(modifier: Modifier = Modifier) {
    val debuggable = LocalContext.current.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    if (!debuggable) return
    val name = ProtoRunner.variants.first { it.first == ProtoRunner.variant }.second
    Row(
        modifier
            .statusBarsPadding()
            .padding(top = 4.dp)
            .background(Color(0xF2FFFFFF), RoundedCornerShape(50))
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Arrow("‹", "Previous variant") { ProtoRunner.cycle(-1) }
        Text(
            "${ProtoRunner.variant} · $name · ${ProtoRunner.widthDp}×${ProtoRunner.heightDp}dp",
            color = Color.Black,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
        Arrow("›", "Next variant") { ProtoRunner.cycle(1) }
    }
}

@Composable
private fun Arrow(
    glyph: String,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 40.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Text(glyph, color = Color.Black, fontSize = 22.sp) }
}

/**
 * Draws [content] at its natural size, then scales it up (never down past 1x, at most [cap]) to fill the
 * room it was given, centred. Touches follow the layer's transform.
 */
@Composable
internal fun FitToSpace(
    modifier: Modifier = Modifier,
    cap: Float = 3.2f,
    content: @Composable () -> Unit,
) {
    androidx.compose.ui.layout.Layout(content, modifier) { measurables, constraints ->
        // At the phone's width, not an unbounded one: a row that shares its width among weighted children
        // collapses to nothing when measured without a bound (the EMOM's "Reps this minute").
        val natural = minOf(constraints.maxWidth, 360.dp.roundToPx())
        val placeable =
            measurables.single().measure(
                androidx.compose.ui.unit.Constraints(maxWidth = natural, maxHeight = androidx.compose.ui.unit.Constraints.Infinity),
            )
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val f = minOf(w.toFloat() / placeable.width, h.toFloat() / placeable.height, cap).coerceAtLeast(1f)
        layout(w, h) {
            placeable.placeWithLayer((w - placeable.width) / 2, (h - placeable.height) / 2) {
                scaleX = f
                scaleY = f
            }
        }
    }
}
