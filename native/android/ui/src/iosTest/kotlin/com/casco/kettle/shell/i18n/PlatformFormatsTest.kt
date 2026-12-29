package com.casco.kettle.shell.i18n

import com.casco.kettle.domain.UnitSystem
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import platform.Foundation.NSLocale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** Foundation's half of `PlatformFormats`, which no iOS app calls yet: Android's is held by the screens' suites. */
class PlatformFormatsTest {
    private val en = NSLocale("en_US")
    private val pt = NSLocale("pt_BR")
    private val saturday = LocalDate(2026, 11, 7)

    @Test
    fun `dates take the locale's own order and words`() {
        val at = Instant.parse("2026-08-04T12:00:00Z")
        assertEquals("Aug 4", formatMonthDay(at, en, TimeZone.UTC))
        assertEquals("4 de ago.", formatMonthDay(at, pt, TimeZone.UTC))
        assertEquals("Tuesday, August 4", formatLongDate(at, en, TimeZone.UTC))
    }

    @Test
    fun `a date is read in the zone it's given`() {
        val at = Instant.parse("2026-08-04T23:30:00Z")
        assertEquals("Aug 5", formatMonthDay(at, en, TimeZone.of("Asia/Tokyo")))
    }

    @Test
    fun `a phone on another calendar still reads Gregorian dates`() {
        val at = Instant.parse("2026-08-04T12:00:00Z")
        val islamic = NSLocale("en_US@calendar=islamic-umalqura")
        assertEquals("Aug 4", formatMonthDay(at, islamic, TimeZone.UTC))
        val range = formatDayRange(LocalDate(2026, 11, 1), saturday, islamic, withYear = true)
        assertEquals("Nov 1 – 7, 2026", range.map { if (it.isWhitespace()) ' ' else it }.joinToString(""))
    }

    @Test
    fun `weekdays are the standalone forms`() {
        assertEquals("S", formatNarrowWeekday(saturday, en))
        assertEquals("Sat", formatShortWeekday(saturday, en))
        assertEquals("sáb.", formatShortWeekday(saturday, pt))
    }

    @Test
    fun `a range says its month once and its year when asked`() {
        val sunday = LocalDate(2026, 11, 1)

        // The spaces round the dash are thin ones.
        fun said(withYear: Boolean) =
            formatDayRange(sunday, saturday, en, withYear).map { if (it.isWhitespace()) ' ' else it }.joinToString("")
        assertEquals("Nov 1 – 7", said(withYear = false))
        assertEquals("Nov 1 – 7, 2026", said(withYear = true))
    }

    @Test
    fun `a locale's tag is its language and region alone`() {
        assertEquals("pt-BR", languageTag(pt))
        assertEquals("en-US", languageTag(NSLocale("en_US@calendar=islamic-umalqura")))
    }

    @Test
    fun `the week and the units follow the region`() {
        assertEquals(DayOfWeek.SUNDAY, firstWeekday(en))
        assertEquals(DayOfWeek.MONDAY, firstWeekday(NSLocale("en_GB")))
        assertEquals(UnitSystem.IMPERIAL, deviceUnitSystem(en))
        assertEquals(UnitSystem.METRIC, deviceUnitSystem(NSLocale("en_GB")))
        assertEquals(UnitSystem.METRIC, deviceUnitSystem(pt))
    }
}
