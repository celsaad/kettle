package com.casco.kettle.shell

import android.app.Application
import android.content.res.Configuration
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
 * named from `Res`, and `R`, which Android resolves over the whole list, is asked for one of the few words it
 * still has (`:strings`' `PLATFORM_KEYS`).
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

    private fun assertGearReads(
        expected: String,
        start: String,
    ) {
        assertEquals("R", start, app.getString(R.string.programDetail_start))
        compose.onNodeWithContentDescription(expected).assertExists()
    }

    @Test
    fun `the second language is read at launch`() {
        setPhoneLanguages("eo,pt-BR")
        open()

        assertGearReads("Configurações", start = "Iniciar")
    }

    @Test
    fun `the second language is read when the phone's languages change with the app open`() {
        val activity = open()
        assertGearReads("Settings", start = "Start")

        val changed = setPhoneLanguages("eo,pt-BR")
        app.onConfigurationChanged(changed)
        activity.configurationChange(changed)

        assertGearReads("Configurações", start = "Iniciar")
    }

    /** What Android does to the default list, unheard here, before it tells the app anything. */
    private fun restorePhoneOrder() = LocaleList.setDefault(LocaleList.forLanguageTags("eo,pt-BR"))

    /** Library composes for the first time, so it reads the default list as it now is: its button is `Res`'s. */
    private fun assertLibraryOpensInPortuguese() {
        compose.onNodeWithText("Biblioteca").performClick()
        compose.onNodeWithText("Importar e exportar").assertExists()
    }

    @Test
    fun `it is still read after a change the activity never hears of`() {
        val changed = setPhoneLanguages("eo,pt-BR")
        open()

        restorePhoneOrder()
        app.onConfigurationChanged(changed) // Dark mode on and off again in the background: only the app is told.

        assertLibraryOpensInPortuguese()
    }

    @Test
    fun `it is still read after another activity opens in the process`() {
        setPhoneLanguages("eo,pt-BR")
        open()

        restorePhoneOrder()
        Robolectric.buildActivity(ComponentActivity::class.java).create() // As Play's purchase screen does.

        assertLibraryOpensInPortuguese()
    }
}
