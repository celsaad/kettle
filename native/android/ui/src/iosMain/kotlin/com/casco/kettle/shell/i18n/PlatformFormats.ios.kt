package com.casco.kettle.shell.i18n

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toNSTimeZone
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateIntervalFormatter
import platform.Foundation.NSLocaleMeasurementSystem
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.localeIdentifier
import kotlin.time.Instant

// Compiled and tested from #595; no iOS app draws with it until M8's Phase 2.

internal actual fun formatSkeleton(
    at: Instant,
    locale: PlatformLocale,
    zone: TimeZone,
    skeleton: String,
): String =
    formatter(locale, zone)
        .apply { setLocalizedDateFormatFromTemplate(skeleton) }
        .stringFromDate(at.toNsDate())

internal actual fun formatWeekday(
    date: LocalDate,
    locale: PlatformLocale,
    pattern: String,
): String =
    formatter(locale, TimeZone.UTC)
        .apply { dateFormat = pattern }
        .stringFromDate(date.utcStart())

/** Gregorian whatever the phone's calendar is, as Android's formatters are. */
private fun formatter(
    zoneLocale: PlatformLocale,
    zone: TimeZone,
) = NSDateFormatter().apply {
    locale = zoneLocale
    calendar = gregorian(zoneLocale)
    timeZone = zone.toNSTimeZone()
}

private fun gregorian(of: PlatformLocale) =
    checkNotNull(NSCalendar.calendarWithIdentifier(NSCalendarIdentifierGregorian)) { "Foundation always has it" }
        .apply { locale = of }

actual fun formatDayRange(
    from: LocalDate,
    to: LocalDate,
    locale: PlatformLocale,
    withYear: Boolean,
): String {
    val reader = locale
    return NSDateIntervalFormatter()
        .apply {
            this.locale = reader
            calendar = gregorian(reader)
            timeZone = TimeZone.UTC.toNSTimeZone()
            dateTemplate = if (withYear) "yMMMd" else "MMMd"
        }.stringFromDate(from.utcStart(), toDate = to.utcStart())
}

private fun Instant.toNsDate(): NSDate = NSDate.dateWithTimeIntervalSince1970(toEpochMilliseconds() / MILLIS_PER_SECOND)

private fun LocalDate.utcStart(): NSDate = atStartOfDayIn(TimeZone.UTC).toNsDate()

actual fun firstWeekday(locale: PlatformLocale): DayOfWeek {
    // Counted from Sunday = 1, ISO from Monday = 1, so only Sunday doesn't shift down by one.
    val first = gregorian(locale).firstWeekday.toInt()
    return if (first == 1) DayOfWeek.SUNDAY else DayOfWeek(first - 1)
}

internal actual fun measuresInUsUnits(locale: PlatformLocale): Boolean =
    locale.objectForKey(NSLocaleMeasurementSystem) == US_MEASURES

/** What Foundation calls it; the metric one is "Metric" and Britain's "U.K.". */
private const val US_MEASURES = "U.S."

private const val MILLIS_PER_SECOND = 1000.0

/** The identifier without its `@calendar=…`, and with a tag's hyphens. */
actual fun languageTag(locale: PlatformLocale): String = locale.localeIdentifier.substringBefore('@').replace('_', '-')
