package com.casco.kettle.ios

import com.casco.kettle.domain.HISTORY_BACKUP_NAME
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.isoInstant
import com.casco.kettle.domain.serializeSessionArchiveYaml
import com.casco.kettle.shell.export.FileShare
import com.casco.kettle.shell.files.StoragePaths
import com.casco.kettle.shell.runner.wallClock
import com.casco.kettle.storage.IOException
import com.casco.kettle.storage.fileExists
import com.casco.kettle.storage.sessionFile
import com.casco.kettle.storage.writeAtomically
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSURL
import platform.UIKit.UIActivityViewController

private fun presentShareSheet(file: NSURL) =
    present(UIActivityViewController(activityItems = listOf(file), applicationActivities = null))

/** [FileShare] through the system's share sheet, a file at a time from [paths], the archive made in [exports]. */
internal class ShareSheet(
    private val paths: StoragePaths,
    private val exports: String,
    private val show: (NSURL) -> Boolean = ::presentShareSheet,
) : FileShare {
    override fun library() = share(paths.library)

    override fun session(id: String): String? {
        val file =
            try {
                sessionFile(paths.sessions, id)
            } catch (refused: IOException) {
                return refused.reason()
            }
        return share(file)
    }

    /** Replaced each time, and in a folder iOS may empty: a whole log can't go as the directory it's kept in. */
    override suspend fun history(sessions: List<Session>): String? {
        val file = "$exports/$HISTORY_BACKUP_NAME"
        try {
            withContext(Dispatchers.IO) {
                writeAtomically(file, serializeSessionArchiveYaml(sessions, isoInstant(wallClock())))
            }
        } catch (refused: IOException) {
            return refused.reason()
        }
        return share(file)
    }

    override fun logRefused(reason: String?) {
        reason?.let { SystemLog.log("The share sheet didn't open: $it") }
    }

    private fun share(path: String): String? {
        val name = path.substringAfterLast('/')
        if (!fileExists(path)) return name
        return if (show(NSURL.fileURLWithPath(path))) null else name
    }

    private fun IOException.reason() = message ?: toString()
}
