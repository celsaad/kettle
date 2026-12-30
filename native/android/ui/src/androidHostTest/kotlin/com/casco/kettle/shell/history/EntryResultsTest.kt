package com.casco.kettle.shell.history

import com.casco.kettle.domain.EntryResult
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.shell.i18n.composed
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [entryResultText], each shape in `pt` as RN's `formatEntryResult` renders it, and a reps entry's
 * load, which is native's alone, since a History row shows what an entry put up in these words. In
 * `pt` for the screen tests' reason, and because its plurals have the `_zero` step English lacks.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt")
class EntryResultsTest {
    private fun text(
        result: EntryResult,
        units: UnitSystem = UnitSystem.METRIC,
    ) = composed { entryResultText(result, units) }

    // As every time reads (#462), m:ss to the whole second: a half rounds up.
    @Test
    fun `holds are each set's time`() {
        assertEquals("0:40 · 0:53", text(EntryResult.Holds(listOf(40.0, 52.5))))
    }

    @Test
    fun `reps are each set's count, in one phrase`() {
        assertEquals("8 · 6 repetições", text(EntryResult.Reps(listOf(8, 6), listOf(null, null))))
    }

    @Test
    fun `one load across every set goes in front, as the boards write it`() {
        assertEquals("60 kg · 8, 8, 6", text(EntryResult.Reps(listOf(8, 8, 6), listOf(60.0, 60.0, 60.0))))
    }

    // Stored in kilograms, read in the reader's unit, as every weight is.
    @Test
    fun `the load is in the reader's unit`() {
        assertEquals("50 lb · 10", text(EntryResult.Reps(listOf(10), listOf(22.6796185)), UnitSystem.IMPERIAL))
    }

    // The schema reads `sets: []` as valid, so a hand-edited file can carry one; a crash here would cost
    // the whole Sessions tab.
    @Test
    fun `an entry with no sets reads as none rather than crashing`() {
        assertEquals(" repetições", text(EntryResult.Reps(emptyList(), emptyList())))
    }

    // The session editor saves a typed "0" as a load; records count it as none, and so does this.
    @Test
    fun `a load of zero is no load`() {
        assertEquals("8 · 8 repetições", text(EntryResult.Reps(listOf(8, 8), listOf(0.0, 0.0))))
        assertEquals("8 × 20 kg · 6 repetições", text(EntryResult.Reps(listOf(8, 6), listOf(20.0, 0.0))))
    }

    // 22.7 kg from the runner and "50" lb typed in the editor are one load to an imperial reader.
    @Test
    fun `loads that read the same are one load`() {
        assertEquals(
            "50 lb · 8, 6",
            text(EntryResult.Reps(listOf(8, 6), listOf(22.7, 22.6796185)), UnitSystem.IMPERIAL),
        )
    }

    // Each language's own separator: a hardcoded ", " would put a Latin comma in Japanese.
    @Test
    @Config(qualifiers = "ja")
    fun `separates the reps as the reader's language does`() {
        assertEquals("60 kg · 8、8、6", text(EntryResult.Reps(listOf(8, 8, 6), listOf(60.0, 60.0, 60.0))))
    }

    // One load in front would claim a weight some sets didn't carry.
    @Test
    fun `loads that differ, or a set without one, go set by set`() {
        assertEquals(
            "8 × 60 kg · 6 × 55 kg",
            text(EntryResult.Reps(listOf(8, 6), listOf(60.0, 55.0))),
        )
        assertEquals(
            "8 × 60 kg · 6 repetições",
            text(EntryResult.Reps(listOf(8, 6), listOf(60.0, null))),
        )
    }

    @Test
    fun `rounds add extra reps only when there are some`() {
        assertEquals("1 rodada", text(EntryResult.Rounds(1, null)))
        assertEquals("0 rodadas", text(EntryResult.Rounds(0, 0)))
        assertEquals("7 rodadas + 3 repetições", text(EntryResult.Rounds(7, 3)))
    }

    @Test
    fun `intervals add their reps only when any were entered`() {
        assertEquals("2 intervalos", text(EntryResult.Intervals(2, null)))
        assertEquals("3 intervalos · 1 repetição", text(EntryResult.Intervals(3, 1)))
    }

    @Test
    fun `cardio says whichever of time and distance it has`() {
        assertEquals("10:00 · 2000 m", text(EntryResult.Cardio(600.0, 2000.0)))
        assertEquals("1500 m", text(EntryResult.Cardio(null, 1500.0)))
    }

    // The time first and then its load, which swapped would read as a load at a time.
    @Test
    fun `a loaded distance whose loads differ says each time at its load`() {
        val carries = EntryResult.LoadedDistance(50.0, listOf(41.0, 43.0), listOf(152.0, 160.0))
        assertEquals("50 m · 0:41 com 152 kg · 0:43 com 160 kg", text(carries))
    }

    @Test
    fun `rest is the seconds taken`() {
        assertEquals("1:30", text(EntryResult.Rest(90.0)))
    }
}
