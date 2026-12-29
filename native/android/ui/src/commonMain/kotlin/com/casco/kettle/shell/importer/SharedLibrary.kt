package com.casco.kettle.shell.importer

import androidx.compose.runtime.snapshotFlow
import com.casco.kettle.shell.nav.Destination
import com.casco.kettle.shell.nav.Navigator
import com.casco.kettle.shell.nav.Route
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.uuid.Uuid

/**
 * A library another app handed Kettle (#514): YAML shared as text, as it leaves a chat where an assistant
 * wrote it, or a file opened from Files or a download. Either lands in Import's preview, and nothing is
 * written until Import is tapped there, as with a paste or a picked file.
 */
sealed interface SharedLibrary {
    data class Text(
        val text: String,
    ) : SharedLibrary

    /** A file by the platform's own URI for it, which the app reads (`AppServices.readShared`). */
    data class File(
        val uri: String,
    ) : SharedLibrary
}

/**
 * Where a shared library waits between the activity that received it and the Import screen it opens:
 * a route's params are strings saved with the back stack, no place for a whole library. One slot, under
 * a token the route carries, so each share is a route of its own (one equal to the Import showing would
 * be no move at all) and a `kettle://import?shared=…` link can't claim what it didn't bring. Lost with
 * the process, when Import opens with its sources as usual. Main thread only.
 */
class SharedLibraryInbox {
    private var waiting: Pair<String, SharedLibrary>? = null

    /**
     * A share waiting behind a session ([SharedOpener]): its token, and the sheet the session opened over.
     * Here rather than in the activity, so an activity made again mid-session still opens it.
     */
    var held: Held? = null

    /** A held share's [token], and the sheet that was under the runner when it arrived, if any. */
    data class Held(
        val token: String,
        val beneath: Route?,
    )

    /**
     * Holds [shared], replacing any earlier, and returns the token its route carries. A share held before
     * it is let go with the library it named: its token would open an empty Import.
     */
    fun put(shared: SharedLibrary): String =
        Uuid.random().toString().also {
            waiting = it to shared
            held = null
        }

    /** The library under [token], once; null for any other token. */
    fun take(token: String?): SharedLibrary? {
        val held = waiting?.takeIf { it.first == token } ?: return null
        waiting = null
        return held.second
    }

    companion object {
        /** The process's: the activity that receives a share and the screen that opens it are both in it. */
        val process = SharedLibraryInbox()
    }
}

/**
 * Opens what another app shared in Import (#514), over whatever sheet shows ([Navigator.arrive]), so an
 * editor it lands on keeps its draft for back (#569). Or holds it behind a running session, whose slot
 * drops every other move, and opens it once the session ends: a share is the user's data, and dropping it
 * as a `kettle://` link is dropped would lose it without a word. Over the sheet the session was started
 * from, so back returns to it; but not while a sheet opened since covers it, such as the session editor
 * straight after Done, which the share would otherwise bury.
 */
class SharedOpener(
    private val navigator: Navigator,
    private val inbox: SharedLibraryInbox = SharedLibraryInbox.process,
) {
    fun open(shared: SharedLibrary) {
        val token = inbox.put(shared)
        if (navigator.runnerShown) {
            inbox.held = SharedLibraryInbox.Held(token, navigator.sheet)
        } else {
            navigator.arrive(route(token))
        }
    }

    /** Opens a held share as soon as the screen is back where the session left it, while [scope] lives. */
    fun watch(scope: CoroutineScope) {
        scope.launch { snapshotFlow { navigator.runnerShown to navigator.sheet }.collect { openHeld() } }
    }

    /**
     * A share held until now opens, once the runner has closed and the screen is back on the sheet it
     * started from, or that sheet has left the stack altogether, when it opens over whatever is there.
     */
    fun openHeld() {
        val held = inbox.held ?: return
        // Or once the sheet it was held over has gone from the stack altogether (#569): after a relaunch
        // with no saved stack, or a link over the editor, it would otherwise wait for that sheet for good.
        val gone = held.beneath != null && held.beneath !in navigator.sheets
        if (navigator.runnerShown || (navigator.sheet != held.beneath && !gone)) return
        inbox.held = null
        navigator.arrive(route(held.token))
    }

    private fun route(token: String) = Route(Destination.Import, mapOf(IMPORT_SHARED_PARAM to token))
}
