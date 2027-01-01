package com.casco.kettle.storage

import com.casco.kettle.domain.Library
import com.casco.kettle.domain.ParseResult
import com.casco.kettle.domain.Slot
import com.casco.kettle.domain.isoInstant
import com.casco.kettle.domain.parseLibraryYaml
import com.casco.kettle.domain.repairLibrary
import com.casco.kettle.domain.reslotted
import kotlin.time.Clock
import kotlin.time.Instant

/** What [prepareLibrary] found in the file, and so what it did. */
sealed interface PreparedLibrary {
    /** A library that reads: left alone. */
    data object Found : PreparedLibrary

    /** No file, as on a first launch: the seed was written. */
    data object Seeded : PreparedLibrary

    /**
     * Values past the ceilings clamped back, and slots the slot rule refuses labelled (#461), then saved,
     * keeping everything else. [why] is the refusal, with none of the file's text, since it is logged.
     * [sessionsMoved] logged sessions followed their relabelled slot, and [sessionsNotMoved] couldn't be
     * written, keeping their old pair.
     */
    data class Repaired(
        val why: String,
        val sessionsMoved: Int = 0,
        val sessionsNotMoved: Int = 0,
    ) : PreparedLibrary

    /**
     * Beyond repair: moved to the path [quarantined] and replaced with the seed. [quarantined] is null
     * where the rescue itself failed, which doesn't stop the reseed. [why] is as in [Repaired].
     */
    data class Reseeded(
        val why: String,
        val quarantined: String?,
    ) : PreparedLibrary
}

/**
 * Makes `exercises.yaml` at [path] a library RN can read, before RN reads it (#220, #221): native owns
 * the file from the library flip, and RN's load is parse-only, so a launch RN found no readable library
 * on would leave it on an error screen.
 *
 * A missing file is written from [seed], which the caller picks in the device language and which is
 * then the user's data, so a later language change never renames it. A refused one is repaired first,
 * since the ceilings and the slot rule turned files that used to parse into refusals ([repairLibrary] says why),
 * and only what the repair can't save is reseeded, after the unreadable file is copied aside to
 * `exercises.invalid-<stamp>.yaml`: the recovery costs the user their access to the library, not the
 * library. A failed rescue doesn't block the reseed that gets the app running again.
 *
 * A repair that relabelled slots also moves the logged sessions in [sessions] (`sessions/` beside the
 * library) with them, where [sessions] is given.
 *
 * Every write is atomic. Throws [IOException] when the disk refuses the library's, with the file left as
 * it was; a session the disk refuses is counted in [PreparedLibrary.Repaired] instead.
 */
fun prepareLibrary(
    path: String,
    seed: () -> Library,
    sessions: String? = null,
    now: () -> Instant = Clock.System::now,
): PreparedLibrary {
    // A file this large can't be under the parser's cap, since no code point takes more than four bytes,
    // so it is set aside unread: read whole, it could exhaust the heap first, crashing every launch.
    val bytes = fileSize(path)
    if (bytes > MAX_FILE_BYTES) {
        val aside = setAside(path, now())
        writeLibraryFile(path, seed())
        return PreparedLibrary.Reseeded("tooLarge: $bytes bytes", aside)
    }
    val text = if (fileExists(path)) readText(path) else null
    val refusal = text?.let(::refusalOf)
    val repaired = if (text != null && refusal != null) repaired(text) else null
    return when {
        text == null -> {
            writeLibraryFile(path, seed())
            PreparedLibrary.Seeded
        }

        refusal == null -> {
            PreparedLibrary.Found
        }

        repaired != null -> {
            writeLibraryFile(path, repaired.first)
            val (moved, failed) = sessions?.let { carrySessions(it, repaired.second) } ?: (0 to 0)
            PreparedLibrary.Repaired(refusal, moved, failed)
        }

        else -> {
            val quarantined = quarantine(path, text, now())
            writeLibraryFile(path, seed())
            PreparedLibrary.Reseeded(refusal, quarantined)
        }
    }
}

/**
 * [text] with the ceilings' refusals clamped, where that leaves a library that reads. Null, so the file
 * is quarantined, where it doesn't, or where [repairLibrary] won't take the file on.
 */
private fun repaired(text: String): Pair<Library, Map<String, Map<Slot, Slot?>>>? =
    repairLibrary(text)?.let { repair ->
        (parseLibraryYaml(repair.text) as? ParseResult.Ok)?.value?.let { it to repair.slotMoves }
    }

/**
 * The logged sessions in [dir] moved with the slots the repair relabelled ([moves], by program id), once
 * the library is written (#461): a lone day left unlabelled beside a "Day 2", the common shape, became
 * A, and its sessions at `(week, no day)` would otherwise match nothing. As the editor's Save does it:
 * library first, then each session, no rollback, a failed one keeping its old pair. How many moved and
 * how many failed, for the launch's log line.
 */
private fun carrySessions(
    dir: String,
    moves: Map<String, Map<Slot, Slot?>>,
): Pair<Int, Int> {
    if (moves.isEmpty()) return 0 to 0
    val moved =
        readSessionLog(dir).sessions.mapNotNull { session ->
            session.program?.let { program -> moves[program]?.let { session.reslotted(program, it) } }
        }
    val failed =
        moved.count { session ->
            try {
                writeSessionFile(dir, session)
                false
            } catch (_: IOException) {
                true
            } catch (_: SecurityException) {
                true
            }
        }
    return moved.size - failed to failed
}

/**
 * Why the parser refuses [text], or null where it reads. For the device's log, so it says what kind of
 * refusal and where, and quotes nothing: the parser's own message shows the line, a user's notes included.
 */
private fun refusalOf(text: String): String? =
    when (val result = parseLibraryYaml(text)) {
        is ParseResult.Ok -> null
        is ParseResult.InvalidYaml -> "invalidYaml" + placeOf(result)
        is ParseResult.SchemaMismatch -> "schemaMismatch: ${refusedFields(result.paths)}"
    }

private fun placeOf(refusal: ParseResult.InvalidYaml): String =
    refusal.at?.let { " at line ${it.line}, column ${it.column}" }.orEmpty()

/**
 * The first of [paths] and how many more. Every key in a path is the schema's own but an override's, which
 * is whatever the file spelled, so the path stops before it.
 */
private fun refusedFields(paths: List<String>): String {
    val shown = paths.map { it.replace(OVERRIDE_KEY, "$1") }.distinct()
    val more = shown.size - LOGGED_PATHS
    return shown.take(LOGGED_PATHS).joinToString() + if (more > 0) " and $more more" else ""
}

private val OVERRIDE_KEY = Regex("""^(programs\.\d+\.weeks\.\d+\.overrides\.\d+\.config)\.[\s\S]*""")
private const val LOGGED_PATHS = 5

/**
 * The file at [path] moved to the quarantine's name, or null where the disk refused, which the reseed
 * goes on without.
 */
private fun setAside(
    path: String,
    at: Instant,
): String? {
    val aside = quarantineName(path, at)
    return try {
        if (renameFile(path, aside)) aside else null
    } catch (_: SecurityException) {
        null
    }
}

/**
 * Beside [path], stamped with an ISO instant with `:` and `.` as `-`, as the quarantined files RN named
 * before the flip were.
 */
private fun quarantineName(
    path: String,
    at: Instant,
): String {
    val stamp = isoInstant(at.toEpochMilliseconds()).replace(':', '-').replace('.', '-')
    return path.dropLast(path.substringAfterLast('/').length) + "exercises.invalid-$stamp.yaml"
}

/** [text] beside [path], or null where the disk refused, which the reseed goes on without. */
private fun quarantine(
    path: String,
    text: String,
    at: Instant,
): String? {
    val aside = quarantineName(path, at)
    return try {
        writeAtomically(aside, text)
        aside
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }
}
