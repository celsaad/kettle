package com.casco.kettle.strings

import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/**
 * The same bundles in [ResourceDialect.COMPOSE], for `:ui`'s `Res`. Only what differs from aapt2's
 * dialect is here; naming, numbering, plurals and every check are the shared code `AndroidStringsTest`
 * covers. `:ui`'s `ComposeStringsTest` reads every bundle back through Compose's own converter.
 */
class ComposeStringsTest {
    private fun english(json: String) =
        generateResources(mapOf("en" to json), ResourceDialect.COMPOSE).getValue("values")

    private fun line(value: String) =
        english("""{ "k": ${JsonPrimitive(value)} }""")
            .lines()
            .single { it.trimStart().startsWith("<string") }
            .trim()

    @Test
    fun `quotes are literal, since the converter unescapes no backslash before them`() {
        assertEquals("""<string name="k">Don't say "hi"</string>""", line("""Don't say "hi""""))
    }

    @Test
    fun `XML's entities and the converter's own escapes are the only escaping`() {
        assertEquals("""<string name="k">Steady &amp; Strong &lt; 5 &gt; 3</string>""", line("Steady & Strong < 5 > 3"))
        assertEquals("""<string name="k">one\ntwo\tthree</string>""", line("one\ntwo\tthree"))
        assertEquals("""<string name="k">a \\ b, \\n, \\u0041</string>""", line("""a \ b, \n, \u0041"""))
    }

    @Test
    fun `spaces, at signs and question marks stand as written`() {
        assertEquals("""<string name="k"> · kg</string>""", line(" · kg"))
        assertEquals("""<string name="k">a  b </string>""", line("a  b "))
        assertEquals("""<string name="k">@home ?attr</string>""", line("@home ?attr"))
    }

    @Test
    fun `a percent sign is never doubled and never marked unformatted`() {
        // The formatter replaces `%1$s` and nothing else, so `%%` would reach the screen as two.
        assertEquals("""<string name="k">100%</string>""", line("100%"))
        assertEquals("""<string name="k">%1${'$'}s%</string>""", line("{{n}}%"))
    }

    @Test
    fun `text Compose can't carry fails the build rather than rendering wrong`() {
        val specifier = assertThrows<IllegalArgumentException> { line("costs %1${'$'}s") }
        assertEquals("en k: a literal %N\$ reads as an argument in Compose", specifier.message)
        val control = assertThrows<IllegalArgumentException> { line("a\rb") }
        assertEquals("en k: a control character Compose's strings.xml can't carry", control.message)
    }

    @Test
    fun `the checks are the same as Android's`() {
        assertThrows<IllegalArgumentException> { line("{{- name}}") }
    }

    @Test
    fun `English alone writes a plural's other form as a string too, and only for Compose`() {
        val json = """{ "k_one": "{{count}} set", "k_other": "{{count}} sets" }"""
        val bundles = mapOf("en" to json, "pt" to json.replace("{ ", """{ "k_zero": "none", """))
        val fallback = """<string name="k_other">%1${'$'}s sets</string>"""

        val compose = generateResources(bundles, ResourceDialect.COMPOSE)
        assertTrue(fallback in compose.getValue("values"))
        assertFalse("k_other" in compose.getValue("values-pt"))
        assertFalse("k_other" in generateResources(bundles, ResourceDialect.ANDROID).getValue("values"))
    }
}
