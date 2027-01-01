package com.casco.kettle.storage

/**
 * What the disk refusing a read or a write throws, which Kotlin's common library has no name for:
 * `java.io`'s on the JVM, so what the platform throws there is what common code catches.
 */
expect open class IOException(
    message: String?,
) : Exception

/** A permission withdrawn: `java.lang`'s on the JVM, where a file's provider throws it. */
expect open class SecurityException(
    message: String?,
) : RuntimeException

/** [readText]'s refusal of the file at [path], too large for the parser whatever it holds. Worded as the disk's are. */
class FileTooLargeException(
    path: String,
    val bytes: Long,
) : IOException("${path.substringAfterLast('/')} (too large: $bytes bytes)")

/**
 * `writeLibraryFile`'s refusal of a library past the parser's cap. Its own type, unlike a disk's refusal,
 * since the words are ours, not the platform's, and the screens translate it. An [IOException], so a
 * caller that only reports the disk's refusals reports this one too.
 */
class LibraryTooLargeException : IOException("The library would be too large to read back")
