package com.casco.kettle.storage

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

internal actual fun readWhole(path: String): String = File(path).readText()

actual fun listFileNames(dir: String): List<String> =
    File(dir)
        .listFiles()
        .orEmpty()
        .filter { it.isFile }
        .map { it.name }

actual fun fileExists(path: String): Boolean = File(path).exists()

internal actual fun fileSize(path: String): Long = File(path).length()

internal actual fun fileModifiedAt(path: String): Long = File(path).lastModified()

actual fun deleteFile(path: String): Boolean = File(path).delete()

internal actual fun renameFile(
    from: String,
    to: String,
): Boolean = File(from).renameTo(File(to))

actual fun writeAtomically(
    path: String,
    text: String,
) = writeAtomically(File(path), text, beforeRename = {}, syncDirectory = ::forceDirectory)

/** [writeAtomically], with the step before its rename and its directory sync for the tests to replace. */
internal fun writeAtomically(
    file: File,
    text: String,
    beforeRename: () -> Unit,
    syncDirectory: (File) -> Unit,
) {
    file.parentFile?.mkdirs()
    val partial = File(file.parentFile, "${file.name}.partial")
    var landed = false
    try {
        FileOutputStream(partial).use { out ->
            out.write(text.toByteArray())
            out.fd.sync()
        }
        beforeRename()
        // File.renameTo() says only no; the name is what the reader can act on.
        if (!partial.renameTo(file)) throw IOException(file.name)
        landed = true
    } finally {
        // Whatever stopped it, an IOException or a SecurityException, the half-written file goes.
        if (!landed) partial.delete()
    }
    // Absolute, unlike the parentFile above: a bare relative name has no parent until it's made one.
    val dir = file.absoluteFile.parentFile ?: return
    // The write has already landed, so nothing here may undo it: an IOException (Windows can't open a
    // directory), a SecurityException, or an UnsupportedOperationException (a filesystem with no such
    // sync).
    try {
        syncDirectory(dir)
    } catch (_: IOException) {
    } catch (_: SecurityException) {
    } catch (_: UnsupportedOperationException) {
    }
}

/**
 * Makes a rename into [dir] durable (#333): without it, a power cut can lose the write, though never
 * empty the file, since the old one is whole until the rename is.
 */
private fun forceDirectory(dir: File) {
    FileChannel.open(dir.toPath(), StandardOpenOption.READ).use { it.force(true) }
}
