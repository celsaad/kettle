package com.casco.kettle.shell.timeline

import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.shell.i18n.composed
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Both [circuitWord]s (#699), a screen's and the notification's: a circuit's own name, or the word for one. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt")
class CircuitWordTest {
    /** Taken as it is, a name of only spaces would open a label with nothing: " · rodada 1 de 3". */
    @Test
    fun `a circuit with no name, or only spaces for one, is Circuito`() {
        for (name in listOf(null, "", "  ")) {
            assertEquals("Circuito", composed { circuitWord(name) })
            assertEquals("Circuito", Strings().circuitWord(name))
        }
    }

    @Test
    fun `a circuit's own name is said verbatim`() {
        assertEquals(" Finisher", composed { circuitWord(" Finisher") })
        assertEquals(" Finisher", Strings().circuitWord(" Finisher"))
    }
}
