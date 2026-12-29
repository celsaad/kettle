package com.casco.kettle.shell.runner

import androidx.compose.runtime.staticCompositionLocalOf
import com.casco.kettle.domain.Reslot
import kotlinx.coroutines.flow.Flow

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

    /** Has it read the idle limit again, once Settings has written a new one. */
    fun idleEndChanged()
}

/**
 * The app's [RunningSession]. Unprovided it throws rather than reading as no session: History would offer to
 * delete the session being written, and the program editor would write its file itself.
 */
val LocalRunningSession = staticCompositionLocalOf<RunningSession> { error("No RunningSession: the shell provides it") }
