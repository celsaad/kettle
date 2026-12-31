package com.casco.kettle.shell.runner

import com.casco.kettle.domain.RunnerRecovery
import com.casco.kettle.domain.RunnerState
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.endedWhileAway
import com.casco.kettle.shell.files.SessionWrites
import com.casco.kettle.shell.files.writeOrRefusal
import com.casco.kettle.shell.system.ShellLog
import com.casco.kettle.shell.system.warn
import com.casco.kettle.storage.IOException
import com.casco.kettle.storage.deleteFile
import com.casco.kettle.storage.fileExists
import com.casco.kettle.storage.readText
import com.casco.kettle.storage.writeAtomically
import com.casco.kettle.storage.writeSessionFile
import kotlinx.coroutines.runBlocking

/**
 * When the running session's app last left the screen (#777), on disk beside its state file in [dir], since the
 * process may not live to come back: a launch can then tell a forgotten session from one to ask about. Kept with
 * the session's id, so one left behind never speaks for another.
 */
class LeftAt(
    dir: String,
    private val log: ShellLog,
) {
    private val file = "$dir/left-at"

    fun keep(
        sessionId: String,
        at: Long,
    ) {
        runCatching { writeAtomically(file, "$at $sessionId") }
            .onFailure { log.warn(TAG, "Couldn't keep when the app left; a forgotten session will be asked about", it) }
    }

    /** Null when session [sessionId] wasn't left, or nothing readable says so. */
    fun of(sessionId: String): Long? {
        val words =
            try {
                readText(file).split(' ', limit = 2)
            } catch (_: IOException) {
                return null
            }
        return words.first().toLongOrNull().takeIf { words.getOrNull(1) == sessionId }
    }

    fun clear() {
        if (fileExists(file) && !deleteFile(file)) log.warn(TAG, "Couldn't delete when the app left")
    }

    /**
     * At launch: ends [found]'s session if it had been left past [limitMs] by [now], as its host would have, and
     * says whether it did. It is saved and nobody is asked, as when the host is there to end it. Refused by the
     * disk, it is asked about after all.
     */
    fun endForgotten(
        found: FoundRecovery,
        limitMs: Long,
        now: Long,
        sessionsDir: String,
    ): Boolean {
        val session = forgotten(found, limitMs, now) ?: return false
        val refused = runBlocking { writeOrRefusal { SessionWrites.write { writeSessionFile(sessionsDir, session) } } }
        if (refused == null) {
            if (!deleteFile(found.stateFile)) log.warn(TAG, "Couldn't delete the forgotten session's state file")
            clear()
        } else {
            log.warn(TAG, "Couldn't save the forgotten session; asking about it: $refused")
        }
        return refused == null
    }

    private fun forgotten(
        found: FoundRecovery,
        limitMs: Long,
        now: Long,
    ): Session? {
        val prompt = found.recovery as? RunnerRecovery.Prompt
        // One still to come is a clock since put back, or not ours: it says nothing of how long it has been.
        val left = prompt?.let { of(it.session.id) }?.takeIf { it <= now } ?: return null
        return endedWhileAway(RunnerState(prompt.snapshot, prompt.session), left, limitMs, now)?.state?.session
    }
}

private const val TAG = "LeftAt"
