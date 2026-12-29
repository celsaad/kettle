package com.casco.kettle.shell.runner

import androidx.compose.runtime.staticCompositionLocalOf
import com.casco.kettle.domain.Reslot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * The session the runner is running and still writing, as the other screens need it: History keeps it out
 * of what can be deleted, and the program editor leaves its file to the runner (#461). The app passes its
 * runner in ([LocalRunningSession]).
 */
interface RunningSession {
    /** Its id now, or null when none runs. */
    val id: String?

    /** [id] as it changes. */
    val ids: Flow<String?>

    /** Moves it, or the one the count-in is about to start, as a program's saved edit moved its slot. */
    fun reslot(change: Reslot)

    /** No session, and none to come: a screen outside the app. */
    object None : RunningSession {
        override val id: String? = null
        override val ids: Flow<String?> = flowOf(null)

        override fun reslot(change: Reslot) = Unit
    }
}

/** The app's [RunningSession]. */
val LocalRunningSession = staticCompositionLocalOf<RunningSession> { RunningSession.None }
