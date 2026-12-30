package com.casco.kettle.storage

import com.casco.kettle.domain.Library
import com.casco.kettle.domain.ParseResult
import com.casco.kettle.domain.Preferences
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.SessionFile
import com.casco.kettle.domain.SessionFileError
import com.casco.kettle.domain.SessionLog
import com.casco.kettle.domain.parseLibraryYaml
import com.casco.kettle.domain.parsePreferences
import com.casco.kettle.domain.parseSessionYaml

/**
 * The session files in [dir], `sessions/` beside the library. In name order before the sort, so the
 * errors, and sessions that started together, come out the same on every read.
 */
fun readSessionLog(dir: String): SessionLog {
    val read = mutableListOf<Pair<String, Session>>()
    val errors = mutableListOf<String>()
    val names = listFileNames(dir).filter { it.endsWith(".yaml") }
    for (name in names.sorted()) {
        // Deleted since the listing: gone from the log, as the next read would find it.
        val text = readTextOrNull("$dir/$name") ?: continue
        when (val result = parseSessionYaml(text)) {
            is ParseResult.Ok -> read += name to result.value
            is ParseResult.InvalidYaml -> errors += SessionFileError.InvalidYaml.line(name, result.detail)
            is ParseResult.SchemaMismatch -> errors += SessionFileError.SchemaMismatch.line(name, result.detail)
        }
    }
    val sorted = read.sortedByDescending { it.second.startedAt }
    return SessionLog(sorted.map { it.second }, errors, sorted.map { it.first })
}

/** The session file at [path] as the recovery at launch reads it (#307), with when it was last written. */
fun readSessionFile(path: String): SessionFile {
    if (!fileExists(path)) return SessionFile.Absent
    val parsed = readTextOrNull(path)?.let(::parseSessionYaml)
    return when (parsed) {
        null -> SessionFile.Unreadable
        is ParseResult.Ok -> SessionFile.Read(parsed.value, fileModifiedAt(path))
        else -> SessionFile.Corrupt
    }
}

/**
 * The library in the file at [path], `exercises.yaml`, or null where there is none to read.
 * [prepareLibrary] seeds a missing file and repairs or reseeds an unreadable one at launch, so null is
 * rare past it.
 */
fun readLibrary(path: String): Library? {
    val text = readTextOrNull(path) ?: return null
    return (parseLibraryYaml(text) as? ParseResult.Ok)?.value
}

/**
 * The library in the file at [path] for a change to it (#610): null where the file isn't there or
 * doesn't parse, which the change falls back from, its write putting the file back. Any other read the
 * disk refuses (a directory in its place, a permission, an I/O error) throws [IOException] rather than
 * reading as null, so a write isn't built on a fallback that a read a moment later would have found
 * older.
 */
fun readLibraryToChange(path: String): Library? =
    if (!fileExists(path)) null else (parseLibraryYaml(readText(path)) as? ParseResult.Ok)?.value

/**
 * `preferences.json`, or null where there is none or RN would refuse it. RN writes it only once a
 * setting is changed, so null is the usual answer on a fresh install, and the reader falls back to the
 * device's defaults, as RN does.
 */
fun readPreferences(path: String): Preferences? = readTextOrNull(path)?.let(::parsePreferences)
