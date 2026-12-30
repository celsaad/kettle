package com.casco.kettle.ios

import kotlin.test.Test
import kotlin.test.assertEquals

class ResolvedLanguageTest {
    @Test
    fun `the resolved language goes first under the reader's own tag`() {
        assertEquals(listOf("pt-BR", "fr-FR", "ja"), resolvedFirst(listOf("fr-FR", "pt-BR", "ja"), "pt"))
    }

    @Test
    fun `a language that is first already stays as it was`() {
        assertEquals(listOf("ja-JP", "en"), resolvedFirst(listOf("ja-JP", "en"), "ja"))
    }

    @Test
    fun `none of the reader's declared puts the app's own first`() {
        assertEquals(listOf("en", "fr-FR"), resolvedFirst(listOf("fr-FR"), "en"))
    }
}
