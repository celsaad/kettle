package com.casco.kettle.shell.i18n

import kotlinx.datetime.LocalDate

// Sessions' week labels (#414), beside LocaleFormats.kt's, which has its share of functions.

/**
 * The short weekday under a Sessions row's day (#414), "Wed" or "qua.": the standalone form, as
 * [formatNarrowWeekday]'s is.
 */
fun formatShortWeekday(
    date: LocalDate,
    locale: PlatformLocale,
): String = formatWeekday(date, locale, "ccc")
