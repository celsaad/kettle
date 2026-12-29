package com.casco.kettle.shell.files

import com.casco.kettle.domain.Library
import com.casco.kettle.domain.Preferences
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.SessionLog
import com.casco.kettle.storage.IOException

/** The files native screens read and write, as a boundary a screen's test can fake. */
interface StoredFiles {
    fun sessionLog(): SessionLog

    fun library(): Library?

    /**
     * The library a [changeLibrary] applies to: null where the file is missing or doesn't parse, which the
     * change falls back from. Unlike [library], a file the disk won't read throws [IOException], so a transient
     * read error refuses the write rather than building it on an older copy. A fake that doesn't tell
     * the two apart reads [library].
     */
    fun libraryToChange(): Library? = library()

    fun preferences(): Preferences?

    /**
     * Deletes session [id]'s file: native's one write to the log in M4 (#187), History's Delete. A file
     * already gone is no failure, as in RN; one the disk won't remove throws [IOException].
     */
    fun deleteSession(id: String)

    /**
     * Replaces [session]'s file with it, whole or not at all: the session editor's Save (#239), where
     * native is the only writer of an edited session, as its runner is of new ones (#308). Throws
     * [IOException] when the disk refuses, and the last file stays as it was.
     */
    fun writeSession(session: Session)

    /**
     * Replaces `preferences.json` with [preferences], every field, whole or not at all: native Settings'
     * write (#237), where native is the file's only writer from the preferences flip. Throws
     * [IOException] when the disk refuses, and the last file stays as it was.
     */
    fun writePreferences(preferences: Preferences)

    /**
     * Replaces `exercises.yaml` with [library], whole or not at all. Past the launch's seed and repair
     * (`LibraryGate`), only [changeLibrary] calls it, under [LibraryWrites]' lock and with a library it
     * worked out from [libraryToChange] read under the same lock, so
     * no write is computed from a copy another write has since replaced (#610). Native is the file's only
     * writer from the library flip (#245) on. Throws [IOException] when the disk refuses, and the last
     * library stays as it was.
     */
    fun writeLibrary(library: Library)
}
