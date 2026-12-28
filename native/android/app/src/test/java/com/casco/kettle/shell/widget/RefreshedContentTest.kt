package com.casco.kettle.shell.widget

import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A refresh that lands while Glance still has the widget composed (#703). Under Compose's own rule and not
 * Glance's, whose tree is copied as the recomposer goes idle and misses a recomposition as quick as these.
 */
@RunWith(RobolectricTestRunner::class)
class RefreshedContentTest {
    @get:Rule
    val compose = createComposeRule()

    private val rest = WidgetState.Rest(1, "Friday")

    private fun refresh() {
        NextUpWidgetRefresh.count()
        compose.waitForIdle()
    }

    @Test
    fun `reads again on each refresh, and not before one`() {
        val found = ArrayDeque(listOf(WidgetState.NoWorkouts, WidgetState.Unreadable))
        var drawn: WidgetState? = null
        val counted = NextUpWidgetRefresh.requests.value
        compose.setContent { RefreshedContent(rest, counted, { found.removeFirst() }) { drawn = it } }
        compose.waitForIdle()
        assertEquals(rest, drawn)

        refresh()
        assertEquals(WidgetState.NoWorkouts, drawn)
        refresh()
        assertEquals(WidgetState.Unreadable, drawn)
    }

    // A write that lands during the first read is counted before anything is drawn.
    @Test
    fun `a refresh asked for during the first read reads again`() {
        val counted = NextUpWidgetRefresh.requests.value
        NextUpWidgetRefresh.count()
        var drawn: WidgetState? = null
        compose.setContent { RefreshedContent(rest, counted, { WidgetState.NoWorkouts }) { drawn = it } }
        compose.waitForIdle()

        assertEquals(WidgetState.NoWorkouts, drawn)
    }

    // The words are looked up as it draws, so a language change shows only if it draws: the state is the same.
    @Test
    fun `draws again on a refresh that reads the same`() {
        var language = "pt"
        var drawn = ""
        val counted = NextUpWidgetRefresh.requests.value
        compose.setContent { RefreshedContent(rest, counted, { rest.copy() }) { drawn = language } }
        compose.waitForIdle()

        language = "en"
        refresh()
        assertEquals("en", drawn)
    }
}
