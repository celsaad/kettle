package com.casco.kettle.shell.i18n

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

// What only the platform knows of a language (#407): how a locale writes dates, starts its week
// and measures. Each platform reads its own ICU data; everything built on these is common.

/**
 * [at] in [zone] with the fields the Unicode [skeleton] names, "MMMd" say, in the locale's own best pattern
 * for them.
 */
internal expect fun formatSkeleton(
    at: Instant,
    locale: PlatformLocale,
    zone: TimeZone,
    skeleton: String,
): String

/** [date]'s weekday by a standalone [pattern]: "ccc" the short name, "ccccc" the narrow one. */
internal expect fun formatWeekday(
    date: LocalDate,
    locale: PlatformLocale,
    pattern: String,
): String

/**
 * A week's days as one range in the locale's own words (#414), "Nov 1 – 7", "Oct 29 – Nov 4" or
 * "1–7 de nov.": ICU's interval format, which says the month once when the two ends share it. With
 * [withYear], "Nov 2 – 8, 2025": a log longer than a year would otherwise title two weeks alike, and the
 * rows under them say only the day and weekday.
 */
expect fun formatDayRange(
    from: LocalDate,
    to: LocalDate,
    locale: PlatformLocale,
    withYear: Boolean = false,
): String

/** The first day of the week: the day the reader's calendar starts its week on. */
expect fun firstWeekday(locale: PlatformLocale): DayOfWeek

/** Whether [locale] measures in US units. */
internal expect fun measuresInUsUnits(locale: PlatformLocale): Boolean

/** [locale] as a BCP 47 tag, like `pt-BR`: how the shipped libraries' tables are looked up. */
expect fun languageTag(locale: PlatformLocale): String
