package com.casco.kettle.shell.i18n

import android.icu.text.DateIntervalFormat
import android.icu.util.DateInterval
import android.icu.util.LocaleData
import android.icu.util.ULocale
import android.os.Build
import android.text.format.DateFormat
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import java.text.FieldPosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import kotlin.time.Instant

// `SimpleDateFormat` because `getBestDateTimePattern` returns a pattern for that class.
internal actual fun formatSkeleton(
    at: Instant,
    locale: PlatformLocale,
    zone: TimeZone,
    skeleton: String,
): String =
    SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
        .apply { timeZone = java.util.TimeZone.getTimeZone(zone.id) }
        .format(Date(at.toEpochMilliseconds()))

/**
 * ICU's formatter, not `SimpleDateFormat`: the locale's pattern for a narrow weekday is the standalone
 * `ccccc`, which `java.text` refuses, and on a JVM `java.text` reads `EEEEE` as the full name.
 */
internal actual fun formatWeekday(
    date: LocalDate,
    locale: PlatformLocale,
    pattern: String,
): String =
    android.icu.text
        .SimpleDateFormat(pattern, locale)
        .apply { timeZone = android.icu.util.TimeZone.GMT_ZONE }
        .format(Date(date.utcMillis()))

actual fun formatDayRange(
    from: LocalDate,
    to: LocalDate,
    locale: PlatformLocale,
    withYear: Boolean,
): String =
    DateIntervalFormat
        .getInstance(if (withYear) "yMMMd" else "MMMd", locale)
        .apply { timeZone = android.icu.util.TimeZone.GMT_ZONE }
        .format(DateInterval(from.utcMillis(), to.utcMillis()), StringBuffer(), FieldPosition(0))
        .toString()

private fun LocalDate.utcMillis() = atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()

/** From `Calendar` in the device's locale, which is where expo-localization read it. */
actual fun firstWeekday(locale: PlatformLocale): DayOfWeek {
    // Calendar counts from Sunday = 1, ISO from Monday = 1, so only Sunday doesn't shift down by one.
    val first = Calendar.getInstance(locale).firstDayOfWeek
    return if (first == Calendar.SUNDAY) DayOfWeek.SUNDAY else DayOfWeek(first - 1)
}

/**
 * Decided as expo-localization decided what RN read: ICU's answer from API 28, where it arrived, and
 * expo's own list of regions below that.
 */
internal actual fun measuresInUsUnits(locale: PlatformLocale): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        LocaleData.getMeasurementSystem(ULocale.forLocale(locale)) == LocaleData.MeasurementSystem.US
    } else {
        locale.country in US_UNIT_REGIONS
    }

/** expo-localization's `USES_IMPERIAL`. */
private val US_UNIT_REGIONS = setOf("US", "LR", "MM")

actual fun languageTag(locale: PlatformLocale): String = locale.toLanguageTag()
