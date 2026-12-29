package com.casco.kettle.shell.runner

import com.casco.kettle.domain.IntervalVariant
import com.casco.kettle.shell.i18n.Strings
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * An interval's name as its lines say it (#462): the library's words, never the YAML id, and Cardio
 * capitalised as its badge is, where the lower-case "cardio" is a list's word. In `pt`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt")
class VariantNameTest {
    private val strings = Strings()

    @Test
    fun `names each variant as the library does`() {
        assertEquals("HIIT", strings.variantName(IntervalVariant.HIIT))
        assertEquals("EMOM", strings.variantName(IntervalVariant.EMOM))
        assertEquals("AMRAP", strings.variantName(IntervalVariant.AMRAP))
        assertEquals("Cardio", strings.variantName(IntervalVariant.CARDIO))
    }
}
