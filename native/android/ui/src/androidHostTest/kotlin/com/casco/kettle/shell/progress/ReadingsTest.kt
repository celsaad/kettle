package com.casco.kettle.shell.progress

import com.casco.kettle.domain.RecordKind
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.shell.i18n.composed
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The progress chart's axis labels (#413): the top line carries the unit, the rest are bare numbers,
 * and a weight's axis is in the reader's units. In `pt`, so the unit words are the bundle's.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt")
class ReadingsTest {
    private fun readings(
        kind: RecordKind,
        units: UnitSystem = UnitSystem.METRIC,
    ) = Readings(kind, units)

    @Test
    fun `the top line carries the unit, and the lines under it are bare numbers`() {
        val weight = readings(RecordKind.HeaviestSet, UnitSystem.IMPERIAL)

        assertEquals("60 lb", composed { weight.axis(60.0, top = true) })
        assertEquals("40", composed { weight.axis(40.0, top = false) })
        assertEquals("0", composed { weight.axis(0.0, top = false) })
    }

    /** A hold's every line is m:ss (#462): "1:30" over a bare "60" read as minutes over seconds. */
    @Test
    fun `a hold's lines are all minutes and seconds, and reps' top in reps`() {
        assertEquals("1:00", composed { readings(RecordKind.LongestHold).axis(60.0, top = true) })
        assertEquals("0:30", composed { readings(RecordKind.LongestHold).axis(30.0, top = false) })
        assertEquals("15 repetições", composed { readings(RecordKind.MostReps).axis(15.0, top = true) })
    }

    /**
     * An AMRAP's record is its rounds (#712): it read "7 reps · ▲ 1 rep" when it fell through to the
     * reps plural. In `pt` because "rodadas" and "repetições" are words an English literal can't fake.
     */
    @Test
    fun `an AMRAP's record reads in rounds, and its change pluralises on one`() {
        val rounds = readings(RecordKind.MostRounds)

        assertEquals("7 rodadas", composed { rounds.reading(7.0) })
        assertEquals("12 rodadas", composed { rounds.axis(12.0, top = true) })
        assertEquals("▲ 1 rodada", composed { rounds.change(1.0) })
        assertEquals("+1 rodada", composed { rounds.delta(1.0) })
        assertEquals("−2 rodadas", composed { rounds.delta(-2.0) })
        assertEquals("0 rodadas", composed { rounds.reading(0.0) })
        assertEquals(1.0, rounds.minStep, 0.0)
    }

    /** Stored in kilograms always: the axis is round in what the reader reads, so a weight is converted first. */
    @Test
    fun `puts a weight in the reader's units for the axis, and nothing else`() {
        assertEquals(48.5, readings(RecordKind.HeaviestSet, UnitSystem.IMPERIAL).display(22.0), 0.01)
        assertEquals(22.0, readings(RecordKind.HeaviestSet).display(22.0), 0.0)
        assertEquals(22.0, readings(RecordKind.MostReps, UnitSystem.IMPERIAL).display(22.0), 0.0)
    }

    /** A rep, a round and a second are whole, so the axis never steps under one; a weight can. */
    @Test
    fun `steps a counted measure's axis in ones at least, and a weight's however finely`() {
        assertEquals(1.0, readings(RecordKind.MostReps).minStep, 0.0)
        assertEquals(1.0, readings(RecordKind.LongestHold).minStep, 0.0)
        assertEquals(0.0, readings(RecordKind.HeaviestSet).minStep, 0.0)
    }
}
