package com.casco.kettle.shell.i18n

import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.units_kg
import com.casco.kettle.ui.res.units_lb
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.jetbrains.compose.resources.StringResource
import kotlin.time.Instant

/**
 * `formatMonthDay`: Intl's `{ month: 'short', day: 'numeric' }`, which is the
 * locale's own best pattern for those fields, "Aug 4" or "4 de ago.".
 */
fun formatMonthDay(
    at: Instant,
    locale: PlatformLocale,
    zone: TimeZone,
): String = formatSkeleton(at, locale, zone, "MMMd")

/**
 * RN's `{ weekday: 'long', month: 'short', day: 'numeric' }`, "Tuesday, Aug 4": what its
 * `formatFullDate` did before its last caller went native (#200).
 */
fun formatFullDate(
    at: Instant,
    locale: PlatformLocale,
    zone: TimeZone,
): String = formatSkeleton(at, locale, zone, "EEEEMMMd")

/** Today's date line (#412), the weekday, day and month in full, "Friday, 13 November", in the locale's order. */
fun formatLongDate(
    at: Instant,
    locale: PlatformLocale,
    zone: TimeZone,
): String = formatSkeleton(at, locale, zone, "EEEEdMMMM")

/**
 * [formatMonthDay] for a calendar date, which has no zone of its own: Stats' calendar labels its weeks
 * by the day they start on, already in the reader's zone.
 */
fun formatMonthDay(
    date: LocalDate,
    locale: PlatformLocale,
): String = formatMonthDay(date.atStartOfDayIn(TimeZone.UTC), locale, TimeZone.UTC)

/** The narrow weekday: "M", "T", or "S" for both Saturday and Sunday. */
fun formatNarrowWeekday(
    date: LocalDate,
    locale: PlatformLocale,
): String = formatWeekday(date, locale, "ccccc")

/**
 * What the app shows until the reader picks one in Settings, imperial where the locale measures in US
 * units ([measuresInUsUnits]).
 */
fun deviceUnitSystem(locale: PlatformLocale): UnitSystem =
    if (measuresInUsUnits(locale)) UnitSystem.IMPERIAL else UnitSystem.METRIC

/** The short unit a weight in [units] is written with, as RN's `units.lb`/`units.kg`. */
fun weightUnit(units: UnitSystem): StringResource =
    if (units == UnitSystem.IMPERIAL) Res.string.units_lb else Res.string.units_kg
