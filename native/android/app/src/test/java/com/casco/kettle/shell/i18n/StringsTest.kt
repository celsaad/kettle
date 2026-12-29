package com.casco.kettle.shell.i18n

import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.common_deleteConfirmBody
import com.casco.kettle.ui.res.common_settings
import com.casco.kettle.ui.res.format_session
import com.casco.kettle.ui.res.format_session_zero
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/** [Strings], which says what the app says outside a composable. */
@RunWith(RobolectricTestRunner::class)
class StringsTest {
    private val defaultLocale = Locale.getDefault()

    @After
    fun restoreLocale() = Locale.setDefault(defaultLocale)

    private fun sessions(count: Int) =
        Strings().pluralText(Res.plurals.format_session, Res.string.format_session_zero, count)

    @Test
    @Config(qualifiers = "pt")
    fun `a Portuguese count of 0 reads as plural, not as one`() {
        assertEquals("0 sessões", sessions(0))
        assertEquals("1 sessão", sessions(1))
        assertEquals("2 sessões", sessions(2))
    }

    @Test
    fun `an English count of 0 falls through the empty zero branch to the plural rule`() {
        assertEquals("0 sessions", sessions(0))
        assertEquals("1 session", sessions(1))
    }

    // Kinyarwanda, which Compose has no plural rules for and threw on.
    @Test
    @Config(qualifiers = "rw")
    fun `a count in a language with no plural rules reads as English's other form`() {
        assertEquals("0 sessions", sessions(0))
        assertEquals("2 sessions", sessions(2))
    }

    @Test
    @Config(qualifiers = "ja")
    fun `user data is interpolated verbatim, untranslated and unformatted`() {
        // An exercise name is the user's own text: quotes, a percent sign and a format specifier included.
        val name = "Mike's \"100%\" swing %1\$s"
        assertEquals("「$name」を完全に削除します。", Strings().getString(Res.string.common_deleteConfirmBody, name))
    }

    @Test
    fun `one made after the language changes speaks the new one`() {
        assertEquals("Settings", Strings().getString(Res.string.common_settings))

        Locale.setDefault(Locale.forLanguageTag("pt")) // As Android does when the phone's language changes.

        assertEquals("Configurações", Strings().getString(Res.string.common_settings))
    }
}
