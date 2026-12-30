package com.casco.kettle.shell.runner

import com.casco.kettle.domain.IDLE_END_DEFAULT_MINUTES
import com.casco.kettle.domain.idleLimitMsOf
import org.junit.Assert.assertEquals
import org.junit.Test

/** The service's idle limit (#744): the debug override first, then Settings, then the default. */
class IdleLimitOrderTest {
    @Test
    fun `the override wins, Settings' Off included, and Settings isn't read while it's set`() {
        assertEquals(20_000L, idleLimitMs(20_000L) { error("Settings read while the override is set") })
        assertEquals(20_000L, idleLimitMs(20_000L) { 0 })
    }

    @Test
    fun `with no override, Settings' minutes, and the default with no preferences file`() {
        assertEquals(idleLimitMsOf(30), idleLimitMs(null) { 30 })
        assertEquals(0L, idleLimitMs(null) { 0 })
        assertEquals(idleLimitMsOf(IDLE_END_DEFAULT_MINUTES), idleLimitMs(null) { null })
    }
}
