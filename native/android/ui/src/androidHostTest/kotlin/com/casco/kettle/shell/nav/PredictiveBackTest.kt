package com.casco.kettle.shell.nav

import android.view.View
import androidx.activity.BackEventCompat
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Material's predictive back over the shell's stack, driven through the activity's dispatcher: a sheet
 * shrinks and a pushed screen slides under the gesture, a commit goes back from there and a cancel
 * settles, and what lands on the stack mid-gesture (#569) is held to what the hand took. Split out of
 * [SheetTransitionTest], whose stand-ins these share.
 */
@RunWith(RobolectricTestRunner::class)
class PredictiveBackTest {
    @get:Rule
    val compose = shellRule()

    private lateinit var navigator: Navigator
    private lateinit var shell: View

    /** The stand-ins composed now, by name, and where each was laid out. */
    private val alive = mutableSetOf<String>()
    private val placed = mutableMapOf<String, LayoutCoordinates>()

    private fun show(swipe: EdgeSwipe = EdgeSwipe.Predictive) {
        navigator = Navigator()
        shell =
            compose.showShell(navigator, swipe = swipe) { route ->
                val name = standInName(route)
                DisposableEffect(name) {
                    alive += name
                    onDispose {
                        alive -= name
                        placed -= name
                    }
                }
                Text(name, Modifier.onGloballyPositioned { placed[name] = it })
            }
    }

    /** A move, played out. */
    private fun go(move: Navigator.() -> Unit) {
        compose.runOnUiThread { navigator.move() }
        compose.waitForIdle()
    }

    private fun at(name: String) = compose.runOnIdle { placed.getValue(name).positionInRoot() }

    private fun isAlive(name: String) = compose.runOnIdle { name in alive }

    private val width get() = shell.width.toFloat()

    /** Where a sheet's screen rests: 12dp under the status bar, which has none here, then the strip. */
    private val sheetRest get() = with(compose.density) { (12f + SheetStripHeight.value) * density }

    private val support = Route(Destination.Support)
    private val import = Route(Destination.Import)
    private val settings = Route(Destination.Settings)

    private fun backStarted() =
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.dispatchOnBackStarted(backEvent(0f)) }

    private fun backAt(progress: Float) =
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.dispatchOnBackProgressed(backEvent(progress)) }

    private fun backEvent(progress: Float) = BackEventCompat(0f, 0f, progress, BackEventCompat.EDGE_LEFT)

    /** The sheet shrinks towards its bottom as the gesture goes, so its screen's top comes down. */
    @Test
    fun `a predictive back shrinks the sheet, and its commit closes it from there`() {
        show()
        go { push(support) }

        backStarted()
        backAt(1f)
        compose.waitForIdle()
        assertTrue(at("Screen Support").y > sheetRest)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(emptyList<Route>(), navigator.sheets)
        assertEquals(false, isAlive("Screen Support"))
    }

    /** Sheet over sheet: the commit goes back one sheet, not the whole stack. */
    @Test
    fun `a predictive back over a stacked sheet goes back one sheet`() {
        show()
        go { push(import) }
        go { push(support) }

        backStarted()
        backAt(PART_WAY)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        assertEquals(listOf(import), navigator.sheets)
        assertEquals(sheetRest, at("Screen Import").y)
    }

    @Test
    fun `a cancelled predictive back settles the sheet back, and goes nowhere`() {
        show()
        go { push(support) }

        backStarted()
        backAt(PART_WAY)
        compose.waitForIdle()
        // Shrunk first, so the settle has somewhere to come back from.
        assertTrue(at("Screen Support").y > sheetRest)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()

        assertEquals(listOf(support), navigator.sheets)
        assertEquals(sheetRest, at("Screen Support").y)
    }

    /** A pushed screen starts out by its side under the gesture, then leaves from there (#489). */
    @Test
    fun `a predictive back slides a pushed screen towards its side`() {
        show()
        go { push(settings) }

        backStarted()
        backAt(1f)
        compose.waitForIdle()
        assertEquals(width * ShellMotion.PREDICTIVE_SLIDE, at("Screen Settings").x)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(emptyList<Route>(), navigator.sheets)
    }

    /**
     * A write closing the very screen a predictive back is uncovering (#569): the gesture lets go of the
     * top, which settles back rather than go on peeling off a screen that's gone, and the commit still
     * goes back.
     */
    @Test
    fun `a screen closed under a predictive back settles the top back`() {
        show()
        go { push(support) }
        go { arrive(settings) }
        val sheet = navigator.entries.first()

        backStarted()
        backAt(1f)
        compose.waitForIdle()
        assertEquals(width * ShellMotion.PREDICTIVE_SLIDE, at("Screen Settings").x)

        go { close(sheet.id) }
        assertEquals(0f, at("Screen Settings").x)
        backAt(1f)
        assertEquals(0f, at("Screen Settings").x)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(emptyList<Route>(), navigator.sheets)
    }

    /** A sheet under the sheet a predictive back shrinks isn't drawn, so its going leaves the gesture be. */
    @Test
    fun `a sheet closed under a predictive back on a sheet leaves the gesture following`() {
        show()
        go { push(support) }
        go { push(import) }
        val buried = navigator.entries.first()

        backStarted()
        backAt(PART_WAY)
        compose.waitForIdle()
        val shrunk = at("Screen Import").y
        assertTrue(shrunk > sheetRest)

        go { close(buried.id) }
        assertEquals(shrunk, at("Screen Import").y)
        backAt(1f)
        assertTrue(at("Screen Import").y > shrunk)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(emptyList<Route>(), navigator.sheets)
    }

    /** A share arriving mid-gesture opens over the sheet held, and the release leaves it there (#569). */
    @Test
    fun `a share arriving during a predictive back stays after the release`() {
        show()
        go { push(support) }

        backStarted()
        backAt(PART_WAY)
        compose.waitForIdle()
        go { arrive(import) }
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        assertEquals(listOf(support, import), navigator.sheets)
        assertEquals(sheetRest, at("Screen Import").y)
    }

    /** An iPhone's page is under the finger all the way across, and leaves from there (#770). */
    @Test
    fun `a page that follows the finger goes all the way with it`() {
        show(EdgeSwipe.FollowsFinger)
        go { push(settings) }

        backStarted()
        backAt(PART_WAY)
        compose.waitForIdle()
        assertEquals(width * PART_WAY, at("Screen Settings").x)
        backAt(1f)
        compose.waitForIdle()
        assertEquals(width, at("Screen Settings").x)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(emptyList<Route>(), navigator.sheets)
    }

    /** Caught on its way in, a page has less than its width left to go, and stops at the side. */
    @Test
    fun `a page caught still arriving stops off the side`() {
        show(EdgeSwipe.FollowsFinger)
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { navigator.push(settings) }
        compose.mainClock.advanceTimeBy(ARRIVING_MS)
        val caught = placed.getValue("Screen Settings").positionInRoot().x
        assertTrue("caught at $caught of $width", caught > 0f && caught < width)

        backStarted()
        backAt(1f)
        compose.mainClock.advanceTimeByFrame()
        assertEquals(width, placed.getValue("Screen Settings").positionInRoot().x)
    }

    /** Nor does the swipe close a sheet there, though the ×, the same back with nothing to follow, does. */
    @Test
    fun `where a sheet ignores the swipe only a control closes it`() {
        show(EdgeSwipe.FollowsFinger)
        go { push(support) }

        backStarted()
        backAt(1f)
        compose.waitForIdle()
        assertEquals(sheetRest, at("Screen Support").y)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(listOf(support), navigator.sheets)
        assertEquals(sheetRest, at("Screen Support").y)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(emptyList<Route>(), navigator.sheets)
    }

    private companion object {
        const val ARRIVING_MS = 100L
        const val PART_WAY = 0.5f
    }
}
