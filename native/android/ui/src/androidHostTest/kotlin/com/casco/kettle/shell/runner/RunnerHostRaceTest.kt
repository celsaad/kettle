package com.casco.kettle.shell.runner

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * [RunnerHost]'s start and session moved from two threads at once (#318): the main one, where the screen
 * opens and leaves, and the runner's, which adopts. Run many times over, since a step that isn't one
 * fails only on the interleavings that split it.
 */
class RunnerHostRaceTest {
    @get:Rule
    val folder = TemporaryFolder()

    @After
    fun clear() {
        RunnerHost.startEnded()
        RunnerHost.release(RunnerHost.session)
        RunnerHost.publish(RunnerView.Idle)
    }

    /** Runs both at the same moment, each on its own thread. */
    private fun together(
        one: () -> Unit,
        other: () -> Unit,
    ) {
        val gate = CyclicBarrier(2)
        val beside =
            thread {
                gate.await()
                other()
            }
        gate.await()
        one()
        beside.join()
    }

    private fun session(loop: FakeRunnerLoop): RunnerSession {
        lateinit var created: RunnerSession
        created =
            RunnerSession(
                planOf(PLANK),
                null,
                loop,
                now = { loop.now },
                effects = testEffects(RunnerStateFile(folder.root.path, loop, NO_LOG), writeSession = {}),
                publish = RunnerHost.publisher({ created }) {},
                idleLimitMs = { 0L },
            )
        return created
    }

    @Test
    fun `two starts at once send one`() {
        repeat(ROUNDS) {
            val sent = AtomicInteger()
            together({ RunnerHost.open { sent.incrementAndGet() } }, { RunnerHost.open { sent.incrementAndGet() } })

            assertEquals(1, sent.get())
            RunnerHost.startEnded()
        }
    }

    @Test
    fun `a leave as the session is adopted always leaves it, held or not`() {
        repeat(ROUNDS) {
            val loop = FakeRunnerLoop()
            val created = session(loop)
            RunnerHost.open {}
            var left: Leave? = null
            together({ left = RunnerHost.leave() }, { RunnerHost.adopt(created) })
            created.begin()
            loop.advanceBy(2 * COUNT_IN_MS)

            assertEquals(Leave.GONE, left)
            assertEquals(RunnerView.Idle, RunnerHost.view.value)
            RunnerHost.release(created)
            RunnerHost.startEnded()
        }
    }

    /** The count-in's end and a leave, at once: whichever the session says won is the one that did (#318). */
    @Test
    fun `a leave as the last tick lands either leaves or says it runs`() {
        repeat(ROUNDS) {
            val loop = FakeRunnerLoop()
            val views = mutableListOf<RunnerView>()
            val session =
                RunnerSession(
                    planOf(PLANK),
                    null,
                    loop,
                    now = { loop.now },
                    effects = testEffects(RunnerStateFile(folder.root.path, loop, NO_LOG), writeSession = {}),
                    publish = { views += it },
                    idleLimitMs = { 0L },
                )
            session.begin()
            loop.advanceBy(COUNT_IN_MS - 1)
            // The leave's own block waits behind the tick, as on the runner's one thread.
            loop.hold()
            var left = false
            together({ left = session.leave() }, { loop.advanceBy(1) })
            loop.flushHeld()

            assertEquals(left, views.last() == RunnerView.Idle)
            assertEquals(!left, views.any { it is RunnerView.Running })
        }
    }

    private companion object {
        const val ROUNDS = 2_000
        const val COUNT_IN_MS = 3_000L
    }
}
