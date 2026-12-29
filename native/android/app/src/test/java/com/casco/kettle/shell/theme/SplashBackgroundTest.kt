package com.casco.kettle.shell.theme

import androidx.compose.ui.graphics.Color
import com.casco.kettle.shell.R
import com.casco.kettle.theme.parseTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import kotlin.math.roundToInt

/** The one colour of the theme's that is a resource of this module's: `:ui`'s `GeneratedThemeTest` has the rest. */
@RunWith(RobolectricTestRunner::class)
class SplashBackgroundTest {
    private val theme by lazy {
        parseTheme(File(checkNotNull(System.getProperty("kettle.themeFile")) { "set by Gradle" }).readText())
    }

    /** A `#rrggbb` as its 0–255 channels, alpha first, decoded here rather than by the generator. */
    private fun channels(css: String): List<Int> = listOf(255) + css.removePrefix("#").chunked(2).map { it.toInt(16) }

    private fun channels(color: Color) =
        listOf(color.alpha, color.red, color.green, color.blue).map { (it * 255).roundToInt() }

    /**
     * The splash's background is a resource, which the system reads before any Compose runs, so it is
     * a copy of the runner's background rather than generated from it: this keeps the two the same.
     */
    @Test
    fun `the splash background is the runner's`() {
        val splash = RuntimeEnvironment.getApplication().getColor(R.color.splashscreen_background)
        assertEquals(channels(theme.runner.getValue("pace").getValue("background")), channels(Color(splash)))
    }
}
