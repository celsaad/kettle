package com.casco.kettle.repochecks

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * The short idle limit session-check sets (#744) can only be set from the debug build: RunnerHost holds it
 * in every build, so a release build ending a user's session after 20 seconds is one stray assignment
 * away. Only `src/debug`, where the RunnerCommandReceiver lives and which no release build compiles, may
 * assign it, and a test may too, as tests never ship. The declaration may start it at null, and only null.
 *
 * Kotlin/Native has no debug source set, so `:ios` has one line that may (#777), which asks
 * `Platform.isDebugBinary`, false in a release framework. It is held word for word: a pattern would let through
 * an `else`, or a second statement, that a release build runs.
 */
class DebugOnlyIdleLimitTest {
    private val app = File(repoRoot, "native/android/app/src")

    /** Every module's sources that ship, or could: RunnerHost is `:ui`'s, and anything may import it. */
    private val sources = listOf("app", "ui", "shared", "ios").map { File(repoRoot, "native/android/$it/src") }

    /** Any write: `x = …`, `x += …`, or the declaration's `x: Long? = …`, but not a comparison. */
    private val write = Regex("""idleLimitOverrideMs\s*(?::[^=]*)?[-+*/]?=(?!=)""")

    /** The one write a shipping file may hold: the declaration starting at null. */
    private val declaration = Regex("""var idleLimitOverrideMs: Long\? = null\s*$""")

    /** `:ios`'s, in KettleApp.kt. */
    private val debugBinaryOnly =
        "if (Platform.isDebugBinary && seconds > 0) " +
            "RunnerHost.idleLimitOverrideMs = seconds.seconds.inWholeMilliseconds"

    private fun writes(file: File) =
        file.readLines().filter {
            write.containsMatchIn(it) &&
                !declaration.containsMatchIn(it) &&
                !(file.name == "KettleApp.kt" && it.trim() == debugBinaryOnly)
        }

    /** `debug`, and the suites: `test`, `androidHostTest`, `iosTest` and their like. */
    private fun neverShips(sourceSet: String) = sourceSet == "debug" || sourceSet.endsWith("test", ignoreCase = true)

    @Test
    fun `only the debug build sets the idle limit override`() {
        val shipping =
            sources.flatMap { root ->
                root
                    .walkTopDown()
                    .filter { it.isFile && it.extension == "kt" }
                    .filterNot { neverShips(it.relativeTo(root).invariantSeparatorsPath.substringBefore('/')) }
                    .flatMap { file -> writes(file).map { "${file.relativeTo(root).path}: ${it.trim()}" } }
            }
        assertEquals(emptyList<String>(), shipping)
        // And the debug receiver is where it's set, so a rename can't leave this test checking nothing.
        assertTrue(
            app.resolve("debug").walkTopDown().any { it.isFile && it.extension == "kt" && writes(it).isNotEmpty() },
        )
    }
}
