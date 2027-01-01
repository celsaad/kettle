@file:OptIn(ExperimentalForeignApi::class)

package com.casco.kettle.storage

import kotlinx.cinterop.BooleanVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.Foundation.NSFileManager
import platform.posix.EINTR
import platform.posix.F_OK
import platform.posix.O_RDONLY
import platform.posix.access
import platform.posix.close
import platform.posix.errno
import platform.posix.open
import platform.posix.read
import platform.posix.rename
import platform.posix.stat
import platform.posix.strerror
import platform.posix.unlink

/**
 * POSIX rather than `NSString(contentsOfFile:)`, which refuses a file that isn't valid UTF-8 where the
 * JVM's `readText` decodes it with replacement characters. [decodeToString] does what the JVM does, so
 * a damaged file reads the same on both and the parser, not the reader, is what refuses it.
 */
internal actual fun readWhole(path: String): String {
    val fd = open(path, O_RDONLY)
    if (fd < 0) throw refusal(path)
    return try {
        readAll(fd, path).decodeToString()
    } finally {
        close(fd)
    }
}

/**
 * Every byte left in [fd], [path]'s. A read interrupted by a signal is tried again rather than read as
 * a failure; the bytes grow in one buffer, doubled as it fills, so a large file costs no more than
 * reading it.
 */
private fun readAll(
    fd: Int,
    path: String,
): ByteArray {
    var bytes = ByteArray(CHUNK_BYTES)
    var size = 0
    while (true) {
        if (size == bytes.size) bytes = bytes.copyOf(bytes.size * 2)
        val room = bytes.size - size
        val count = bytes.usePinned { read(fd, it.addressOf(size), room.convert()) }
        when {
            count > 0 -> size += count.toInt()
            count == 0L -> return bytes.copyOf(size)
            errno != EINTR -> throw refusal(path)
        }
    }
}

actual fun listFileNames(dir: String): List<String> {
    val manager = NSFileManager.defaultManager
    val names = manager.contentsOfDirectoryAtPath(dir, error = null).orEmpty()
    return names.filterIsInstance<String>().filter { name ->
        // Through a symlink, as java.io's `isFile` is.
        memScoped {
            val isDirectory = alloc<BooleanVar>()
            manager.fileExistsAtPath("$dir/$name", isDirectory = isDirectory.ptr) && !isDirectory.value
        }
    }
}

actual fun fileExists(path: String): Boolean = access(path, F_OK) == 0

internal actual fun fileSize(path: String): Long =
    memScoped {
        val status = alloc<stat>()
        if (stat(path, status.ptr) == 0) status.st_size else 0
    }

internal actual fun fileModifiedAt(path: String): Long =
    memScoped {
        val status = alloc<stat>()
        if (stat(path, status.ptr) != 0) return 0
        status.st_mtimespec.tv_sec * MS_PER_SECOND + status.st_mtimespec.tv_nsec / NS_PER_MS
    }

actual fun deleteFile(path: String): Boolean = unlink(path) == 0

internal actual fun renameFile(
    from: String,
    to: String,
): Boolean = rename(from, to) == 0

/** `errno` as the exception a screen can show: the file's name and why, as java.io words its own. */
internal fun refusal(path: String): IOException {
    val why = strerror(errno)?.toKString()
    return IOException("${path.substringAfterLast('/')} ($why)")
}

private const val CHUNK_BYTES = 64 * 1024
private const val MS_PER_SECOND = 1000L
private const val NS_PER_MS = 1_000_000L
