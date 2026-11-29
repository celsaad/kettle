package com.casco.kettle.shell

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.util.DisplayMetrics
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/**
 * A display-size change keeps an editor's unsaved draft (#468): the manifest hands `density` to the
 * activity in place, as it does the font size, rather than making the activity again over drafts that
 * live in plain `remember`. Robolectric's `configurationChange` reads the manifest's `configChanges`,
 * recreating the activity for any change it doesn't name, so this fails with `density` taken out.
 */
@RunWith(RobolectricTestRunner::class)
class DisplaySizeTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun `a display-size change leaves the activity and an editor's draft in place`() {
        val link = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        link.data = Uri.parse("kettle://exercise-editor")
        val controller = Robolectric.buildActivity(MainActivity::class.java, link).setup()
        val before = controller.get()
        compose.onAllNodes(hasSetTextAction())[0].performTextInput(DRAFT)
        compose.onNode(hasText(DRAFT)).assertExists()

        val larger = Configuration(before.resources.configuration)
        larger.densityDpi = before.resources.configuration.densityDpi * LARGER / 100
        controller.configurationChange(larger)
        compose.waitForIdle()

        assertSame(before, controller.get())
        compose.onNode(hasText(DRAFT)).assertExists()
        // Laid out again at the new density, not left at the old one as #465's View chrome was: the
        // sheet's × keeps its 48dp target, in the new density's pixels.
        val density = larger.densityDpi / DisplayMetrics.DENSITY_DEFAULT.toFloat()
        val close = compose.onNodeWithContentDescription("Close").fetchSemanticsNode().size
        assertEquals(TARGET_DP * density, close.width.toFloat(), 1f)
        assertEquals(TARGET_DP * density, close.height.toFloat(), 1f)
    }

    private companion object {
        const val DRAFT = "Turkish get-up"

        /** Display size's largest step on a phone, as a percentage of the density. */
        const val LARGER = 130

        /** The ×'s target, SheetChrome's `TARGET`. */
        const val TARGET_DP = 48f
    }
}
