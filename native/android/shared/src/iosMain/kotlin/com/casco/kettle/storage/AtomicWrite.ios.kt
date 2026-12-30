@file:OptIn(ExperimentalForeignApi::class)

package com.casco.kettle.storage

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.Foundation.NSFileManager
import platform.posix.EINTR
import platform.posix.O_CREAT
import platform.posix.O_RDONLY
import platform.posix.O_TRUNC
import platform.posix.O_WRONLY
import platform.posix.close
import platform.posix.errno
import platform.posix.fsync
import platform.posix.open
import platform.posix.rename
import platform.posix.unlink
import platform.posix.write

/**
 * The JVM's steps in POSIX's calls. `fsync` rather than `F_FULLFSYNC`: it is what Android's `fd.sync()`
 * gives, and the runner writes at every step (#402).
 */
actual fun writeAtomically(
    path: String,
    text: String,
) {
    val dir = path.substringBeforeLast('/', missingDelimiterValue = ".")
    // Its failure is the open's below, which says why.
    NSFileManager.defaultManager.createDirectoryAtPath(
        dir,
        withIntermediateDirectories = true,
        attributes = null,
        error = null,
    )
    val partial = "$path.partial"
    var landed = false
    try {
        writeSynced(partial, text.encodeToByteArray())
        if (rename(partial, path) != 0) throw refusal(path)
        landed = true
    } finally {
        // Whatever stopped it, the half-written file goes.
        if (!landed) unlink(partial)
    }
    // The write has already landed, so a directory that can't be synced loses nothing.
    val fd = open(dir, O_RDONLY)
    if (fd >= 0) {
        fsync(fd)
        close(fd)
    }
}

private fun writeSynced(
    path: String,
    bytes: ByteArray,
) {
    val fd = open(path, O_WRONLY or O_CREAT or O_TRUNC, FILE_MODE)
    if (fd < 0) throw refusal(path)
    try {
        if (!writeAll(fd, bytes) || !sync(fd)) throw refusal(path)
    } finally {
        close(fd)
    }
}

/** [bytes] into [fd], trying again past a signal: false, with `errno` saying why, where the disk refuses. */
private fun writeAll(
    fd: Int,
    bytes: ByteArray,
): Boolean {
    var written = 0
    while (written < bytes.size) {
        val count = bytes.usePinned { write(fd, it.addressOf(written), (bytes.size - written).convert()) }
        if (count >= 0) {
            written += count.toInt()
        } else if (errno != EINTR) {
            return false
        }
    }
    return true
}

/** As [writeAll] answers. */
private fun sync(fd: Int): Boolean {
    while (fsync(fd) != 0) if (errno != EINTR) return false
    return true
}

/** `rw-r--r--`: Kotlin has no octal. */
private const val FILE_MODE = 0x1A4
