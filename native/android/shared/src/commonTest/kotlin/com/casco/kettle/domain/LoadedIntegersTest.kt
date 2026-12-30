package com.casco.kettle.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Whole numbers at and past a Long's end, which the engine loads one way on the JVM and can't on iOS. */
class LoadedIntegersTest {
    private fun loaded(text: String) = (loadYaml("n: $text\n") as YamlLoad.Loaded).value.let { (it as Map<*, *>)["n"] }

    @Test
    fun `a whole number that fits a Long keeps every digit`() {
        assertEquals(Long.MAX_VALUE, loaded("9223372036854775807"))
        assertEquals(Long.MIN_VALUE, loaded("-9223372036854775808"))
        assertEquals(255, loaded("0xFF"))
        assertEquals(8, loaded("0o10"))
    }

    /** The engine counts the zeros among the digits, and takes these for past a Long. */
    @Test
    fun `leading zeros change nothing`() {
        val zeros = "0".repeat(30)

        for (text in listOf("${zeros}8", "+${zeros}8", "0x${zeros}8", "0o${zeros}10")) assertEquals(8, loaded(text))
        assertEquals(-8, loaded("-${zeros}8"))
    }

    @Test
    fun `one past a Long is the double nearest it`() {
        assertEquals(9223372036854775808.0, loaded("9223372036854775808"))
        assertEquals(-1e20, loaded("-100000000000000000000"))
        assertEquals(1e20, loaded("+100000000000000000000"))
        assertEquals(18446744073709551616.0, loaded("0x10000000000000000"))
        assertEquals(9223372036854775808.0, loaded("0o1000000000000000000000"))
        assertEquals(Double.POSITIVE_INFINITY, loaded("9".repeat(400)))
    }

    @Test
    fun `a library holding one is refused or read and never thrown on`() {
        fun library(junk: String) = "version: 1\nexercises: []\nworkouts: []\nprograms: []\n$junk"

        assertIs<ParseResult.Ok<Library>>(parseLibraryYaml(library("junk: 99999999999999999999\n")))
        assertIs<ParseResult.Ok<Library>>(parseLibraryYaml(library("99999999999999999999: junk\n")))
        assertIs<ParseResult.SchemaMismatch>(parseLibraryYaml("version: 99999999999999999999\n"))
        assertIs<ParseResult.InvalidYaml>(parseLibraryYaml(library("junk: !!int x\n")))
    }
}
