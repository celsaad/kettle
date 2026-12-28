package com.casco.kettle.shell.progress

import androidx.compose.runtime.Composable
import com.casco.kettle.domain.RecordKind
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.jsNumber
import com.casco.kettle.domain.roundHalfUp
import com.casco.kettle.domain.toDisplayWeight
import com.casco.kettle.shell.i18n.timeText
import com.casco.kettle.shell.i18n.weightUnitName
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.analytics_progressDown
import com.casco.kettle.ui.res.analytics_progressFlat
import com.casco.kettle.ui.res.analytics_progressUp
import com.casco.kettle.ui.res.format_rep
import com.casco.kettle.ui.res.format_rep_zero
import com.casco.kettle.ui.res.format_round
import com.casco.kettle.ui.res.format_round_zero
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.sign

/**
 * A progress value as text: kilograms through the reader's units, seconds, reps and rounds rounded. RN's
 * `useProgressReading` and `formatProgressReading`. Stats' Getting stronger rows and the exercise
 * progress screen they open both print through this, so the row and the screen show one number.
 * A loaded distance reads as a load, or as a time when its line is one ([timeLine], #669).
 */
class Readings(
    private val kind: RecordKind,
    private val units: UnitSystem,
    private val timeLine: Boolean = false,
) {
    private val weight = kind == RecordKind.HeaviestSet || (kind == RecordKind.LoadedDistance && !timeLine)
    private val time =
        kind == RecordKind.LongestHold || kind == RecordKind.ForTimeScore ||
            (kind == RecordKind.LoadedDistance && timeLine)

    @Composable
    fun reading(value: Double): String = labelled(if (weight) display(value) else roundHalfUp(value))

    /** A stored value in the reader's units, for the chart's axis to be round in (#413). */
    fun display(value: Double): Double = if (weight) toDisplayWeight(value, units) else value

    /** The least step the chart's axis counts in: a rep, a round and a second are whole. */
    val minStep: Double get() = if (weight) 0.0 else 1.0

    /**
     * An axis line's label, its [value] already in the reader's units: the [top] line carries the unit,
     * "50 lb", and the rest are bare numbers under it, as an axis reads. A hold's lines are all m:ss
     * (#462), which carries its own unit: "1:30" over a bare "60" read as minutes over seconds.
     */
    @Composable
    fun axis(
        value: Double,
        top: Boolean,
    ): String =
        if (top || time) {
            labelled(value)
        } else {
            jsNumber(value)
        }

    /** A value already in the reader's units, with its unit: what [reading] and the axis's top share. */
    @Composable
    private fun labelled(value: Double): String =
        when {
            weight -> {
                "${jsNumber(value)} ${stringResource(weightUnitName(units))}"
            }

            time -> {
                timeText(value)
            }

            // An AMRAP's record is its rounds; load and extra reps only rank it (#712).
            kind == RecordKind.MostRounds -> {
                pluralText(Res.plurals.format_round, Res.string.format_round_zero, value.toInt())
            }

            else -> {
                pluralText(Res.plurals.format_rep, Res.string.format_rep_zero, value.toInt())
            }
        }

    /**
     * The change as the eye reads it (#414): its magnitude after a drawn ▲ or ▼, in ink wherever it's
     * shown. The arrow isn't said, so whatever draws this speaks [delta] instead.
     */
    @Composable
    fun change(delta: Double): String =
        when (delta.sign) {
            0.0 -> delta(0.0)
            1.0 -> "▲ ${reading(delta)}"
            else -> "▼ ${reading(-delta)}"
        }

    /**
     * The change, signed. The magnitude is read and the sign added, so "−1 rep" pluralises on 1; and a
     * flat window has its own words rather than a "+0" that reads as a rounding artefact.
     */
    @Composable
    fun delta(delta: Double): String =
        when (delta.sign) {
            0.0 -> stringResource(Res.string.analytics_progressFlat)
            1.0 -> stringResource(Res.string.analytics_progressUp, reading(abs(delta)))
            else -> stringResource(Res.string.analytics_progressDown, reading(abs(delta)))
        }
}
