package com.casco.kettle.shell.files

import com.casco.kettle.domain.Library
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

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

/**
 * [change] applied to `exercises.yaml` as it is now, read under [LibraryWrites]' lock, and its
 * [LibraryChange.Write] written before the lock is let go: the one way the library is changed, by the
 * screens ([LatestFiles.changeLibrary]) and the runner's adopt alike. A library a screen read earlier
 * can lag the file by a write, the adopt's until its post lands, or anything saved while Import's
 * preview stayed up, and a change built on it would undo that write.
 *
 * A file that won't parse falls back to [shown]: a write some other hand made mid-run, which the next
 * launch heals, so the change builds on the library the user last saw. With neither there is nothing
 * to change, and it throws [IOException], as a disk refusing does. A [LibraryChange.Keep] writes
 * nothing and still takes a stamp; a change or a write that throws takes none.
 */
suspend fun <T> StoredFiles.changeLibrary(
    shown: Library?,
    io: CoroutineDispatcher = Dispatchers.IO,
    change: (Library) -> LibraryChange<T>,
): Stamped<LibraryChange<T>> =
    LibraryWrites.write {
        withContext(io) {
            val latest = library() ?: shown ?: throw IOException("exercises.yaml")
            change(latest).also { if (it is LibraryChange.Write) writeLibrary(it.library) }
        }
    }
