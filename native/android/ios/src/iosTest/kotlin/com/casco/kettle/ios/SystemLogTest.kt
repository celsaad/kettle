package com.casco.kettle.ios

import kotlin.test.Test

class SystemLogTest {
    /** Each of these crashed the process or would: what's logged carries file names and a parser's words. */
    @Test
    fun `logs a plain line and one full of percent signs`() {
        SystemLog.info("No library yet; wrote the seed")
        SystemLog.warn("80% of %@, %s and %n")
        SystemLog.failed("Could not prepare", IllegalStateException("%@"))
    }
}
