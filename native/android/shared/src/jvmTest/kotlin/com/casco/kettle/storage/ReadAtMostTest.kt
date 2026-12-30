package com.casco.kettle.storage

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** The picked file's read, which `:app`'s file picker makes. */
class ReadAtMostTest {
    @Test
    fun `reads a stream whole up to the limit, and gives up past it`() {
        val bytes = ByteArray(10_000) { it.toByte() }

        assertEquals(bytes.toList(), bytes.inputStream().readAtMost(10_000)?.toList())
        assertNull(bytes.inputStream().readAtMost(9_999))
    }
}
