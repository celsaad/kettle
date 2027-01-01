package com.casco.kettle.storage

import com.casco.kettle.domain.MAX_YAML_CODE_POINTS

// The file layer's platform side (#368, #767): what the reads and writes in this package need from a
// disk, over plain `/`-separated `String` paths, so the rest is common code. No Okio: neither it nor
// kotlinx-io syncs a file on Apple, so the atomic write stays hand-written either way (#402).

/**
 * The file's text as UTF-8, bytes that aren't decoded as replacement characters. Throws [IOException]
 * where it is missing or can't be read, and [FileTooLargeException] past [MAX_FILE_BYTES], unread: whole, it
 * could exhaust the heap, which iOS can't catch, and a file read at launch would end every launch.
 */
fun readText(path: String): String {
    val bytes = fileSize(path)
    if (bytes > MAX_FILE_BYTES) throw FileTooLargeException(path, bytes)
    return readWhole(path)
}

/** The most bytes a file the parser takes ([MAX_YAML_CODE_POINTS]) can hold: no code point is more than four. */
internal const val MAX_FILE_BYTES = 4L * MAX_YAML_CODE_POINTS

/** [readText], whatever the file's size. */
internal expect fun readWhole(path: String): String

/** [readText], or null where it is missing or can't be read. */
internal fun readTextOrNull(path: String): String? =
    try {
        readText(path)
    } catch (_: IOException) {
        null
    }

/** The names of the regular files in [dir], empty where it doesn't exist. Unsorted: callers sort. */
expect fun listFileNames(dir: String): List<String>

/** Whether anything, a directory included, is at [path]. */
expect fun fileExists(path: String): Boolean

/** The bytes in the file at [path], or 0 where there is none. */
internal expect fun fileSize(path: String): Long

/** When the file at [path] was last written, in epoch ms, or 0 where there is none. */
internal expect fun fileModifiedAt(path: String): Long

/** Deletes the file at [path]: false where the disk refused, or there was none. */
expect fun deleteFile(path: String): Boolean

/** Moves the file at [from] to [to], replacing any file there: false where the disk refused. */
internal expect fun renameFile(
    from: String,
    to: String,
): Boolean

/**
 * [text] into the file at [path] through a synced temporary file and a rename, as `AtomicFile` does, so
 * a write cut short leaves the last file whole rather than truncated: a torn session reads as an error,
 * and a torn library as one to reseed. The temporary name, [path] and `.partial`, doesn't end `.yaml`,
 * so no listing of the log reads one left behind. Then the folder is synced too, best effort, so the
 * rename outlasts a power cut. Makes the folder where there is none. Throws [IOException] when the disk
 * refuses.
 */
expect fun writeAtomically(
    path: String,
    text: String,
)
