package com.casco.kettle.shell.theme

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.casco.kettle.shell.R
import com.casco.kettle.theme.parseTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.pow
import kotlin.math.roundToInt

/** The generated theme as Compose reads it, against the theme.json it came from. */
@RunWith(RobolectricTestRunner::class)
class GeneratedThemeTest {
    @get:Rule
    val compose = createComposeRule()

    private val theme by lazy {
        parseTheme(File(checkNotNull(System.getProperty("kettle.themeFile")) { "set by Gradle" }).readText())
    }

    /** A CSS color as its 0–255 channels, alpha first, decoded here rather than by the generator. */
    private fun channels(css: String): List<Int> {
        val rgba = Regex("""rgba\((\d+),\s*(\d+),\s*(\d+),\s*([\d.]+)\)""").matchEntire(css)
        if (rgba == null) return listOf(255) + css.removePrefix("#").chunked(2).map { it.toInt(16) }
        val alpha = (rgba.groupValues[4].toDouble() * 255).roundToInt()
        return listOf(alpha) + rgba.groupValues.subList(1, 4).map { it.toInt() }
    }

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

    /**
     * Every color token, read back through Compose's own `Color`, so the ARGB order the generator writes
     * is checked against what Compose means by it. Keyed by name, so a token missing on either side
     * shows up as a difference too.
     */
    @Test
    fun `every color reads back in Compose as theme json wrote it`() {
        val groups =
            mapOf(
                "light" to (theme.light to LightColors.tokens),
                "dark" to (theme.dark to DarkColors.tokens),
            ) +
                RunnerColors.fields.associate { (field, palette) ->
                    "runner.$field" to (theme.runner.getValue(field) to palette.tokens)
                }
        for ((name, pair) in groups) {
            val (source, generated) = pair
            assertEquals(
                name,
                source.mapValues { channels(it.value) },
                generated.toMap().mapValues { channels(it.value) },
            )
        }
    }

    @Test
    fun `spacing and the content width are theme json's numbers in dp`() {
        assertEquals(
            theme.spacing.mapValues { it.value.toFloat() },
            Spacing.tokens.toMap().mapValues { it.value.value },
        )
        assertEquals(theme.maxContentWidth.toFloat(), MaxContentWidth.value)
    }

    @Test
    fun `each type style is theme json's sizes in sp, at its font role's weight`() {
        val expected =
            theme.type.mapValues { (_, style) ->
                listOf(
                    theme.fonts.getValue(style.font).weightName,
                    style.fontSize?.toFloat(),
                    style.lineHeight?.toFloat(),
                    style.letterSpacing?.toFloat(),
                )
            }
        val generated =
            observeType().first.tokens.toMap().mapValues { (_, style) ->
                listOf(
                    when (style.fontWeight) {
                        FontWeight.Normal -> "Normal"
                        FontWeight.Medium -> "Medium"
                        FontWeight.SemiBold -> "SemiBold"
                        FontWeight.Bold -> "Bold"
                        else -> "unexpected ${style.fontWeight}"
                    },
                    style.fontSize.takeIf { it.isSp }?.value,
                    style.lineHeight.takeIf { it.isSp }?.value,
                    style.letterSpacing.takeIf { it.isSp }?.value,
                )
            }
        assertEquals(expected, generated)
    }

    /** `KettleType`'s styles inside a [KettleTheme], and what loads their fonts there. */
    private fun observeType(): Pair<KettleTypography, FontFamily.Resolver> {
        lateinit var seen: Pair<KettleTypography, FontFamily.Resolver>
        compose.setContent {
            KettleTheme { seen = LocalKettleTypography.current to LocalFontFamilyResolver.current }
        }
        compose.waitForIdle()
        return seen
    }

    /**
     * Each style's family resolved to the file theme.json names, by the widths the two draw a line at:
     * a family wired to the wrong face, or left the platform's, measures something else.
     */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `each type style draws in the face theme json's font role names`() {
        val (type, resolver) = observeType()
        val fonts = File(checkNotNull(System.getProperty("kettle.fontsDir")) { "set by Gradle" })

        fun width(typeface: Typeface) =
            Paint()
                .apply {
                    this.typeface = typeface
                    textSize = 100f
                }.measureText(SAMPLE)
        val styles = type.tokens.toMap()
        val expected =
            theme.type.mapValues { (_, style) ->
                width(Typeface.createFromFile(File(fonts, theme.fonts.getValue(style.font).path)))
            }
        val drawn =
            styles.mapValues { (_, style) ->
                width(resolver.resolve(style.fontFamily, checkNotNull(style.fontWeight)).value as Typeface)
            }
        assertEquals(expected, drawn)
        assertTrue("the faces differ, or this proves nothing", expected.values.distinct().size > 1)
        assertTrue("and from the platform's", width(Typeface.DEFAULT) !in expected.values)
    }

    /**
     * [this] drawn over [background], in doubles. Compose's own `compositeOver` packs its result back
     * into 8-bit sRGB, which on its own moved one recorded ratio by more than 0.01.
     */
    private fun Color.over(background: DoubleArray): DoubleArray =
        doubleArrayOf(red.toDouble(), green.toDouble(), blue.toDouble()).let { fg ->
            DoubleArray(3) { fg[it] * alpha + background[it] * (1 - alpha) }
        }

    /** An opaque surface's channels: what everything translucent is composited onto. */
    private fun Color.surface(): DoubleArray {
        check(alpha == 1f) { "$this is translucent; composite it onto a surface first" }
        return doubleArrayOf(red.toDouble(), green.toDouble(), blue.toDouble())
    }

    /** WCAG 2.1 relative luminance. */
    private fun luminance(rgb: DoubleArray): Double {
        val (r, g, b) = rgb.map { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun assertContrast(
        recorded: Double,
        foreground: Color,
        background: DoubleArray,
    ) {
        val (light, dark) = listOf(luminance(foreground.over(background)), luminance(background)).sortedDescending()
        assertEquals(recorded, (light + 0.05) / (dark + 0.05), CONTRAST_TOLERANCE)
    }

    /**
     * The ratios theme-notes.md records, recomputed from the generated colors. They are the expected values
     * here, written by hand from that file: a color that moved would move its ratio.
     */
    @Test
    fun `the contrast ratios recorded in theme notes hold for the generated colors`() {
        with(LightColors) {
            assertContrast(6.35, textSecondary, background.surface())
            assertContrast(7.03, textSecondary, backgroundElement.surface())
            assertContrast(5.82, textSecondary, backgroundSelected.surface())
            assertContrast(4.99, onAccent, accent.surface())
        }

        val fields =
            mapOf(
                RunnerColors.pace to FieldRatios(17.87, 8.69, 7.58, 3.58, 4.99, 17.87),
                RunnerColors.work to FieldRatios(6.68, 5.25, 4.55, 3.47, 3.02, 17.87),
                RunnerColors.rest to FieldRatios(6.85, 5.09, 6.85, 3.49, 3.03, 6.85),
            )
        for ((palette, ratios) in fields) {
            with(palette) {
                val field = background.surface()
                assertContrast(ratios.text, text, field)
                assertContrast(ratios.secondary, textSecondary, field)
                assertContrast(ratios.secondaryOnCard, textSecondary, backgroundElement.over(field))
                assertContrast(ratios.edge, outline, field)
                // What a bar says is its fill against its track; the track against the field is secondary.
                assertContrast(ratios.progress, accent, track.surface())
                assertContrast(ratios.label, onAccent, accent.surface())
            }
        }
        // A step pill's label on its soft fill, each composited onto its field.
        val pills =
            mapOf(
                RunnerColors.pace to (13.59 to 6.15),
                RunnerColors.work to (7.98 to 7.98),
                RunnerColors.rest to (4.95 to 4.95),
            )
        for ((palette, ratios) in pills) {
            with(palette) {
                assertContrast(ratios.first, accentOnSoft, accentSoft.over(background.surface()))
                assertContrast(ratios.second, accentCalmOnSoft, accentCalmSoft.over(background.surface()))
            }
        }
        assertContrast(6.68, RunnerColors.getReady.numeral, RunnerColors.getReady.background.surface())
        // A sheet's search fill (#479), drawn only on pace's sheets.
        assertContrast(13.87, RunnerColors.pace.text, RunnerColors.pace.field.surface())
        assertContrast(6.74, RunnerColors.pace.textSecondary, RunnerColors.pace.field.surface())

        // The calendar sits on the page (#414): the rest day's outline, then each level, against it.
        val calendar =
            mapOf(
                DarkColors to listOf(4.06, 3.05, 6.36, 13.46),
                LightColors to listOf(3.53, 3.13, 7.03, 14.41),
            )
        for ((colors, ratios) in calendar) {
            val page = colors.background.surface()
            val marks =
                listOf(colors.calendarEmpty, colors.calendarLevel1, colors.calendarLevel2, colors.calendarLevel3)
            for ((mark, ratio) in marks.zip(ratios)) assertContrast(ratio, mark, page)
        }
    }

    /**
     * The canvas palette's own (#487): dark's field, now on its opaque sunken fill, and its button label;
     * and `lineStrong`, the 3:1 outline for an unfilled control, on the page and on a card. Never on a
     * sunken fill, where it falls short.
     */
    @Test
    fun `the canvas palette's fields, labels and strong line hold their recorded ratios`() {
        with(DarkColors) {
            assertContrast(6.83, textSecondary, background.surface())
            assertContrast(6.27, textSecondary, backgroundElement.surface())
            assertContrast(5.58, textSecondary, backgroundSelected.surface())
            assertContrast(6.36, onAccent, accent.surface())
        }
        // Page, card, then the sunken fill it is kept off, where it falls short of 3:1.
        val lines = mapOf(LightColors to Triple(3.30, 3.65, 3.02), DarkColors to Triple(3.41, 3.13, 2.78))
        for ((colors, ratios) in lines) {
            with(colors) {
                assertContrast(ratios.first, lineStrong, background.surface())
                assertContrast(ratios.second, lineStrong, backgroundElement.surface())
                assertContrast(ratios.third, lineStrong, backgroundSelected.surface())
            }
        }
        // The calendar's neighbouring levels, about 2:1 apart (#487), where the old scale's were 1.36–1.71.
        val steps = mapOf(LightColors to (2.25 to 2.05), DarkColors to (2.08 to 2.12))
        for ((colors, ratios) in steps) {
            with(colors) {
                assertContrast(ratios.first, calendarLevel1, calendarLevel2.surface())
                assertContrast(ratios.second, calendarLevel2, calendarLevel3.surface())
            }
        }
        // The HOLD badge's 12sp label, the text blue on its own soft tint, on the page and on a card: the
        // canvas blue for words failed it in light, which is why `accentCalmText` is a shade darker there.
        val badges = mapOf(LightColors to (4.62 to 5.07), DarkColors to (5.28 to 4.75))
        for ((colors, ratios) in badges) {
            with(colors) {
                assertContrast(ratios.first, accentCalmText, accentCalmSoft.over(background.surface()))
                assertContrast(ratios.second, accentCalmText, accentCalmSoft.over(backgroundElement.surface()))
            }
        }
    }

    /**
     * The YAML view's keys and numbers on the page (#444), and the session editor's Undo bar, which turns
     * the page over: its words in `background` on a `text` pill (#442). Recorded on #456.
     */
    @Test
    fun `the page colours theme ts records for the YAML view and the Undo bar hold`() {
        val onPage =
            mapOf(
                LightColors to Triple(5.56, 5.53, 15.47),
                DarkColors to Triple(8.52, 7.28, 16.13),
            )
        for ((colors, ratios) in onPage) {
            val page = colors.background.surface()
            assertContrast(ratios.first, colors.accentText, page)
            assertContrast(ratios.second, colors.accentCalmText, page)
            assertContrast(ratios.third, colors.background, colors.text.surface())
        }
    }

    /**
     * A runner field's recorded ratios: [edge] is its outline's, [progress] a bar's fill against its
     * track, [label] the main button's.
     */
    private data class FieldRatios(
        val text: Double,
        val secondary: Double,
        val secondaryOnCard: Double,
        val edge: Double,
        val progress: Double,
        val label: Double,
    )

    /** theme.json repeats pace's tokens in getReady, the parser needing every field whole: held equal here. */
    @Test
    fun `get ready is pace but for its numeral`() {
        assertEquals(RunnerColors.pace, RunnerColors.getReady.copy(numeral = RunnerColors.pace.numeral))
    }

    private class ObservedTheme {
        var shell: KettleColors? = null
        var shellBackground: Color? = null
        var runnerBackground: Color? = null
        var runnerText: Color? = null
    }

    /** What a screen in the shell, and the runner nested inside it, see under the current configuration. */
    private fun observeTheme(): ObservedTheme {
        val seen = ObservedTheme()
        compose.setContent {
            KettleTheme {
                seen.shell = KettleTheme.colors
                seen.shellBackground = MaterialTheme.colorScheme.background
                RunnerTheme {
                    seen.runnerBackground = MaterialTheme.colorScheme.background
                    seen.runnerText = MaterialTheme.colorScheme.onSurface
                }
            }
        }
        compose.waitForIdle()
        return seen
    }

    @Test
    @Config(qualifiers = "notnight")
    fun `the shell is light in a light system scheme, and the runner is dark inside it`() {
        val seen = observeTheme()

        assertEquals(LightColors, seen.shell)
        assertEquals(LightColors.background, seen.shellBackground)
        assertEquals(RunnerColors.pace.background, seen.runnerBackground)
        assertEquals(RunnerColors.pace.text, seen.runnerText)
        assertTrue("the runner's background is dark", RunnerColors.pace.background.luminance() < DARK_LUMINANCE)
    }

    @Test
    @Config(qualifiers = "night")
    fun `the shell is dark in a dark system scheme, and the runner keeps its own colors`() {
        val seen = observeTheme()

        assertEquals(DarkColors, seen.shell)
        assertEquals(DarkColors.background, seen.shellBackground)
        assertEquals(RunnerColors.pace.background, seen.runnerBackground)
        assertEquals(RunnerColors.pace.text, seen.runnerText)
    }

    private companion object {
        // Computed here at the byte alpha both platforms render. theme-notes.md measured some translucent
        // pairings that way (the dark calendar's) and some at the exact CSS fraction (the light
        // calendar's: 8.59 there, 8.62 rendered), up to 0.03 apart. The exact values are pinned by the
        // channel test above; this one holds the recorded claims.
        const val CONTRAST_TOLERANCE = 0.03

        const val DARK_LUMINANCE = 0.05

        const val SAMPLE = "Kettle 12 × 20 kg, Rg"
    }
}
