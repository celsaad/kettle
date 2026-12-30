package com.casco.kettle.storage

import java.io.File
import java.nio.file.Files

internal actual fun newTempDir(): String = Files.createTempDirectory("kettle").toFile().invariantSeparatorsPath

internal actual fun deleteTree(path: String) {
    File(path).deleteRecursively()
}

internal actual fun overwrite(
    path: String,
    text: String,
) = File(path).writeText(text)

internal actual fun listAll(dir: String): List<String> = File(dir).list().orEmpty().toList()

internal actual fun makeDirs(path: String) {
    File(path).mkdirs()
}

internal actual fun setWritable(
    path: String,
    writable: Boolean,
) {
    File(path).setWritable(writable)
}
