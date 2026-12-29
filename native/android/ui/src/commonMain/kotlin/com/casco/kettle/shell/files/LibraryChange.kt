package com.casco.kettle.shell.files

import com.casco.kettle.domain.Library
import com.casco.kettle.storage.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/**
 * What a change to the library comes to, worked out from the library as it is under [LibraryWrites]'
 * lock (#610): [Write] it, or [Keep] the file as it is. Either way [result] is the caller's answer, so a
 * check that has to see the latest library, a Delete's "still in use", is made in the same place as
 * the write it guards.
 */
sealed interface LibraryChange<out T> {
    val result: T

    data class Write<out T>(
        val library: Library,
        override val result: T,
    ) : LibraryChange<T>

    data class Keep<out T>(
        override val result: T,
    ) : LibraryChange<T>
}

/** A [change] as it landed, and the library it was worked out from, [read] under the lock. */
data class ChangedLibrary<out T>(
    val read: Library,
    val change: LibraryChange<T>,
) {
    /**
     * The library the file holds once the change has landed: a [LibraryChange.Write]'s, else the one
     * read, which a [LibraryChange.Keep] left as it was.
     */
    val now: Library get() = (change as? LibraryChange.Write)?.library ?: read
}

/**
 * [change] applied to `exercises.yaml` as it is now, read under [LibraryWrites]' lock, and its
 * [LibraryChange.Write] written before the lock is let go: the way the screens ([LatestFiles.changeLibrary])
 * and the runner's adopt change the library. A library a screen read earlier can lag the file by a
 * write, the adopt's until its post lands, or anything saved while Import's preview stayed up, and a
 * change built on it would undo that write.
 *
 * A file that won't parse, or that some other hand removed mid-run, falls back to [shown], so the
 * change builds on the library the user last saw and its write puts the file back, rather than every
 * Save being refused until a launch reseeds over what's on screen. A file the disk won't read
 * ([StoredFiles.libraryToChange]) is no fallback: it throws [IOException], as a refused write does,
 * since that read may pass a moment later with a newer library in it than [shown]. With neither a file
 * nor [shown] there is nothing to change, and it throws too. A [LibraryChange.Keep] writes nothing
 * and still takes a stamp; a read, a change or a write that throws takes none.
 */
suspend fun <T> StoredFiles.changeLibrary(
    shown: Library?,
    io: CoroutineDispatcher = Dispatchers.IO,
    change: (Library) -> LibraryChange<T>,
): Stamped<ChangedLibrary<T>> =
    LibraryWrites.write {
        withContext(io) {
            val latest = libraryToChange() ?: shown ?: throw IOException("exercises.yaml")
            val changed = change(latest)
            if (changed is LibraryChange.Write) writeLibrary(changed.library)
            ChangedLibrary(latest, changed)
        }
    }
