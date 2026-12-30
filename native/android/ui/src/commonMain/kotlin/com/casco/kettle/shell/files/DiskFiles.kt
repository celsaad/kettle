package com.casco.kettle.shell.files

import com.casco.kettle.domain.Library
import com.casco.kettle.domain.Preferences
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.serializePreferences
import com.casco.kettle.storage.deleteSessionFile
import com.casco.kettle.storage.readLibrary
import com.casco.kettle.storage.readLibraryToChange
import com.casco.kettle.storage.readPreferences
import com.casco.kettle.storage.readSessionLog
import com.casco.kettle.storage.writeAtomically
import com.casco.kettle.storage.writeLibraryFile
import com.casco.kettle.storage.writeSessionFile

/**
 * Where the app keeps its files: `exercise-tracker` under [filesDir], the directory the RN app chose,
 * kept so every install's data stays where it is. session-check reads the same paths. [filesDir] is spelled
 * with `/`, as every path in `:shared`'s storage is.
 */
class StoragePaths(
    filesDir: String,
) {
    private val root = "$filesDir/exercise-tracker"
    val sessions = "$root/sessions"
    val library = "$root/exercises.yaml"
    val preferences = "$root/preferences.json"
    val supporter = "$root/supporter.json"
    val backupTargets = "$root/backup-targets.json"
}

/** [StoredFiles] where [StoragePaths] puts them. */
class DiskFiles(
    private val paths: StoragePaths,
) : StoredFiles {
    override fun sessionLog() = readSessionLog(paths.sessions)

    override fun library() = readLibrary(paths.library)

    override fun libraryToChange() = readLibraryToChange(paths.library)

    override fun preferences() = readPreferences(paths.preferences)

    override fun deleteSession(id: String) = deleteSessionFile(paths.sessions, id)

    override fun writeSession(session: Session) = writeSessionFile(paths.sessions, session)

    override fun writePreferences(preferences: Preferences) =
        writeAtomically(paths.preferences, serializePreferences(preferences))

    override fun writeLibrary(library: Library) = writeLibraryFile(paths.library, library)
}
