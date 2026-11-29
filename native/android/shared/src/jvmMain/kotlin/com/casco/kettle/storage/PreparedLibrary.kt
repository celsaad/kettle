package com.casco.kettle.storage

import com.casco.kettle.domain.Library
import com.casco.kettle.domain.MAX_YAML_CODE_POINTS
import com.casco.kettle.domain.ParseResult
import com.casco.kettle.domain.Slot
import com.casco.kettle.domain.parseLibraryYaml
import com.casco.kettle.domain.repairLibrary
import com.casco.kettle.domain.reslotted
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** What [prepareLibrary] found in the file, and so what it did. */
sealed interface PreparedLibrary {
    /** A library that reads: left alone. */
    data object Found : PreparedLibrary

    /** No file, as on a first launch: the seed was written. */
    data object Seeded : PreparedLibrary

    /**
     * Values past the ceilings clamped back, and slots the slot rule refuses labelled (#461), then saved,
     * keeping everything else. [why] is the refusal. [sessionsMoved] logged sessions followed their
     * relabelled slot, and [sessionsNotMoved] couldn't be written, keeping their old pair.
     */
    data class Repaired(
        val why: String,
        val sessionsMoved: Int = 0,
        val sessionsNotMoved: Int = 0,
    ) : PreparedLibrary

    /**
     * Beyond repair: moved to [quarantined] and replaced with the seed. [quarantined] is null where the
     * rescue itself failed, which doesn't stop the reseed. [why] is the refusal.
     */
    data class Reseeded(
        val why: String,
        val quarantined: File?,
    ) : PreparedLibrary
}

/**
 * Makes `exercises.yaml` in [file] a library RN can read, before RN reads it (#220, #221): native owns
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
    file: File,
    seed: () -> Library,
    sessions: File? = null,
    now: () -> Instant = Instant::now,
): PreparedLibrary {
    // A file this large can't be under the parser's cap, since no code point takes more than four bytes,
    // so it is set aside unread: read whole, it could exhaust the heap first, crashing every launch.
    val bytes = file.length()
    if (bytes > MAX_LIBRARY_BYTES) {
        val aside = setAside(file, now())
        writeLibraryFile(file, seed())
        return PreparedLibrary.Reseeded("tooLarge: $bytes bytes", aside)
    }
    val text = if (file.exists()) file.readText() else null
    val refusal = text?.let(::refusalOf)
    val repaired = if (text != null && refusal != null) repaired(text) else null
    return when {
        text == null -> {
            writeLibraryFile(file, seed())
            PreparedLibrary.Seeded
        }

        refusal == null -> {
            PreparedLibrary.Found
        }

        repaired != null -> {
            writeLibraryFile(file, repaired.first)
            val (moved, failed) = sessions?.let { carrySessions(it, repaired.second) } ?: (0 to 0)
            PreparedLibrary.Repaired(refusal, moved, failed)
        }

        else -> {
            val quarantined = quarantine(file, text, now())
            writeLibraryFile(file, seed())
            PreparedLibrary.Reseeded(refusal, quarantined)
        }
    }
}

/**
 * [text] with the ceilings' refusals clamped, where that leaves a library that reads. Null, so the file
 * is quarantined, where the repair itself gives out: it rewrites the whole raw tree, unknown keys
 * included, which the ordinary parse never walks, so a self-referencing alias under a key the schema
 * ignores overflows the stack and an alias bomb there exhausts the heap. Either escaped as an Error,
 * past every `catch (Exception)` on the way to `onCreate`, and crashed each launch with the file
 * still in place.
 */
private fun repaired(text: String): Pair<Library, Map<String, Map<Slot, Slot?>>>? =
    try {
        repairLibrary(text)?.let { repair ->
            (parseLibraryYaml(repair.text) as? ParseResult.Ok)?.value?.let { it to repair.slotMoves }
        }
    } catch (_: StackOverflowError) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

/**
 * The logged sessions in [dir] moved with the slots the repair relabelled ([moves], by program id), once
 * the library is written (#461): a lone day left unlabelled beside a "Day 2", the common shape, became
 * A, and its sessions at `(week, no day)` would otherwise match nothing. As the editor's Save does it:
 * library first, then each session, no rollback, a failed one keeping its old pair. How many moved and
 * how many failed, for the launch's log line.
 */
private fun carrySessions(
    dir: File,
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

/** Why the parser refuses [text], as RN's log line spelled it, or null where it reads. */
private fun refusalOf(text: String): String? =
    when (val result = parseLibraryYaml(text)) {
        is ParseResult.Ok -> null
        is ParseResult.InvalidYaml -> "invalidYaml: ${result.detail}"
        is ParseResult.SchemaMismatch -> "schemaMismatch: ${result.detail}"
    }

/** [file] moved to the quarantine's name, or null where the disk refused, which the reseed goes on without. */
private fun setAside(
    file: File,
    at: Instant,
): File? {
    val aside = quarantineName(file, at)
    return try {
        if (file.renameTo(aside)) aside else null
    } catch (_: SecurityException) {
        null
    }
}

private fun quarantineName(
    file: File,
    at: Instant,
) = File(file.parentFile, "exercises.invalid-${STAMP.format(at)}.yaml")

/** The most bytes a file within [MAX_YAML_CODE_POINTS] can take as UTF-8. */
private const val MAX_LIBRARY_BYTES = 4L * MAX_YAML_CODE_POINTS

/** [text] beside [file], or null where the disk refused, which the reseed goes on without. */
private fun quarantine(
    file: File,
    text: String,
    at: Instant,
): File? {
    val aside = quarantineName(file, at)
    return try {
        writeAtomically(aside, text)
        aside
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }
}

/** An ISO instant with `:` and `.` as `-`, as the quarantined files RN named before the flip were. */
private val STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH-mm-ss-SSS'Z'").withZone(ZoneOffset.UTC)
