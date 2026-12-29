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
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.allDrawableResources
import org.jetbrains.compose.resources.painterResource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * The hand-drawn icons in `composeResources`, painted for real. The build copies them unread, so XML
 * that `Res` can't parse, or an attribute it ignores, would otherwise first show on a screen. `:art`'s
 * drawings are held by `:app`'s `ArtDrawablesTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `every icon leaves ink on its 24-unit canvas`() {
        val icons = Res.allDrawableResources.filterKeys { !it.startsWith("art_") }
        val painters = mutableMapOf<String, Painter>()
        compose.setContent { for ((name, icon) in icons) key(name) { painters[name] = painterResource(icon) } }
        compose.waitForIdle()

        assertTrue(icons.isNotEmpty())
        assertEquals(icons.keys, painters.keys)
        for ((name, painter) in painters) {
            assertEquals(name, 1f, painter.intrinsicSize.width / painter.intrinsicSize.height)
            val size = Size(SIDE.toFloat(), SIDE.toFloat())
            val bitmap = ImageBitmap(SIDE, SIDE)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), size) {
                with(painter) { draw(size) }
            }
            assertTrue(name, bitmap.toPixelMap().buffer.any { it != 0 })
        }
    }

    private companion object {
        const val SIDE = 24
    }
}
