package com.casco.kettle.shell.theme

import java.io.File

/**
 * Every Kotlin source that can draw, for the scans that no control is drawn a wrong way: this module's,
 * and `:app`'s, which keeps screens until they have all moved here (#407) and the shell's Android half after.
 */
internal fun uiSources(): Sequence<File> =
    listOf(File("src"), File("../app/src/main/java"))
        .onEach { check(it.isDirectory) { "No sources at ${it.absolutePath}" } }
        .asSequence()
        .flatMap { it.walkTopDown() }
        .filter { it.extension == "kt" && "androidHostTest" !in it.path && "iosTest" !in it.path }
