package com.casco.kettle.shell

import android.app.Application
import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController

/**
 * A phone whose first language Kettle lacks reads its second (#742), in `Res` as in `R`: Home's gear is
 * named from `Res`, and what it should say is asked of `R`, which Android resolves over the whole list.
 */
@RunWith(RobolectricTestRunner::class)
class SecondLanguageTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val defaultLocales = LocaleList.getDefault()

    @After
    fun restoreLocales() = LocaleList.setDefault(defaultLocales)

    /** As Android does it: the default list keeps the phone's order, and the resources resolve it. */
    private fun setPhoneLanguages(tags: String): Configuration {
        val phone = LocaleList.forLanguageTags(tags)
        LocaleList.setDefault(phone)
        val changed = Configuration(app.resources.configuration).apply { setLocales(phone) }
        @Suppress("DEPRECATION") // What the framework's own change comes down to; there is no test API for a list.
        app.resources.updateConfiguration(changed, app.resources.displayMetrics)
        return changed
    }

    private fun open(): ActivityController<MainActivity> = Robolectric.buildActivity(MainActivity::class.java).setup()

    private fun assertGearReads(expected: String) {
        assertEquals("R", expected, app.getString(R.string.common_settings))
        compose.onNodeWithContentDescription(expected).assertExists()
    }

    @Test
    fun `the second language is read at launch`() {
        setPhoneLanguages("eo,pt-BR")
        open()

        assertGearReads("Configurações")
    }

    @Test
    fun `the second language is read when the phone's languages change with the app open`() {
        val activity = open()
        assertGearReads("Settings")

        val changed = setPhoneLanguages("eo,pt-BR")
        app.onConfigurationChanged(changed)
        activity.configurationChange(changed)

        assertGearReads("Configurações")
    }
}
