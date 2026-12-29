package com.casco.kettle.shell.art

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.jetbrains.compose.resources.DrawableResource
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
 * Every drawable `:art` generated, read back through `Res` as a screen reads it. Nothing in the build
 * checks a vector's `pathData`, so one that can't be read would otherwise fail on the first screen to
 * draw it. `:art` holds the SVG side; this holds what it wrote.
 */
@RunWith(RobolectricTestRunner::class)
class ArtDrawablesTest {
    @get:Rule
    val compose = createComposeRule()

    /** [read] for every id, in a composition, the only place `Res` hands out a drawable. */
    private fun <T> forEachDrawing(read: @Composable (DrawableResource) -> T): Map<String, T> {
        val seen = mutableMapOf<String, T>()
        compose.setContent { for ((id, drawable) in artDrawables) key(id) { seen[id] = read(drawable) } }
        compose.waitForIdle()
        return seen
    }

    private fun paths(node: VectorNode): List<VectorPath> =
        when (node) {
            is VectorGroup -> node.flatMap(::paths)
            is VectorPath -> listOf(node)
        }

    @Test
    fun everyDrawingKeepsTheSharedCanvasAndStroke() {
        // Every id with a drawing, from art.json; ArtCoverageTest holds what that covers. One weight and
        // round ends are most of what makes separately drawn figures look drawn by one hand, and :art
        // accepts any width, cap or join Android can draw, so the set's style is held here.
        assertTrue(artDrawables.size > 1)
        val vectors = forEachDrawing { vectorResource(it) }
        assertEquals(artDrawables.keys, vectors.keys)
        for ((id, vector) in vectors) {
            assertEquals(id, 120f to 96f, vector.viewportWidth to vector.viewportHeight)
            val paths = paths(vector.root)
            assertTrue(id, paths.isNotEmpty())
            for (path in paths) {
                assertTrue(id, path.pathData.isNotEmpty() && path.strokeLineWidth == 3f)
                assertEquals(id, StrokeCap.Round to StrokeJoin.Round, path.strokeLineCap to path.strokeLineJoin)
            }
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun everyDrawingLeavesInkOnTheCanvas() {
        // Painted for real, as `ExerciseArt` paints it. Until #594 this inflated each through the
        // framework, which refused a malformed arc Compose's parser reads; nothing draws them that way now.
        val size = Size(120f, 96f)
        val painters = forEachDrawing { painterResource(it) }
        assertEquals(artDrawables.keys, painters.keys)
        for ((id, painter) in painters) {
            val bitmap = ImageBitmap(120, 96)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), size) {
                with(painter) { draw(size) }
            }
            assertTrue(id, bitmap.toPixelMap().buffer.any { it != 0 })
        }
    }

    @Test
    fun aDrawingSharedByTwoIdsIsOneDrawable() {
        // The one-to-many case art.json keeps: the cooldown is the cardio drawing, not a copy of it.
        assertEquals(artDrawables.getValue("easy-cardio"), artDrawables.getValue("gym-cooldown"))
    }
}
