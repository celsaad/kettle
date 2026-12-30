package com.casco.kettle.shell.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.casco.kettle.domain.RunnerStart

/**
 * The shell's back stack (#309): which tab shows, the sheets and pushed screens stacked over it, and the
 * runner's slot over everything. Compose state, so the bar, the tabs, the sheet and the runner each follow it.
 *
 * While the runner's slot is filled, every navigation but [closeRunner] is dropped, back included: the
 * runner owns its exits and the questions they ask (#297), which is what RN's stub enforced with
 * `usePreventRemove` until #309.
 *
 * [onReselect] hears a tap on the tab already showing, which a tab's screen answers by scrolling to its
 * top.
 */
@Suppress("TooManyFunctions") // A function per kind of move, each through the private `go` that holds the slot's rule.
class Navigator(
    private val onReselect: (Tab) -> Unit = {},
) {
    var tab by mutableStateOf(Tab.Today)
        private set

    /** Each tab's route as last navigated to, which carries its section (#411); a tab not yet is bare. */
    var tabRoutes by mutableStateOf(emptyMap<Tab, Route>())
        private set

    companion object {
        /**
         * The current activity's navigator, which it clears as it goes: the debug and benchmark builds'
         * `NavigateReceiver` steers it, since a broadcast has no activity of its own to ask.
         */
        var current: Navigator? = null
    }

    /**
     * The stack over the tabs, bottom first, each screen with the id it was opened with, which the shell
     * keys its composition by: read anywhere, moved only through this navigator's moves.
     */
    var entries by mutableStateOf(emptyList<StackEntry>())
        private set

    /** The id the next screen opened takes: none is ever used twice by one navigator. */
    private var nextId = 0L

    /** The sheet stack's routes, bottom first: its sheets and pushed screens. */
    val sheets: List<Route> get() = entries.map { it.route }

    /** The top of the stack, a sheet or a pushed screen; null on a tab. */
    val sheet: Route? get() = entries.lastOrNull()?.route

    /** The runner, over everything while it shows; null when it doesn't. */
    var runner by mutableStateOf<RunnerSlot?>(null)
        private set

    /** Whether the runner shows, in its own colours whatever the scheme (`RunnerColors`). */
    val runnerShown: Boolean get() = runner != null

    /** The bar shows on a tab, with nothing over it. */
    val barShown: Boolean get() = entries.isEmpty() && runner == null

    /** Hears every move, before and after: the shell animates from it (`ShellMotion`). */
    var moves: MoveListener? = null

    /** Where the shell is: which of the tabs, the sheet and the runner shows. */
    val place: Place get() = placeOf(entries, runner)

    /**
     * A tap on the bar or the rail. Over pushed screens, which only the rail can be tapped over (the bar is
     * covered), it closes them and shows [tab] as it was left, the tab they were pushed from included (#659):
     * the tab's own screen, with the section or filter it had, as a tab's root is everywhere else. Through
     * [arrive], so a stack holding unsaved changes asks first; the rail is inert under every editor today,
     * but the draft shouldn't rest on that alone.
     */
    fun select(tab: Tab) {
        when {
            runnerShown -> Unit
            entries.isNotEmpty() -> arrive(tabRoute(tab))
            tab == this.tab -> onReselect(tab)
            else -> go(MoveKind.Navigate, tab = tab)
        }
    }

    /** Opens [route] over what shows: a sheet or a pushed screen stacks, and a tab's route goes to that tab. */
    fun push(route: Route) = stacking(route) { go(MoveKind.Push, entries = entries + StackEntry(nextId++, route)) }

    /** Opens [route] in the top sheet's place, so back skips the sheet it replaced. */
    fun replace(route: Route) =
        stacking(route) { go(MoveKind.Replace, entries = entries.dropLast(1) + StackEntry(nextId++, route)) }

    /**
     * Goes to [route] from the tabs, whatever is over them: `NavigateReceiver`, a delete, a tab's section,
     * and a link to a tab ([arrive]). The runner's route is the exception, opening over what shows as
     * [openRunner] does.
     */
    fun navigate(route: Route) {
        if (route.destination.presentation == Presentation.Runner) return openRunner(route.runnerStart)
        val to = Tab.of(route.destination)
        go(
            MoveKind.Navigate,
            tab = to ?: tab,
            entries = if (route.stacked) listOf(StackEntry(nextId++, route)) else emptyList(),
            tabRoutes = if (to != null) tabRoutes + (to to route) else tabRoutes,
        )
    }

    /**
     * What each stacked screen that can hold changes not yet saved answers, by its opening's id (#569),
     * as it registers ([UnsavedChanges]): what [arrive] and [back] ask before they remove one. Asked when the
     * move is made rather than told on each change, so a keystroke the screen hasn't recomposed for yet counts.
     * Not state, and a screen that leaves the stack takes its own off.
     */
    private val unsaved = HashMap<Long, () -> Unsaved?>()

    /** A move waiting on the user, since it would remove a screen with [unsaved] changes; null for none. */
    var confirming by mutableStateOf<HeldMove?>(null)
        private set

    /** The screen opened as [id] answers [check]: what it holds unsaved now, or null for nothing. */
    fun watchUnsaved(
        id: Long,
        check: () -> Unsaved?,
    ) {
        unsaved[id] = check
    }

    /** The screen opened as [id] has gone, or holds nothing that could go unsaved. */
    fun unwatchUnsaved(id: Long) {
        unsaved.remove(id)
    }

    /**
     * Opens [route] as it arrives from outside the app, a `kettle://` link or a share (#569): over the sheet
     * or pushed screen showing, so back returns to it with what was typed there still in it, where
     * [navigate] would throw the stack away. A tab's route still goes to its tab, since no tab shows over a
     * sheet, and the runner's opens over everything, as through [navigate]. On a tab it is [navigate]'s
     * fade, as a link and a share have always come in.
     *
     * Arrivals keep one screen of each destination on the stack: one equal to the top is no move, and any
     * other of the route's destination leaves as the route opens on top, in the top's place when it was
     * the top. So shares never stack Imports, links can't grow the stack past the route table, and back
     * never walks through look-alikes. A share likewise takes the place of an Import showing a library
     * pasted by hand.
     *
     * When the arrival would remove a screen with [unsaved] changes, a tab's route clearing the stack or a
     * route naming an open editor's own destination, it waits in [confirming] instead, for [discard]
     * or [keepEditing]. A share opens Import, which holds nothing a check answers for, so in practice only
     * a link asks.
     */
    fun arrive(route: Route) = ask(route, returnTo = null)

    /**
     * "Open it" on a taken name (#609): back down to the item when a screen of it is already on the stack,
     * else [push] [route]. Pushed again, a second editor of one item would sit over the first, and the two
     * Saves would overwrite each other, each writing the whole item (#569). The screens above it go in one
     * back, with its motion.
     *
     * A screen of the item is [route] or its [editor], when [route] is a detail page the item's editor
     * opens from: Exercise detail and Program detail, each with its editor over it. The topmost of them is
     * where it lands, so the editor above its detail keeps its draft, rather than going with what's
     * over the detail.
     *
     * Those screens ask as an [arrive] does when one holds unsaved changes, the one the action was tapped on
     * included: that one always does, its Save having just been refused, and a push would have kept it
     * under, so nothing on the screen says this tap throws the draft away.
     *
     * Known, and only in theory: a held return whose screen of the item leaves the stack while the confirm
     * is up becomes a push of [route] once answered. The confirm is modal, so nothing the user does can
     * close that screen under it.
     */
    fun openOrReturnTo(
        route: Route,
        editor: Route? = null,
    ) = ask(route, returnTo = listOfNotNull(route, editor))

    /** [route]'s move, an arrival, or with [returnTo] the screens of an item [openOrReturnTo] goes back to. */
    private fun ask(
        route: Route,
        returnTo: List<Route>?,
    ) {
        val question = questionFor(route, returnTo)
        confirming = question
        if (question == null) goNow(route, returnTo)
    }

    private fun goNow(
        route: Route,
        returnTo: List<Route>?,
    ) = if (returnTo != null) returnNow(route, returnTo) else arriveNow(route)

    /** The held move goes ahead, and the unsaved changes it removes go with their screens. */
    fun discard() {
        val held = confirming ?: return
        confirming = null
        when (held) {
            is HeldArrival -> goNow(held.route, held.returnTo)
            is HeldBack -> backNow()
        }
    }

    /** The held move is dropped, and the screens with unsaved changes stay as they were. */
    fun keepEditing() {
        confirming = null
    }

    /**
     * What [route]'s arrival has to ask first, or null when it removes nothing unsaved. The name is the
     * one screen's that would lose something; with two or more, none, since one name would leave the
     * other unmentioned. Nothing under the runner, which drops the arrival anyway.
     */
    private fun questionFor(
        route: Route,
        returnTo: List<Route>?,
    ): HeldArrival? {
        if (runnerShown) return null
        val kept = (if (returnTo != null) keptByReturn(returnTo) else keptBy(route)).toSet()
        val losing = entries.filter { it !in kept }.mapNotNull { unsaved[it.id]?.invoke() }
        return when (losing.size) {
            0 -> null
            1 -> HeldArrival(route, losing.single().name, returnTo)
            else -> HeldArrival(route, null, returnTo)
        }
    }

    /**
     * A held question again after the stack changed under it (#569): an editor that closed itself, its
     * Save landing, has nothing left to lose, and the arrival goes as asked; one still losing something
     * is asked about as it is now.
     *
     * A held back is only ever about the top it was asked for. That one gone, by its own Save, there is
     * nothing left to leave, and going on would close what was under it; covered, by a link or the runner,
     * it stays, as Keep editing would have it.
     */
    private fun reconsider() {
        when (val held = confirming ?: return) {
            is HeldBack -> {
                if (runnerShown || entries.lastOrNull() != held.entry) confirming = null
            }

            is HeldArrival -> {
                val now = questionFor(held.route, held.returnTo)
                confirming = now
                if (now == null) goNow(held.route, held.returnTo)
            }
        }
    }

    /**
     * What [arriveNow] keeps of the stack for [route], under any screen it opens: one rule for the move and
     * for [questionFor], so no arrival can remove a screen it didn't ask about. A tab's route keeps nothing,
     * as [navigate] clears the stack; the runner's keeps everything, opening over it.
     */
    private fun keptBy(route: Route): List<StackEntry> =
        when {
            entries.isEmpty() || route.destination.presentation == Presentation.Runner -> entries
            !route.stacked -> emptyList()
            route == sheet -> entries
            else -> entries.filter { it.route.destination != route.destination }
        }

    /**
     * What [returnNow] keeps: the stack up to the topmost screen of the item, any of [returnTo], or all of
     * it when there is none, which [push] keeps. Its own rule beside [keptBy]'s, so [questionFor] asks
     * about what goes.
     */
    private fun keptByReturn(returnTo: List<Route>): List<StackEntry> {
        val at = entries.indexOfLast { it.route in returnTo }
        return if (at < 0) entries else entries.take(at + 1)
    }

    private fun returnNow(
        route: Route,
        returnTo: List<Route>,
    ) {
        val kept = keptByReturn(returnTo)
        when {
            kept.size < entries.size -> go(MoveKind.Back, entries = kept)
            kept.lastOrNull()?.route !in returnTo -> push(route)
        }
    }

    private fun arriveNow(route: Route) {
        if (entries.isEmpty()) return navigate(route)
        stacking(route) {
            if (route == sheet) return@stacking
            val kind = if (sheet?.destination == route.destination) MoveKind.Replace else MoveKind.Push
            go(kind, entries = keptBy(route) + StackEntry(nextId++, route))
        }
    }

    /**
     * Closes the screen opened as [id], wherever it is on the stack (#569): an editor's Save or Delete that
     * lands while a share covers it closes the editor, not the share. When it's on top that is [back]'s
     * move, with its motion and the runner's rule, but never its question: a landed Save's draft still
     * differs from what the editor opened with, and there is nothing left in it to lose. Under the top it
     * goes without a move, even under the runner: nothing that shows changes, and the slot's rule is about
     * what shows. Nothing when it has already gone.
     */
    fun close(id: Long) {
        val entry = entries.firstOrNull { it.id == id } ?: return
        if (entry == entries.last()) backNow() else bury(listOf(entry))
    }

    /**
     * Closes every screen under the top whose route [matches], as [close] closes a buried one: a program
     * deleted under a share takes its Program detail with it, which would otherwise open on a gone id.
     */
    fun closeBuried(matches: (Route) -> Boolean) = bury(entries.dropLast(1).filter { matches(it.route) })

    /**
     * Takes [gone] off the stack without a move. The motion still hears it: a predictive back can be
     * uncovering one of them, and would go on peeling the top off a screen that's no longer there. So does
     * a held question, which can have been about one of them ([reconsider]).
     */
    private fun bury(gone: List<StackEntry>) {
        if (gone.isEmpty()) return
        val before = entries
        entries = entries - gone.toSet()
        moves?.buried(before)
        reconsider()
    }

    /** [move] for a stacked [route], which a sheet or a pushed screen is; any other goes as [navigate] takes it. */
    private inline fun stacking(
        route: Route,
        move: () -> Unit,
    ) = if (route.stacked) move() else navigate(route)

    /**
     * Back: the top sheet, else Today. False when there is nowhere left, and the app should leave.
     *
     * Every way the user leaves a screen comes through here (the ×, the system's back and its gesture, a
     * grabber drag), so a top holding [unsaved] changes asks here (#766), once for them all: the back waits
     * in [confirming], as an arrival does. It counts as taken, so the app doesn't leave.
     */
    fun back(): Boolean {
        when {
            runnerShown -> Unit
            entries.isNotEmpty() -> backOff(entries.last())
            tab != Tab.Today -> go(MoveKind.Back, tab = Tab.Today)
            else -> return false
        }
        return true
    }

    private fun backOff(top: StackEntry) {
        val losing = unsaved[top.id]?.invoke()
        if (losing == null) backNow() else confirming = HeldBack(top, losing.name)
    }

    /** The top of the stack closes, whatever it holds: [back] once nothing is asked, or the answer was Discard. */
    private fun backNow() = go(MoveKind.Back, entries = entries.dropLast(1))

    /**
     * The one way into the runner (#297): over whatever shows, with [start], or none for the resolver's
     * fallback. Dropped while the runner already shows; attaching to a running session is the runner
     * screen's, whatever start it was opened with.
     */
    fun openRunner(start: RunnerStart?) {
        go(MoveKind.Push, runner = RunnerSlot(start))
    }

    /** The runner is done, or left before it ran: the slot pops, back to what it opened over. */
    fun closeRunner() {
        if (!runnerShown) return
        go(MoveKind.Back, runner = null)
    }

    /**
     * The back stack as text an activity can save: the tab's route, section and all, then each sheet's
     * path. The runner's slot isn't in it: a running session is attached to again at launch
     * (`MainActivity`), and a finished one has nothing to come back to.
     */
    fun saved(): List<String> = listOf(tabRoute(tab).path) + entries.map { it.route.path }

    /**
     * Puts back a stack [saved] wrote, as a navigate, so the sheet hears it: what no longer parses (a
     * route since renamed) is left out, and a tab that doesn't is Today. The four-tab shell saved a tab's
     * name instead of its path (#411); one of those lands where its screen now is.
     *
     * Each screen takes back the id [ids] saved for it, so state saved under it finds its screen again;
     * one with none (a stack saved before ids were) takes a new one. Ids opened later start past them all.
     */
    fun restore(
        saved: List<String>,
        ids: LongArray? = null,
    ) {
        val first = saved.firstOrNull()
        val tabRoute = (LEGACY_TABS[first] ?: first)?.let(Route::parse)?.takeIf { Tab.of(it.destination) != null }
        val to = tabRoute?.let { Tab.of(it.destination) } ?: Tab.Today
        val paths = saved.drop(1)
        nextId = maxOf(nextId, (ids?.maxOrNull() ?: -1) + 1)
        val restored =
            paths.mapIndexedNotNull { i, path ->
                Route.parse(path)?.takeIf { it.stacked }?.let { StackEntry(ids?.getOrNull(i) ?: nextId++, it) }
            }
        go(
            MoveKind.Navigate,
            tab = to,
            entries = restored,
            tabRoutes = if (tabRoute != null) tabRoutes + (to to tabRoute) else tabRoutes,
        )
    }

    private fun go(
        kind: MoveKind,
        tab: Tab = this.tab,
        entries: List<StackEntry> = this.entries,
        runner: RunnerSlot? = this.runner,
        tabRoutes: Map<Tab, Route> = this.tabRoutes,
    ) {
        // The slot's rule, in one place: while it's filled, the only move is the one that empties it.
        if (this.runner != null && runner != null) return
        val move = Move(place, placeOf(entries, runner), kind)
        moves?.willMove(move)
        this.tab = tab
        this.tabRoutes = tabRoutes
        this.entries = entries
        this.runner = runner
        moves?.moved(move)
        // Any move can have taken away what a held question was about. The runner opening drops it, as the
        // runner drops every arrival: there [questionFor] asks nothing, and the move it lets go is dropped.
        // Left up, the question floated over the runner, and its Discard did nothing.
        reconsider()
    }
}

/** The route [tab] shows: its section, once one has been picked or linked to. */
fun Navigator.tabRoute(tab: Tab): Route = tabRoutes[tab] ?: Route(tab.destination)

/** Each stacked screen's id, in [Navigator.saved]'s order: a screen's saved state is keyed by it (#377). */
fun Navigator.savedIds(): LongArray = entries.map { it.id }.toLongArray()

/**
 * The tab names the four-tab shell saved, as the paths that now lead where each went (#411). Library was
 * Exercises alone then, so it names that section: a bare `/library` opens on Workouts since #412.
 */
private val LEGACY_TABS =
    mapOf(
        "Workouts" to "/",
        "Library" to "/library?section=exercises",
        "History" to "/history",
        "Programs" to "/programs",
    )

/**
 * Where a back stack of [entries] under the runner's [runner] slot is: the runner covers everything, and
 * otherwise the top of the stack says whether a sheet or a pushed screen shows.
 */
private fun placeOf(
    entries: List<StackEntry>,
    runner: RunnerSlot?,
): Place {
    val top = entries.lastOrNull()?.route
    return when {
        runner != null -> Place.Runner
        top == null -> Place.Tab
        top.pushed -> Place.Pushed
        else -> Place.Sheet
    }
}

/**
 * One screen on the stack: its [route], and an [id] no other opening shares (#377). The shell keys a
 * screen's composition by it, so a route opened again, even while its last opening is still leaving,
 * is a new screen with nothing remembered from the last.
 */
data class StackEntry(
    val id: Long,
    val route: Route,
)

/** What a screen holds unsaved ([Navigator.watchUnsaved]): the [name] its confirm asks about, if it has one. */
data class Unsaved(
    val name: String?,
)

/**
 * A move held for the user's answer ([Navigator.confirming]), with the [name] of the screen it would
 * remove with unsaved changes, the user's own words, or null for one with none yet.
 */
sealed interface HeldMove {
    val name: String?
}

/** A back off [entry], the top when it was asked for. */
data class HeldBack(
    val entry: StackEntry,
    override val name: String?,
) : HeldMove

/**
 * An arrival at [route], over unsaved changes it would remove: one screen's, or [name]less for several.
 * [returnTo] when it is [Navigator.openOrReturnTo]'s: the item's screens it goes back down to, rather
 * than arriving at the route; null for an arrival.
 */
data class HeldArrival(
    val route: Route,
    override val name: String?,
    val returnTo: List<Route>? = null,
) : HeldMove

/** What the runner's slot holds: the start it was opened with, null for none. */
data class RunnerSlot(
    val start: RunnerStart?,
)

/** How a move was asked for, which decides how the sheet animates it (`transitionBetween`). */
enum class MoveKind {
    /** Something opened over what showed: a sheet, a pushed screen, or the runner. */
    Push,

    /** Back, or the runner's slot popping. */
    Back,

    /** A sheet in the top one's place. */
    Replace,

    /** From the tabs, as a tap on the bar, a link or a delete goes. */
    Navigate,
}

/** One move between [Place]s, as [MoveListener] hears it. */
data class Move(
    val from: Place,
    val to: Place,
    val kind: MoveKind,
)

/** The sheet's ears on the [Navigator]. */
interface MoveListener {
    /** Before [move] lands: the navigator still holds where it starts, so this is when to read what shows. */
    fun willMove(move: Move)

    /** After [move] landed in the navigator's state, before anything has drawn it. */
    fun moved(move: Move)

    /**
     * After screens under the top went without a move ([Navigator.close], [Navigator.closeBuried]), from
     * the stack [before]: the top is the same, though a layer drawn under it can have gone.
     */
    fun buried(before: List<StackEntry>) = Unit
}

/** The current activity's [Navigator], for every screen that opens, closes or starts something. */
val LocalNavigator = staticCompositionLocalOf<Navigator> { error("No Navigator: the shell provides one") }
