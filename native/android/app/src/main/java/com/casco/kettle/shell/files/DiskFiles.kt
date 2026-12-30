package com.casco.kettle.shell.files

import com.casco.kettle.domain.Library
import com.casco.kettle.domain.Preferences
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.serializePreferences
import com.casco.kettle.storage.readLibrary
import com.casco.kettle.storage.readLibraryToChange
import com.casco.kettle.storage.readPreferences
import com.casco.kettle.storage.readSessionLog
import com.casco.kettle.storage.sessionFile
import com.casco.kettle.storage.writeAtomically
import com.casco.kettle.storage.writeLibraryFile
import com.casco.kettle.storage.writeSessionFile
import java.io.File
import java.io.IOException

/**
 * Where the app keeps its files: `exercise-tracker` under [filesDir], the directory the RN app chose,
 * kept so every install's data stays where it is. session-check reads the same paths.
 */
class StoragePaths(
    filesDir: File,
) {
    private val root = filesDir.resolve("exercise-tracker")
    val sessions = root.resolve("sessions")
    val library = root.resolve("exercises.yaml")
    val preferences = root.resolve("preferences.json")
    val supporter = root.resolve("supporter.json")
    val backupTargets = root.resolve("backup-targets.json")
}

/** [StoredFiles] where [StoragePaths] puts them. */
class DiskFiles(
    private val paths: StoragePaths,
) : StoredFiles {
    override fun sessionLog() = readSessionLog(paths.sessions.path)

    override fun library() = readLibrary(paths.library.path)

    override fun libraryToChange() = readLibraryToChange(paths.library.path)

    override fun preferences() = readPreferences(paths.preferences.path)

    override fun deleteSession(id: String) {
        // Named as the session writer names it, and refused as it refuses an id outside the log.
        val file = File(sessionFile(paths.sessions.path, id))
        // File.delete() says only no; the name is what the reader can act on.
        if (file.exists() && !file.delete()) throw IOException(file.name)
    }

    override fun writeSession(session: Session) = writeSessionFile(paths.sessions.path, session)

    override fun writePreferences(preferences: Preferences) =
        writeAtomically(paths.preferences.path, serializePreferences(preferences))

    override fun writeLibrary(library: Library) = writeLibraryFile(paths.library.path, library)
}
