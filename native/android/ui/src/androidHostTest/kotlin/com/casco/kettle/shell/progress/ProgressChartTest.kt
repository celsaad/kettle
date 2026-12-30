package com.casco.kettle.shell.progress

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.CHART_HEIGHT
import com.casco.kettle.domain.ProgressSession
import com.casco.kettle.domain.RecordKind
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.progressChartLayout
import com.casco.kettle.shell.nav.shellRule
import com.casco.kettle.shell.theme.KettleTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Instant

/**
 * The chart as it is drawn, which has no semantics to ask. Heard as the text it draws and where, since
 * Robolectric leaves no ink for text; at 1 pixel a dp, so the layout's numbers are pixels.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "pt-w400dp-h800dp-mdpi")
class ProgressChartTest {
    @get:Rule
    val compose = shellRule()

    @Test
    fun `each axis label sits just over the line of its value, the unit on the top one`() {
        val window = Instant.parse("2026-01-01T00:00:00Z")..Instant.parse("2026-02-01T00:00:00Z")
        val sessions = listOf(ProgressSession(window.start, 150.0, newBest = true))
        lateinit var chart: View
        compose.runOnUiThread {
            chart =
                ComposeView(compose.activity).apply {
                    setContent {
                        KettleTheme(darkTheme = false) {
                            Box(Modifier.size(WIDTH.dp, CHART_HEIGHT.dp)) {
                                ProgressChart(
                                    sessions,
                                    window,
                                    Readings(RecordKind.HeaviestSet, UnitSystem.METRIC),
                                    dateLabel = { "" },
                                )
                            }
                        }
                    }
                }
            compose.activity.setContentView(chart)
        }

        val texts = compose.runOnIdle { TextCanvas().also { chart.draw(it) }.texts }

        // The line each label is just over, none for one adrift; the dates, blank here, sit under them all.
        val ticks = progressChartLayout(sessions, window, WIDTH.toFloat()).ticks
        val lines =
            texts.filterKeys { it.isNotEmpty() }.mapValues { (_, baseline) ->
                ticks.firstOrNull { it.y - baseline in 0f..NEAR }?.value
            }
        assertEquals(mapOf("0" to 0.0, "50" to 50.0, "100" to 100.0, "150 kg" to 150.0), lines)
    }

    /** Keeps each run of text drawn on it, and its baseline. */
    private class TextCanvas : Canvas(Bitmap.createBitmap(WIDTH, CHART_HEIGHT.toInt(), Bitmap.Config.ARGB_8888)) {
        val texts = mutableMapOf<String, Float>()

        private fun keep(
            text: String,
            y: Float,
        ) {
            val at = floatArrayOf(0f, y)
            @Suppress("DEPRECATION") // The one way to ask a canvas where it has been moved to.
            Matrix().also { getMatrix(it) }.mapPoints(at)
            texts[text] = at[1]
        }

        override fun drawTextRun(
            text: CharSequence,
            start: Int,
            end: Int,
            contextStart: Int,
            contextEnd: Int,
            x: Float,
            y: Float,
            isRtl: Boolean,
            paint: Paint,
        ) = keep(text.substring(start, end), y)

        override fun drawTextRun(
            text: CharArray,
            index: Int,
            count: Int,
            contextIndex: Int,
            contextCount: Int,
            x: Float,
            y: Float,
            isRtl: Boolean,
            paint: Paint,
        ) = keep(text.concatToString(index, index + count), y)

        override fun drawText(
            text: String,
            x: Float,
            y: Float,
            paint: Paint,
        ) = keep(text, y)
    }

    private companion object {
        const val WIDTH = 300

        /** The most a label's baseline may rise over its line, in dp. */
        const val NEAR = 5f
    }
}
