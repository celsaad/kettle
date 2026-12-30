package com.casco.kettle.storage

import com.casco.kettle.domain.Library
import com.casco.kettle.domain.MAX_YAML_CODE_POINTS
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.serializeLibraryYaml
import com.casco.kettle.domain.serializeSessionYaml
import com.casco.kettle.domain.sessionFileName

/**
 * Writes session [session]'s file in [dir], `sessions/` beside the library: native's edit of a finished
 * session (#239), at the name [sessionFile] gives it. Throws [IOException] when the disk refuses, with
 * the last file left as it was.
 */
fun writeSessionFile(
    dir: String,
    session: Session,
) = writeAtomically(sessionFile(dir, session.id), serializeSessionYaml(session))

/**
 * Deletes session [id]'s file in [dir], named as [writeSessionFile] names it and refused as it refuses
 * an id outside the log. One already gone is no failure. Throws [IOException] when the disk refuses,
 * which only says no, so the name is what the reader can act on.
 */
fun deleteSessionFile(
    dir: String,
    id: String,
) {
    val path = sessionFile(dir, id)
    if (fileExists(path) && !deleteFile(path)) throw IOException(sessionFileName(id))
}

/**
 * The path of session [id]'s file in [dir]. The id is the file's own content, which the schema only
 * requires to be non-empty, so one holding a separator would name a file outside `sessions/`:
 * `../exercises` is the library, which editing or deleting that session, or the launch's sweep of
 * unfinished ones, would overwrite. Throws [IOException] for such an id, as for any write the disk
 * refuses, which every caller already reports.
 */
fun sessionFile(
    dir: String,
    id: String,
): String {
    if (!isSessionFileId(id)) throw IOException("Not a session id: $id")
    return "$dir/${sessionFileName(id)}"
}

/** Whether [id] names a file inside the log, as [sessionFile] needs: no separator, and no NUL. */
fun isSessionFileId(id: String): Boolean = id.none { it == '/' || it == '\\' || it == '\u0000' }

/**
 * Writes [library] over the file at [path], `exercises.yaml`: native's library editors, from
 * the library flip (#222) on. Throws [IOException] when the disk refuses, with the last library left
 * whole, since a torn one would read as corrupt and be reseeded.
 */
fun writeLibraryFile(
    path: String,
    library: Library,
) {
    val text = serializeLibraryYaml(library)
    // Past the parser's cap the next launch would quarantine the whole library, so the write that
    // would get it there is refused instead, where the screen can say so. Chars, not code points: a
    // surrogate pair counts twice, which only ever refuses early.
    if (text.length > MAX_YAML_CODE_POINTS) throw LibraryTooLargeException()
    writeAtomically(path, text)
}
