package com.casco.kettle.shell.nav

import com.casco.kettle.domain.RunnerStart
import com.casco.kettle.domain.SessionParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigatorTest {
    private val reselected = mutableListOf<Tab>()
    private val navigator = Navigator(onReselect = reselected::add)

    private val bench = RunnerStart.Planned(SessionParams.Workout("bench"))

    private val settings = Route(Destination.Settings)
    private val support = Route(Destination.Support)

    private fun editor(id: String) = Route(Destination.ExerciseEditor, mapOf("id" to id))

    @Test
    fun `it opens on Today with the bar up and nothing above it`() {
        assertEquals(Tab.Today, navigator.tab)
        assertTrue(navigator.barShown)
        assertEquals(Place.Tab, navigator.place)
        assertNull(navigator.sheet)
    }

    @Test
    fun `a tap selects a tab, and a tap on the tab showing is a reselect`() {
        navigator.select(Tab.Progress)
        navigator.select(Tab.Progress)

        assertEquals(Tab.Progress, navigator.tab)
        assertEquals(listOf(Tab.Progress), reselected)
    }

    @Test
    fun `a pushed sheet covers the tab and back pops it`() {
        navigator.select(Tab.Library)
        navigator.push(editor("pushups"))

        assertEquals(editor("pushups"), navigator.sheet)
        assertEquals(Place.Sheet, navigator.place)
        assertFalse(navigator.barShown)

        assertTrue(navigator.back())

        assertNull(navigator.sheet)
        assertEquals(Tab.Library, navigator.tab)
        assertTrue(navigator.barShown)
    }

    /** The rail, which a pushed screen leaves showing (#683): a tap there closes the pushed screens. */
    @Test
    fun `a tap on another tab over pushed screens closes them and goes there`() {
        navigator.push(settings)
        navigator.push(Route(Destination.ProgramDetail))

        navigator.select(Tab.Progress)

        assertEquals(Tab.Progress, navigator.tab)
        assertEquals(Place.Tab, navigator.place)
        assertTrue(navigator.barShown)
        assertEquals(emptyList<Tab>(), reselected)
    }

    @Test
    fun `a tap on the current tab over pushed screens closes them to it as it was left, not a reselect`() {
        val filtered = Route(Destination.Library, mapOf("type" to "amrap"))
        navigator.navigate(filtered)
        navigator.push(Route(Destination.ExerciseDetail, mapOf("id" to "pushups")))

        navigator.select(Tab.Library)

        assertEquals(Place.Tab, navigator.place)
        assertEquals(filtered, navigator.tabRoute(Tab.Library))
        assertEquals(emptyList<Tab>(), reselected)
    }

    @Test
    fun `a tab tap that would close unsaved changes asks first`() {
        navigator.push(editor("pushups"))
        navigator.push(Route(Destination.ExerciseDetail, mapOf("id" to "pushups")))
        navigator.watchUnsaved(navigator.entries.first().id) { Unsaved("Pushups") }

        navigator.select(Tab.Progress)

        assertEquals(HeldArrival(Route(Destination.Progress), "Pushups"), navigator.confirming)
        assertEquals(Tab.Today, navigator.tab)
        assertEquals(2, navigator.entries.size)
    }

    /** #489: pushed screens and sheets share one stack; its top says which place shows. */
    @Test
    fun `pushed screens and sheets stack together, and back walks down them one at a time`() {
        navigator.push(settings)

        assertEquals(Place.Pushed, navigator.place)
        assertFalse(navigator.barShown)

        navigator.push(support)

        assertEquals(support, navigator.sheet)
        assertEquals(Place.Sheet, navigator.place)

        navigator.back()

        assertEquals(settings, navigator.sheet)
        assertEquals(Place.Pushed, navigator.place)
    }

    /** The program guide's hand-off to Import: back from Import skips the guide. */
    @Test
    fun `a replace takes the top sheet's place`() {
        navigator.push(Route(Destination.ProgramGuide))
        navigator.replace(Route(Destination.Import))

        assertEquals(Route(Destination.Import), navigator.sheet)

        navigator.back()

        assertNull(navigator.sheet)
    }

    @Test
    fun `back from a tab goes to Today, and from Today leaves the app`() {
        navigator.select(Tab.Library)

        assertTrue(navigator.back())
        assertEquals(Tab.Today, navigator.tab)
        assertFalse(navigator.back())
    }

    /** A link, `NavigateReceiver`, a program's delete: from wherever, as if from the tabs. */
    @Test
    fun `navigate dismisses every sheet first, then goes`() {
        navigator.push(settings)
        navigator.push(support)

        navigator.navigate(Route(Destination.Progress))

        assertNull(navigator.sheet)
        assertEquals(Tab.Progress, navigator.tab)

        navigator.push(settings)
        navigator.navigate(editor("pushups"))

        assertEquals(editor("pushups"), navigator.sheet)
        navigator.back()
        assertNull(navigator.sheet)
    }

    @Test
    fun `the runner fills its slot over everything, the bar gone`() {
        navigator.push(Route(Destination.ProgramDetail))

        navigator.openRunner(bench)

        assertEquals(RunnerSlot(bench), navigator.runner)
        assertEquals(Place.Runner, navigator.place)
        assertTrue(navigator.runnerShown)
        assertFalse(navigator.barShown)
    }

    /** What the stub's `usePreventRemove` did: the runner owns its exits (#297, #302). */
    @Test
    fun `while the runner shows, every other navigation is dropped`() {
        navigator.select(Tab.Progress)
        navigator.push(settings)
        navigator.openRunner(bench)

        navigator.select(Tab.Library)
        navigator.push(support)
        navigator.replace(support)
        navigator.navigate(Route(Destination.Library))
        navigator.navigate(Route(Destination.Session, mapOf("adhoc" to "1")))
        navigator.openRunner(RunnerStart.Adhoc)

        assertTrue("back is taken, not passed on to leave the app", navigator.back())
        assertEquals(RunnerSlot(bench), navigator.runner)
        assertEquals(settings, navigator.sheet)
        assertEquals(Tab.Progress, navigator.tab)
    }

    @Test
    fun `done pops the slot, back to whatever the runner opened over`() {
        navigator.select(Tab.Library)
        navigator.push(Route(Destination.ProgramDetail))
        navigator.openRunner(bench)

        navigator.closeRunner()

        assertNull(navigator.runner)
        assertEquals(Route(Destination.ProgramDetail), navigator.sheet)
        assertEquals(Tab.Library, navigator.tab)
    }

    /** `kettle://session`, and route-check's own message for it. */
    @Test
    fun `navigating to the session route opens the runner with the start it names`() {
        navigator.push(settings)

        navigator.navigate(Route(Destination.Session, mapOf("workoutId" to "bench")))

        assertEquals(RunnerSlot(bench), navigator.runner)
        assertEquals("the runner opens over what showed, as a push", settings, navigator.sheet)

        navigator.closeRunner()
        navigator.navigate(Route(Destination.Session))

        assertEquals(RunnerSlot(null), navigator.runner)
    }

    /**
     * What the sheet animates from, in place of RN's route reports: told before a move, while the screen
     * still shows the frame it pictures, and after, with where it went.
     */
    @Test
    fun `each move is told before it lands and after, with its kind`() {
        val heard = mutableListOf<String>()
        navigator.moves =
            object : MoveListener {
                override fun willMove(move: Move) {
                    heard += "will ${move.kind} ${navigator.place}"
                }

                override fun moved(move: Move) {
                    heard += "moved ${move.from}->${move.to} ${navigator.place}"
                }
            }

        navigator.push(Route(Destination.Import))
        navigator.replace(support)
        navigator.openRunner(bench)
        navigator.select(Tab.Progress)
        navigator.closeRunner()
        navigator.back()

        assertEquals(
            listOf(
                "will Push Tab",
                "moved Tab->Sheet Sheet",
                "will Replace Sheet",
                "moved Sheet->Sheet Sheet",
                "will Push Sheet",
                "moved Sheet->Runner Runner",
                "will Back Runner",
                "moved Runner->Sheet Sheet",
                "will Back Sheet",
                "moved Sheet->Tab Tab",
            ),
            heard,
        )
    }

    /**
     * An activity made again (a configuration change the manifest doesn't take in place, or the process
     * brought back) starts a new navigator; the stack it saved puts the user back where they were, not
     * on Today.
     */
    @Test
    fun `a saved back stack restores the tab and every sheet over it`() {
        navigator.select(Tab.Library)
        navigator.push(editor("pushups"))
        navigator.push(settings)

        val restored = Navigator().apply { restore(navigator.saved()) }

        assertEquals(Tab.Library, restored.tab)
        assertEquals(settings, restored.sheet)
        assertEquals(Place.Pushed, restored.place)
        restored.back()
        assertEquals(editor("pushups"), restored.sheet)
    }

    /**
     * Each screen comes back with the id it was opened with, which its saved state is keyed by (#377), and
     * a screen opened after takes an id none of them has. A stack saved with no ids takes fresh ones.
     */
    @Test
    fun `a saved back stack restores each screen's id, and opens past them`() {
        navigator.push(editor("pushups"))
        navigator.push(settings)
        val ids = navigator.savedIds()

        val restored = Navigator().apply { restore(navigator.saved(), ids) }
        assertEquals(navigator.entries, restored.entries)

        restored.push(Route(Destination.Support))
        assertEquals(ids.max() + 1, restored.entries.last().id)

        val unkeyed = Navigator().apply { restore(navigator.saved()) }
        assertEquals(navigator.sheets, unkeyed.sheets)
        assertEquals(
            2,
            unkeyed.entries
                .map { it.id }
                .distinct()
                .size,
        )
    }

    /** The slot isn't saved: a running session is attached to again at launch, and a done one is gone. */
    @Test
    fun `the runner's slot is not saved`() {
        navigator.push(settings)
        navigator.openRunner(bench)

        val restored = Navigator().apply { restore(navigator.saved()) }

        assertNull(restored.runner)
        assertEquals(settings, restored.sheet)
    }

    /** Saved by a build whose routes differ: what still parses comes back, and nothing else. */
    @Test
    fun `a saved stack restores what still parses`() {
        navigator.restore(listOf("Library", "/nowhere", "/settings", "/exercise-editor?id=%zz"))

        assertEquals(Tab.Library, navigator.tab)
        assertEquals(settings, navigator.sheet)
        navigator.back()
        assertNull(navigator.sheet)

        navigator.restore(listOf("NoSuchTab"))
        assertEquals(Tab.Today, navigator.tab)
    }

    @Test
    fun `opening a tab's route goes to the tab rather than stacking it`() {
        navigator.push(settings)

        navigator.push(Route(Destination.Library))

        assertNull(navigator.sheet)
        assertEquals(Tab.Library, navigator.tab)
    }

    /** #411: a tab keeps the section it was sent to, a saved stack keeps it, and the bar returns to it. */
    @Test
    fun `a tab's section comes back with the tab, saved and restored too`() {
        val sessions = Route.of(Section.SESSIONS)
        navigator.navigate(sessions)
        navigator.select(Tab.Today)
        navigator.select(Tab.Progress)

        assertEquals(sessions, navigator.tabRoute(Tab.Progress))
        assertEquals(sessions, Navigator().apply { restore(navigator.saved()) }.tabRoute(Tab.Progress))
    }

    /** A stack the four-tab shell saved names its tab, which lands on the tab and section holding it now. */
    @Test
    fun `a stack saved by the four-tab shell lands on the new tabs`() {
        navigator.restore(listOf("Programs", "/settings"))
        assertEquals(Tab.Library, navigator.tab)
        assertEquals(Section.PROGRAMS, navigator.tabRoute(Tab.Library).section(Tab.Library))
        assertEquals(settings, navigator.sheet)

        // Library was Exercises alone then, and Workouts now leads its switch (#412).
        navigator.restore(listOf("Library"))
        assertEquals(Tab.Library, navigator.tab)
        assertEquals(Section.EXERCISES, navigator.tabRoute(Tab.Library).section(Tab.Library))

        navigator.restore(listOf("History"))
        assertEquals(Tab.Progress, navigator.tab)
        navigator.restore(listOf("Workouts"))
        assertEquals(Tab.Today, navigator.tab)
    }

    /** #569: a link or a share opens over the sheet showing, so back returns to it, its screen kept. */
    @Test
    fun `an arrival opens over the stack, and back returns to what it covered`() {
        navigator.push(editor("pushups"))
        val covered = navigator.entries.single()
        navigator.arrive(support)
        navigator.arrive(settings)

        assertEquals(listOf(editor("pushups"), support, settings), navigator.sheets)
        navigator.back()
        navigator.back()
        assertEquals(covered, navigator.entries.single())
    }

    @Test
    fun `an arrival on a tab, to a tab, or of the runner goes as navigate does`() {
        navigator.arrive(support)
        assertEquals(listOf(support), navigator.sheets)

        navigator.arrive(Route(Destination.Session, mapOf("workoutId" to "bench")))
        assertEquals(bench, navigator.runner?.start)
        assertEquals(listOf(support), navigator.sheets)
        navigator.closeRunner()

        navigator.arrive(Route.of(Section.SESSIONS))
        assertEquals(Tab.Progress, navigator.tab)
        assertTrue(navigator.sheets.isEmpty())
    }

    /** The runner's slot drops an arrival as it drops every move. */
    @Test
    fun `an arrival while the runner shows is dropped`() {
        navigator.push(editor("pushups"))
        navigator.openRunner(null)
        navigator.arrive(support)

        assertEquals(listOf(editor("pushups")), navigator.sheets)
    }

    /** The same opening stays, so nothing it holds is composed afresh. */
    @Test
    fun `an arrival equal to the top is no move`() {
        navigator.push(editor("pushups"))
        val shown = navigator.entries.single()
        navigator.arrive(editor("pushups"))

        assertEquals(shown, navigator.entries.single())
    }

    /** One of each destination, so arrivals can't grow the stack past the route table (#569). */
    @Test
    fun `an arrival replaces the screen of its destination, top or not`() {
        navigator.push(editor("pushups"))
        navigator.arrive(import("a"))
        navigator.arrive(import("b"))
        assertEquals(listOf(editor("pushups"), import("b")), navigator.sheets)

        navigator.arrive(settings)
        navigator.arrive(import("c"))
        navigator.arrive(settings)
        navigator.arrive(import("d"))

        assertEquals(listOf(editor("pushups"), settings, import("d")), navigator.sheets)
    }

    /** #569: an arrival that would remove unsaved changes waits for the answer, and goes only on Discard. */
    @Test
    fun `an arrival removing unsaved changes waits for discard`() {
        navigator.push(editor("pushups"))
        val dirty = navigator.entries.single()
        navigator.watchUnsaved(dirty.id) { Unsaved("Pushups") }

        navigator.arrive(Route.of(Section.SESSIONS))
        assertEquals(HeldArrival(Route.of(Section.SESSIONS), "Pushups"), navigator.confirming)
        assertEquals(listOf(dirty), navigator.entries)
        assertEquals(Tab.Today, navigator.tab)

        navigator.keepEditing()
        assertNull(navigator.confirming)
        assertEquals(listOf(dirty), navigator.entries)

        navigator.arrive(Route.of(Section.SESSIONS))
        navigator.discardAndArrive()
        assertNull(navigator.confirming)
        assertTrue(navigator.sheets.isEmpty())
        assertEquals(Tab.Progress, navigator.tab)
    }

    /** Only what the arrival removes asks: one opening over a dirty editor keeps it, so goes at once. */
    @Test
    fun `an arrival that leaves unsaved changes on the stack goes at once`() {
        navigator.push(editor("pushups"))
        navigator.watchUnsaved(navigator.entries.single().id) { Unsaved(null) }

        navigator.arrive(import("a"))

        assertNull(navigator.confirming)
        assertEquals(listOf(editor("pushups"), import("a")), navigator.sheets)
    }

    @Test
    fun `a screen with nothing unsaved any more lets an arrival go`() {
        navigator.push(editor("pushups"))
        val id = navigator.entries.single().id
        var unsaved: Unsaved? = Unsaved(null)
        navigator.watchUnsaved(id) { unsaved }
        unsaved = null

        navigator.arrive(Route.of(Section.SESSIONS))

        assertNull(navigator.confirming)
        assertEquals(Tab.Progress, navigator.tab)
    }

    /** Under the runner an arrival is dropped as before, with no question to answer later. */
    @Test
    fun `an arrival under the runner asks nothing`() {
        navigator.push(editor("pushups"))
        navigator.watchUnsaved(navigator.entries.single().id) { Unsaved(null) }
        navigator.openRunner(null)

        navigator.arrive(Route.of(Section.SESSIONS))

        assertNull(navigator.confirming)
        assertEquals(listOf(editor("pushups")), navigator.sheets)
    }

    /**
     * The runner opening over a held question (its notification tapped) drops it, as it drops any arrival:
     * left up, it floated over the runner, and its Discard did nothing.
     */
    @Test
    fun `the runner opening drops a held question`() {
        navigator.push(editor("pushups"))
        navigator.watchUnsaved(navigator.entries.single().id) { Unsaved(null) }
        navigator.arrive(Route.of(Section.SESSIONS))

        navigator.openRunner(null)

        assertNull(navigator.confirming)
        navigator.closeRunner()
        assertEquals(listOf(editor("pushups")), navigator.sheets)
        assertEquals(Tab.Today, navigator.tab)
    }

    /** A link to the very screen showing moves nothing, so it removes nothing to ask about. */
    @Test
    fun `an arrival equal to a dirty top asks nothing`() {
        navigator.push(editor("pushups"))
        val shown = navigator.entries.single()
        navigator.watchUnsaved(shown.id) { Unsaved("Pushups") }

        navigator.arrive(editor("pushups"))

        assertNull(navigator.confirming)
        assertEquals(shown, navigator.entries.single())
    }

    /** One name would leave the other editor's loss unmentioned, so two or more ask unnamed. */
    @Test
    fun `an arrival removing two dirty screens names neither`() {
        navigator.push(editor("pushups"))
        navigator.watchUnsaved(navigator.entries.last().id) { Unsaved("Pushups") }
        navigator.push(Route(Destination.WorkoutEditor))
        navigator.watchUnsaved(navigator.entries.last().id) { Unsaved("Push day") }
        navigator.push(Route(Destination.SessionEditor, mapOf("id" to "s1")))
        // Clean: it goes too, but doesn't count.
        navigator.watchUnsaved(navigator.entries.last().id) { null }

        navigator.arrive(Route.of(Section.SESSIONS))

        assertEquals(HeldArrival(Route.of(Section.SESSIONS), null), navigator.confirming)
    }

    @Test
    fun `an arrival removing one dirty screen among clean ones names it`() {
        navigator.push(editor("pushups"))
        navigator.watchUnsaved(navigator.entries.last().id) { null }
        navigator.push(Route(Destination.WorkoutEditor))
        navigator.watchUnsaved(navigator.entries.last().id) { Unsaved("Push day") }
        navigator.push(support)

        navigator.arrive(Route.of(Section.SESSIONS))

        assertEquals("Push day", navigator.confirming?.name)
    }

    /**
     * The question and the move can't disagree: over every stack and arrival here, an arrival over screens
     * all unsaved asks exactly when the same arrival over clean ones removes something.
     */
    @Test
    fun `an arrival asks exactly when it removes something`() {
        val stacks =
            listOf(
                emptyList(),
                listOf(editor("pushups")),
                listOf(editor("pushups"), support),
                listOf(editor("pushups"), import("a")),
                listOf(support, settings),
                listOf(settings, editor("pushups")),
                listOf(editor("pushups"), Route(Destination.WorkoutEditor), import("a")),
            )
        val arrivals =
            listOf(
                Route.of(Section.SESSIONS),
                Route(Destination.Today),
                editor("pushups"),
                editor("squats"),
                import("b"),
                support,
                settings,
                Route(Destination.Session, mapOf("workoutId" to "bench")),
            )
        for (stack in stacks) {
            for (route in arrivals) {
                val clean = Navigator().apply { stack.forEach(::push) }
                val before = clean.entries
                clean.arrive(route)
                val removed = before - clean.entries.toSet()

                val dirty = Navigator().apply { stack.forEach(::push) }
                dirty.entries.forEach { entry -> dirty.watchUnsaved(entry.id) { Unsaved(null) } }
                dirty.arrive(route)

                assertEquals("$stack + $route", removed.isNotEmpty(), dirty.confirming != null)
            }
        }
    }

    /** The editor closed itself under the question (its Save landed): nothing is lost, so the link goes. */
    @Test
    fun `a held question whose editor closes lets the arrival go`() {
        navigator.push(editor("pushups"))
        val dirty = navigator.entries.single()
        navigator.watchUnsaved(dirty.id) { Unsaved("Pushups") }
        navigator.arrive(Route.of(Section.SESSIONS))

        navigator.close(dirty.id)

        assertNull(navigator.confirming)
        assertEquals(Tab.Progress, navigator.tab)
    }

    @Test
    fun `a held question whose buried editor closes lets the arrival go`() {
        navigator.push(editor("pushups"))
        val dirty = navigator.entries.single()
        navigator.watchUnsaved(dirty.id) { Unsaved("Pushups") }
        navigator.arrive(import("a"))
        navigator.arrive(editor("squats"))
        assertTrue(navigator.confirming != null)

        navigator.close(dirty.id)

        assertNull(navigator.confirming)
        assertEquals(listOf(import("a"), editor("squats")), navigator.sheets)
    }

    /** An editor's Save landing while a share covers it closes the editor, not the share (#569). */
    @Test
    fun `close takes its own screen off the stack, wherever it is`() {
        navigator.push(editor("pushups"))
        val editor = navigator.entries.single()
        navigator.arrive(import("a"))
        val share = navigator.entries.last()

        navigator.close(editor.id)

        assertEquals(listOf(share), navigator.entries)
        assertEquals(Place.Sheet, navigator.place)
    }

    @Test
    fun `close on top is back, and on a screen already gone is nothing`() {
        navigator.push(editor("pushups"))
        val editor = navigator.entries.single()

        navigator.close(editor.id)
        assertTrue(navigator.sheets.isEmpty())

        navigator.push(support)
        navigator.close(editor.id)
        assertEquals(listOf(support), navigator.sheets)
    }

    @Test
    fun `under the runner, close of the top is dropped and of a buried screen goes`() {
        navigator.push(editor("pushups"))
        val editor = navigator.entries.single()
        navigator.push(support)
        val top = navigator.entries.last()
        navigator.openRunner(null)

        navigator.close(top.id)
        assertEquals(listOf(editor("pushups"), support), navigator.sheets)

        navigator.close(editor.id)
        assertEquals(listOf(support), navigator.sheets)
        assertTrue(navigator.runnerShown)
    }

    /** A program deleted under a share takes its Program detail with it, and never the share on top. */
    @Test
    fun `closeBuried takes the matching screens under the top, never the top`() {
        navigator.push(editor("pushups"))
        navigator.push(support)
        navigator.arrive(import("a"))

        navigator.closeBuried { it.destination != Destination.Support }

        assertEquals(listOf(support, import("a")), navigator.sheets)
        assertEquals(Place.Sheet, navigator.place)
    }

    /** "Open it" on a name nothing on the stack has open pushes, as it always did (#609). */
    @Test
    fun `openOrReturnTo pushes a route the stack doesn't hold`() {
        navigator.push(editor("pushups"))
        navigator.watchUnsaved(navigator.entries.single().id) { Unsaved("Pushups") }

        navigator.openOrReturnTo(editor("squats"))

        assertNull(navigator.confirming)
        assertEquals(listOf(editor("pushups"), editor("squats")), navigator.sheets)
    }

    /**
     * #569: "Open it" to an item already open under the top goes back down to that opening, in one back,
     * rather than pushing a second editor of it whose Save would overwrite the first's.
     */
    @Test
    fun `openOrReturnTo goes back down to the opening it already has, in one back`() {
        navigator.push(editor("pushups"))
        val first = navigator.entries.single()
        navigator.push(support)
        navigator.push(editor("squats"))
        val kinds = mutableListOf<MoveKind>()
        navigator.moves =
            object : MoveListener {
                override fun willMove(move: Move) = Unit

                override fun moved(move: Move) {
                    kinds += move.kind
                }
            }

        navigator.openOrReturnTo(editor("pushups"))

        assertEquals(listOf(first), navigator.entries)
        assertEquals(listOf(MoveKind.Back), kinds)
    }

    @Test
    fun `openOrReturnTo the top is no move`() {
        navigator.push(editor("pushups"))
        val top = navigator.entries.single()

        navigator.openOrReturnTo(editor("pushups"))

        assertEquals(listOf(top), navigator.entries)
    }

    /** What the return would close with unsaved changes asks first, the screen it was tapped on included. */
    @Test
    fun `openOrReturnTo over unsaved changes waits for discard`() {
        navigator.push(editor("pushups"))
        val first = navigator.entries.single()
        navigator.watchUnsaved(first.id) { Unsaved("Squats") }
        navigator.push(editor("squats"))
        navigator.watchUnsaved(navigator.entries.last().id) { Unsaved("Squats") }

        navigator.openOrReturnTo(editor("pushups"))
        assertEquals(
            HeldArrival(editor("pushups"), "Squats", returnTo = listOf(editor("pushups"))),
            navigator.confirming,
        )
        assertEquals(listOf(editor("pushups"), editor("squats")), navigator.sheets)

        navigator.keepEditing()
        assertEquals(listOf(editor("pushups"), editor("squats")), navigator.sheets)

        navigator.openOrReturnTo(editor("pushups"))
        navigator.discardAndArrive()
        assertNull(navigator.confirming)
        assertEquals(listOf(first), navigator.entries)
    }

    /**
     * Exercise detail with its editor over it, twice (#569): "Open it" back to the first exercise lands on
     * its editor, the higher of its two screens, so its draft stays and only the second's screens go,
     * asked about by the second's name.
     */
    @Test
    fun `openOrReturnTo lands on the item's editor over its detail, for an exercise`() {
        returnsToEditorOverDetail(
            detail = { Route(Destination.ExerciseDetail, mapOf("id" to it)) },
            editor = { Route(Destination.ExerciseEditor, mapOf("id" to it)) },
        )
    }

    @Test
    fun `openOrReturnTo lands on the item's editor over its detail, for a program`() {
        returnsToEditorOverDetail(
            detail = { Route(Destination.ProgramDetail, mapOf("programId" to it)) },
            editor = { Route(Destination.ProgramEditor, mapOf("id" to it)) },
        )
    }

    private fun returnsToEditorOverDetail(
        detail: (String) -> Route,
        editor: (String) -> Route,
    ) {
        navigator.push(detail("a"))
        navigator.push(editor("a"))
        val kept = navigator.entries
        navigator.watchUnsaved(kept.last().id) { Unsaved("A") }
        navigator.push(detail("b"))
        navigator.push(editor("b"))
        navigator.watchUnsaved(navigator.entries.last().id) { Unsaved("B") }

        navigator.openOrReturnTo(detail("a"), editor = editor("a"))
        assertEquals("B", navigator.confirming?.name)
        navigator.discardAndArrive()

        assertEquals(kept, navigator.entries)
    }

    /** With only the detail open, the return lands on the detail. */
    @Test
    fun `openOrReturnTo lands on the detail when the item's editor isn't open`() {
        val detail = Route(Destination.ExerciseDetail, mapOf("id" to "a"))
        navigator.push(detail)
        val kept = navigator.entries
        navigator.push(editor("b"))

        navigator.openOrReturnTo(detail, editor = editor("a"))

        assertEquals(kept, navigator.entries)
    }

    /** The screens over the target saved and closed under the question: nothing is lost, so the return goes. */
    @Test
    fun `a held return whose dirty screen closes goes as asked`() {
        navigator.push(editor("pushups"))
        val first = navigator.entries.single()
        navigator.push(support)
        navigator.push(editor("squats"))
        val dirty = navigator.entries.last()
        navigator.watchUnsaved(dirty.id) { Unsaved("Squats") }
        navigator.openOrReturnTo(editor("pushups"))

        navigator.close(dirty.id)

        assertNull(navigator.confirming)
        assertEquals(listOf(first), navigator.entries)
    }

    private fun import(token: String) = Route(Destination.Import, mapOf("shared" to token))
}
