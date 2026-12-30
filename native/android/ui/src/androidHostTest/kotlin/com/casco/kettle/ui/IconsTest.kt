package com.casco.kettle.ui

import androidx.compose.runtime.key
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.casco.kettle.shell.theme.uiSources
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.allDrawableResources
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.vectorResource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * The hand-drawn icons in `composeResources`, painted for real. The build copies them unread, so XML
 * that `Res` can't parse, or a path it can't draw, would otherwise first show on a screen. `:art`'s
 * drawings are held by `ArtDrawablesTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `every icon leaves ink on its 24dp canvas`() {
        val icons = Res.allDrawableResources.filterKeys { !it.startsWith("art_") }
        val painters = mutableMapOf<String, Painter>()
        val viewports = mutableMapOf<String, Pair<Float, Float>>()
        compose.setContent {
            for ((name, icon) in icons) {
                key(name) {
                    painters[name] = painterResource(icon)
                    viewports[name] = vectorResource(icon).run { viewportWidth to viewportHeight }
                }
            }
        }
        compose.waitForIdle()

        assertTrue(icons.isNotEmpty())
        assertEquals(icons.keys, painters.keys)
        for ((name, painter) in painters) {
            // Material Symbols' own units, or the design canvas's: another would draw it cropped or small.
            assertTrue(name, viewports[name] in setOf(24f to 24f, 960f to 960f))
            val size = Size(SIDE.toFloat(), SIDE.toFloat())
            assertEquals(name, size * compose.density.density, painter.intrinsicSize)
            val bitmap = ImageBitmap(SIDE, SIDE)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), size) {
                with(painter) { draw(size) }
            }
            assertTrue(name, bitmap.toPixelMap().buffer.any { it != 0 })
        }
    }

    /**
     * Android lint finds an unused icon in `:app`'s `res` and not in `Res`, where one would otherwise ship
     * unnoticed. `:app`'s `ArtCoverageTest` holds the drawings, which are looked up by name.
     */
    @Test
    fun `every icon is drawn somewhere`() {
        val used = Regex("""\bRes\.drawable\.(\w+)""")
        val drawn = uiSources().flatMap { file -> used.findAll(file.readText()).map { it.groupValues[1] } }.toSet()
        val icons = Res.allDrawableResources.keys.filterNot { it.startsWith("art_") }

        assertEquals(emptyList<String>(), icons.filterNot { it in drawn })
    }

    private companion object {
        const val SIDE = 24
    }
}
