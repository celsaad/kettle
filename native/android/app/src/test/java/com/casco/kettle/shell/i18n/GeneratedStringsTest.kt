package com.casco.kettle.shell.i18n

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.casco.kettle.strings.PLATFORM_KEYS
import com.casco.kettle.strings.StringEntry
import com.casco.kettle.strings.parseBundle
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/**
 * The few strings the platform reads from XML ([PLATFORM_KEYS]), read back through Android's own resource
 * stack, against the bundles they came from. What aapt2 does with an escape is the part the generator's
 * own tests can only assume. Every other string is `Res`'s, and `:ui`'s `ComposeStringsTest`'s to hold.
 */
@RunWith(RobolectricTestRunner::class)
class GeneratedStringsTest {
    /** It finds the bundles itself, so a new language is covered the day its JSON lands. */
    @Test
    fun `every string the platform reads is there in every language, as its bundle wrote it`() {
        val locales = File(checkNotNull(System.getProperty("kettle.localesDir")) { "set by Gradle" })
        val bundles = locales.listFiles { file -> file.extension == "json" }.orEmpty()
        check(bundles.size > 1) { "no translations found in $locales" }

        for (bundle in bundles) {
            RuntimeEnvironment.setQualifiers(bundle.nameWithoutExtension)
            val context = ApplicationProvider.getApplicationContext<Context>()
            val entries = parseBundle(bundle.readText()).filter { it.key in PLATFORM_KEYS }
            val read =
                entries.associate {
                    val id = context.resources.getIdentifier(it.name, "string", context.packageName)
                    it.key to context.getString(id)
                }

            assertEquals(bundle.name, PLATFORM_KEYS, read.keys)
            assertEquals(bundle.name, entries.associate { it.key to (it as StringEntry).value }, read)
        }
    }
}
