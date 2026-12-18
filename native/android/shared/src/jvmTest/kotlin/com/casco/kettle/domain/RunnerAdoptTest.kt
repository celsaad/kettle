package com.casco.kettle.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * A load picked from last time or Try (#410), which the library takes only when its set is logged with
 * it. The engine decides, so every sender of the log, the phone or the session card, gets the same rule.
 */
class RunnerAdoptTest {
    private fun pullups() = Runner(workoutOf(single("pullups")))

    @Test
    fun `sets the load and reps at once, and adopts nothing until the set is logged`() {
        val runner = pullups()
        runner.pick(25.0, 8)

        assertEquals(25.0, runner.inputs.weightKg)
        assertEquals(8L, runner.inputs.reps)
        assertEquals(emptyList<RunnerEffect.AdoptLoad>(), runner.adopted)
    }

    @Test
    fun `adopts the picked load when its set is logged`() {
        val runner = pullups()
        runner.pick(25.0, 8)
        runner.advance()

        assertEquals(listOf(RunnerEffect.AdoptLoad("pullups", 25.0)), runner.adopted)
        val set = runner.entry<SessionEntry.Reps>("pullups")?.sets?.single()
        assertEquals(8L to 25.0, set?.let { it.reps to it.weightKg })
    }

    @Test
    fun `adopts the picked load when the session is ended on its set`() {
        val runner = pullups()
        runner.pick(25.0, 8)
        runner.finish()

        assertEquals(listOf(RunnerEffect.AdoptLoad("pullups", 25.0)), runner.adopted)
    }

    @Test
    fun `adopts nothing once the load is changed after the pick`() {
        val runner = pullups()
        runner.pick(25.0, 8)
        runner.weight(27.5)
        runner.advance()

        assertEquals(emptyList<RunnerEffect.AdoptLoad>(), runner.adopted)
    }

    @Test
    fun `adopts only once, for the set it was picked on`() {
        val runner = pullups()
        runner.pick(25.0, 8)
        runner.advance()
        runner.advance() // the rest
        runner.advance() // the second set, at the load the first one left

        assertEquals(1, runner.adopted.size)
    }

    /**
     * A log aimed at a step already left is refused, and refused logs adopt nothing. The screen used to
     * judge the adopt from a view that hadn't caught up with a card's tap, and adopted a load for a set that
     * was never logged. The pick stays held for a log that does land.
     */
    @Test
    fun `adopts nothing for a log or a finish the engine refuses`() {
        val runner = pullups()
        val stale = runner.snapshot.visit
        runner.advance() // the first set
        runner.advance() // the rest
        runner.pick(25.0, 8)

        runner.send(RunnerCommand.Advance(stale))
        assertEquals(25.0, runner.state.pickedLoadKg)
        runner.send(RunnerCommand.Finish(stale)) // ends the session, committing nothing
        assertEquals(emptyList<RunnerEffect.AdoptLoad>(), runner.adopted)
    }

    @Test
    fun `drops the pick once its set is left by Back, so the set come back to adopts nothing`() {
        val runner = pullups()
        runner.advance() // the first set
        runner.advance() // the rest
        runner.pick(25.0, 8)

        runner.prev()
        runner.advance() // the rest again, back to the second set at a fresh visit
        runner.weight(25.0)
        runner.advance()
        assertEquals(emptyList<RunnerEffect.AdoptLoad>(), runner.adopted)
    }

    @Test
    fun `refuses a pick off a reps set, and a late one`() {
        val runner = pullups()
        val set = runner.snapshot.visit
        runner.advance() // onto the rest

        val before = runner.state
        runner.pick(25.0, 8)
        runner.send(RunnerCommand.PickLoad(25.0, 8, set))
        assertEquals(before, runner.state)
    }

    /** Memory only (#410): a kill between the tap and the log leaves the library as it was. */
    @Test
    fun `holds the pick outside the snapshot, so a session resumed after a kill adopts nothing`() {
        val runner = pullups()
        runner.pick(25.0, 8)
        val prompt =
            recoverRunner(
                encodeRunnerSnapshot(runner.snapshot),
                SessionFile.Read(runner.written, runner.now),
            ) as RunnerRecovery.Prompt
        runner.state = resumeRunner(prompt, runner.now).state

        assertEquals(25.0, runner.inputs.weightKg)
        assertNull(runner.state.pickedLoadKg)
        runner.advance()
        assertEquals(emptyList<RunnerEffect.AdoptLoad>(), runner.adopted)
    }
}
