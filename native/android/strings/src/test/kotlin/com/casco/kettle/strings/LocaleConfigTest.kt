package com.casco.kettle.strings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LocaleConfigTest {
    @Test
    fun `every bundle is one locale in the system's per-app language list, English first`() {
        assertEquals(
            """
            <?xml version="1.0" encoding="utf-8"?>
            <!-- Generated from locales/ by :strings. Add a bundle, not a line here. -->
            <locale-config xmlns:android="http://schemas.android.com/apk/res/android">
                <locale android:name="en" />
                <locale android:name="de" />
                <locale android:name="ja" />
                <locale android:name="pt" />
            </locale-config>

            """.trimIndent(),
            // "de" sorts before "en", so English first is the comparator's doing, not the alphabet's.
            localeConfig(listOf("pt", "en", "de", "ja")),
        )
    }
}
