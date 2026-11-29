package com.casco.kettle.storage

import com.casco.kettle.domain.Library
import com.casco.kettle.domain.ParseResult
import com.casco.kettle.domain.Preferences
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.SessionFileError
import com.casco.kettle.domain.SessionLog
import com.casco.kettle.domain.parseLibraryYaml
import com.casco.kettle.domain.parsePreferences
import com.casco.kettle.domain.parseSessionYaml
import java.io.File
import java.io.IOException

/**
 * The session files in [dir], `sessions/` beside the library. In name order before the sort, so the
 * errors, and sessions that started together, come out the same on every read.
 */
fun readSessionLog(dir: File): SessionLog {
    val read = mutableListOf<Pair<String, Session>>()
    val errors = mutableListOf<String>()
    val files = dir.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".yaml") }
    for (file in files.sortedBy { it.name }) {
        // Deleted since the listing: gone from the log, as the next read would find it.
        val text = file.readTextOrNull() ?: continue
        when (val result = parseSessionYaml(text)) {
            is ParseResult.Ok -> read += file.name to result.value
            is ParseResult.InvalidYaml -> errors += SessionFileError.InvalidYaml.line(file.name, result.detail)
            is ParseResult.SchemaMismatch -> errors += SessionFileError.SchemaMismatch.line(file.name, result.detail)
        }
    }
    val sorted = read.sortedByDescending { it.second.startedAt }
    return SessionLog(sorted.map { it.second }, errors, sorted.map { it.first })
}

/**
 * The library in [file], `exercises.yaml`, or null where there is none to read. [prepareLibrary] seeds
 * a missing file and repairs or reseeds an unreadable one at launch, so null is rare past it.
 */
fun readLibrary(file: File): Library? {
    val text = file.readTextOrNull() ?: return null
    return (parseLibraryYaml(text) as? ParseResult.Ok)?.value
}

/**
 * The library in [file] for a change to it (#610): null where the file isn't there or doesn't parse,
 * which the change falls back from, its write putting the file back. Any other read the disk refuses
 * (a directory in its place, a permission, an I/O error) throws [IOException] rather than reading as
 * null, so a write isn't built on a fallback that a read a moment later would have found older.
 */
fun readLibraryToChange(file: File): Library? =
    if (!file.exists()) null else (parseLibraryYaml(file.readText()) as? ParseResult.Ok)?.value

/**
 * `preferences.json`, or null where there is none or RN would refuse it. RN writes it only once a
 * setting is changed, so null is the usual answer on a fresh install, and the reader falls back to the
 * device's defaults, as RN does.
 */
fun readPreferences(file: File): Preferences? = file.readTextOrNull()?.let(::parsePreferences)

private fun File.readTextOrNull(): String? =
    try {
        readText()
    } catch (_: IOException) {
        null
    }
