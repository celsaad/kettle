package com.casco.kettle.shell.export

import androidx.compose.runtime.staticCompositionLocalOf
import com.casco.kettle.domain.Session

/**
 * Export, through the platform's share sheet: Settings', History's and Library's (#237, #238). The files
 * go as they are, the library and a session as the files themselves and the whole log as one archive,
 * so an export and a backup can't disagree.
 *
 * Each answers null where the sheet opened, or the reason it didn't, for the screen to say: a share
 * that does nothing on the one row whose job it is reads as broken.
 */
interface FileShare {
    fun library(): String?

    /** Session [id]'s file, refusing an id that would reach outside the log. */
    fun session(id: String): String?

    /** [sessions] as one archive, since a share hands over one file. */
    suspend fun history(sessions: List<Session>): String?

    /** Logs why a share didn't open, from a screen with nowhere to say so; nothing for null. */
    fun logRefused(reason: String?)
}

/** The app's [FileShare], or null outside one, as in a preview. */
val LocalFileShare = staticCompositionLocalOf<FileShare?> { null }
