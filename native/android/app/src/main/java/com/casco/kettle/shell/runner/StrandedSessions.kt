package com.casco.kettle.shell.runner

import com.casco.kettle.domain.SessionFile
import com.casco.kettle.domain.strandedSessions
import com.casco.kettle.shell.system.Logcat
import com.casco.kettle.shell.system.warn
import com.casco.kettle.storage.isSessionFileId
import com.casco.kettle.storage.readSessionFile
import com.casco.kettle.storage.writeSessionFile
import java.io.File

/**
 * Ends each session RN's runner left running ([strandedSessions]), the first launch after the flip
 * release (#308): one RN had going as the update installed, or one it lost to a kill, which RN
 * wrote no state file for and no prompt can ask about. Silent, as RN's own crash path was, and at the
 * file's last write, as a Finish Only is. Once per install: [marker] is written when every session
 * was read and every stamp landed, and a launch that fell short tries again next time. From then on
 * an unfinished session is the native runner's, whose state file its prompt answers.
 *
 * Never throws, like the rest of the launch's recovery.
 */
fun sweepStrandedSessions(
    stateDir: File,
    sessionsDir: File,
    marker: File,
) {
    if (marker.exists()) return
    runCatching {
        val runnerIds =
            stateDir
                .listFiles()
                .orEmpty()
                .filter { it.isFile }
                .mapNotNull { sessionIdOfStateFile(it.name) }
                .toSet()
        val files =
            sessionsDir
                .listFiles { file ->
                    file.name.endsWith(".yaml")
                }.orEmpty()
                .map { readSessionFile(it.path) }
        val read = files.filterIsInstance<SessionFile.Read>()
        // An id that names no file in the log can never be stamped, so it's passed over like a corrupt
        // file rather than holding the sweep due for good. A write the disk refuses may land next time:
        // it keeps the sweep due, and doesn't stop the sessions after it being ended now.
        val (writable, unnamed) = strandedSessions(read, runnerIds).partition { isSessionFileId(it.id) }
        unnamed.forEach { Logcat.warn(TAG, "Left a session unended: its id names no file in the log") }
        val landed =
            writable
                .map { session ->
                    runCatching { writeSessionFile(sessionsDir.path, session) }
                        .onFailure { Logcat.warn(TAG, "Couldn't end a session RN's runner left running", it) }
                        .isSuccess
                }.all { it }
        // An unreadable file may be a stranded session that reads next time; a corrupt one never will.
        if (landed && files.none { it == SessionFile.Unreadable }) {
            marker.parentFile?.mkdirs()
            marker.writeText("")
        }
    }.onFailure { Logcat.warn(TAG, "Couldn't end what RN's runner left running; trying again next launch", it) }
}

// The launch's recovery, of which this is a part.
private const val TAG = "LaunchRecovery"
