@file:OptIn(ExperimentalForeignApi::class)

package com.casco.kettle.storage

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import platform.posix.chmod
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fwrite

private val manager = NSFileManager.defaultManager

internal actual fun newTempDir(): String =
    "${NSTemporaryDirectory().trimEnd('/')}/kettle-${NSUUID().UUIDString}".also(::makeDirs)

internal actual fun deleteTree(path: String) {
    manager.removeItemAtPath(path, error = null)
}

internal actual fun overwrite(
    path: String,
    text: String,
) {
    val file = checkNotNull(fopen(path, "w")) { "can't write $path" }
    val bytes = text.encodeToByteArray()
    if (bytes.isNotEmpty()) bytes.usePinned { fwrite(it.addressOf(0), 1.convert(), bytes.size.convert(), file) }
    fclose(file)
}

internal actual fun listAll(dir: String): List<String> =
    manager.contentsOfDirectoryAtPath(dir, error = null).orEmpty().filterIsInstance<String>()

internal actual fun makeDirs(path: String) {
    manager.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null)
}

/** `rwxr-xr-x`, or `r-xr-xr-x`. */
internal actual fun setWritable(
    path: String,
    writable: Boolean,
) {
    chmod(path, (if (writable) 0x1ED else 0x16D).convert())
}
