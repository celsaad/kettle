// `pluralStringResource` once, to show the bug `pluralText` exists for.
@file:Suppress("ForbiddenImport")

package com.casco.kettle.ui.i18n

import android.icu.text.PluralRules
import android.icu.util.ULocale
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.casco.kettle.strings.Entry
import com.casco.kettle.strings.PluralEntry
import com.casco.kettle.strings.StringEntry
import com.casco.kettle.strings.parseBundle
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.allPluralStringResources
import com.casco.kettle.ui.res.allStringResources
import com.casco.kettle.ui.res.common_deleteConfirmBody
import com.casco.kettle.ui.res.format_session
import com.casco.kettle.ui.res.format_session_zero
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.getSystemResourceEnvironment
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale

/**
 * `:strings`' Compose dialect read back through Compose Multiplatform's own converter and formatter,
 * against the bundles it came from: what the converter does with an escape is the part `:strings`' own
 * tests can only assume. `:app`'s `GeneratedStringsTest` does it for the few strings `R` has.
 */
@RunWith(RobolectricTestRunner::class)
class ComposeStringsTest {
    @get:Rule
    val rule = createComposeRule()

    private val defaultLocale = Locale.getDefault()

    @After
    fun restoreLocale() = Locale.setDefault(defaultLocale)

    private fun render(vararg lines: @Composable () -> String) {
        rule.setContent { Column { lines.forEach { BasicText(it()) } } }
    }

    private fun shows(vararg texts: String) = texts.forEach { rule.onNodeWithText(it).assertExists() }

    @Test
    @Config(qualifiers = "pt")
    fun `a Portuguese count of 0 reads as plural, not as one`() {
        render(
            // The rule the zero branch exists for: CMP's plural selection alone gives the singular.
            { pluralStringResource(Res.plurals.format_session, 0, 0) },
            { pluralText(Res.plurals.format_session, Res.string.format_session_zero, 0) },
            { pluralText(Res.plurals.format_session, Res.string.format_session_zero, 1) },
            { pluralText(Res.plurals.format_session, Res.string.format_session_zero, 2) },
        )
        shows("0 sessão", "0 sessões", "1 sessão", "2 sessões")
    }

    @Test
    fun `an English count of 0 falls through the empty zero branch to the plural rule`() {
        render(
            { pluralText(Res.plurals.format_session, Res.string.format_session_zero, 0) },
            { pluralText(Res.plurals.format_session, Res.string.format_session_zero, 1) },
        )
        shows("0 sessions", "1 session")
    }

    // Kinyarwanda, which Compose has no plural rules for and threw on.
    @Test
    @Config(qualifiers = "rw")
    fun `a count in a language with no plural rules reads as English's other form`() {
        render(
            { pluralText(Res.plurals.format_session, Res.string.format_session_zero, 0) },
            { pluralText(Res.plurals.format_session, Res.string.format_session_zero, 2) },
        )
        shows("0 sessions", "2 sessions")
    }

    @Test
    @Config(qualifiers = "ja")
    fun `user data is interpolated verbatim, untranslated and unformatted`() {
        // An exercise name is the user's own text: quotes, a percent sign and a format specifier included.
        val name = "Mike's \"100%\" swing %1\$s"
        render({ stringResource(Res.string.common_deleteConfirmBody, name) })
        shows("「$name」を完全に削除します。")
    }

    /**
     * Every string and plural form in every bundle, read back in its own locale and formatted with each
     * placeholder's own `{{name}}` as its argument, so a correct round trip reproduces the JSON exactly.
     * Read outside composition, through the suspend `pluralText`, so one test can visit every language.
     */
    @Test
    fun `every string in every bundle reads back as its bundle wrote it`() {
        val locales = File(checkNotNull(System.getProperty("kettle.localesDir")) { "set by Gradle" })
        val english = parseBundle(locales.resolve("en.json").readText()).associateBy { it.key }
        val bundles = locales.listFiles { file -> file.extension == "json" }.orEmpty()
        check(bundles.size > 1) { "no translations found in $locales" }

        val mismatches =
            bundles.flatMap { bundle ->
                val language = bundle.nameWithoutExtension
                Locale.setDefault(Locale.forLanguageTag(language))
                parseBundle(bundle.readText()).flatMap { entry ->
                    roundTrip(language, entry, english.getValue(entry.key).arguments)
                }
            }

        assertEquals(emptyList<Mismatch>(), mismatches)
    }

    private data class Mismatch(
        val key: String,
        val expected: String,
        val actual: String,
    )

    private fun roundTrip(
        language: String,
        entry: Entry,
        args: List<String>,
    ): List<Mismatch> =
        runBlocking {
            val environment = getSystemResourceEnvironment()
            val results =
                when (entry) {
                    is StringEntry -> {
                        val id = Res.allStringResources.getValue(entry.name)
                        listOf(
                            Mismatch(
                                "$language ${entry.key}",
                                entry.value,
                                getString(environment, id, *placeholders(args)),
                            ),
                        )
                    }

                    is PluralEntry -> {
                        entry.forms.map { (category, form) ->
                            val count = sampleCount(language, category)
                            val actual =
                                pluralText(
                                    environment,
                                    Res.allPluralStringResources.getValue(entry.name),
                                    Res.allStringResources.getValue("${entry.name}_zero"),
                                    count,
                                    *placeholders(args.drop(1)),
                                )
                            Mismatch("$language ${entry.key}_$category", form.replace("{{count}}", "$count"), actual)
                        }
                    }
                }
            results.filter { it.expected != it.actual }
        }

    /** 0 for `zero`, which `pluralText` handles itself; otherwise a whole number CLDR files under [category]. */
    private fun sampleCount(
        language: String,
        category: String,
    ): Int {
        if (category == "zero") return 0
        val samples = PluralRules.forLocale(ULocale(language)).getSamples(category).orEmpty()
        val sample = samples.firstOrNull { it != 0.0 && it % 1 == 0.0 }
        return checkNotNull(sample) { "$language has no whole-number sample for $category" }.toInt()
    }

    private fun placeholders(names: List<String>) = names.map { "{{$it}}" }.toTypedArray()
}
