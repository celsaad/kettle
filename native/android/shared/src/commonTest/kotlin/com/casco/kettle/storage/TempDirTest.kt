package com.casco.kettle.storage

import kotlin.test.AfterTest

/** A test over real files, in a folder of its own that goes when the test ends. */
abstract class TempDirTest {
    protected val dir = TestFile(newTempDir())

    @AfterTest
    fun deleteDir() = deleteTree(dir.path)
}

/** A path with what a test needs to set up and look at, spelled as `java.io.File` spells it. */
data class TestFile(
    val path: String,
) {
    fun resolve(name: String) = TestFile("$path/$name")

    fun exists() = fileExists(path)

    fun length() = fileSize(path)

    fun readText() = readText(path)

    /** Straight over the file: a test's setup, and not the atomic write under test. */
    fun writeText(text: String) = overwrite(path, text)

    /** Every name in it, folders and leftovers included. */
    fun list(): List<String> = listAll(path)

    fun mkdirs() = makeDirs(path)

    fun renameTo(other: TestFile) = renameFile(path, other.path)

    fun delete() = deleteTree(path)

    fun setWritable(writable: Boolean) = setWritable(path, writable)
}

internal expect fun newTempDir(): String

internal expect fun deleteTree(path: String)

internal expect fun overwrite(
    path: String,
    text: String,
)

internal expect fun listAll(dir: String): List<String>

internal expect fun makeDirs(path: String)

internal expect fun setWritable(
    path: String,
    writable: Boolean,
)
