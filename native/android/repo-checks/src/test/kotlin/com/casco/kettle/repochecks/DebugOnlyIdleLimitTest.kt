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
 */
class DebugOnlyIdleLimitTest {
    private val app = File(repoRoot, "native/android/app/src")

    /** Any write: `x = …`, `x += …`, or the declaration's `x: Long? = …`, but not a comparison. */
    private val write = Regex("""idleLimitOverrideMs\s*(?::[^=]*)?[-+*/]?=(?!=)""")

    /** The one write a shipping file may hold: the declaration starting at null. */
    private val declaration = Regex("""var idleLimitOverrideMs: Long\? = null\s*$""")

    private fun writes(file: File) =
        file.readLines().filter {
            write.containsMatchIn(it) &&
                !declaration.containsMatchIn(it)
        }

    @Test
    fun `only the debug build sets the idle limit override`() {
        val shipping =
            app
                .walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .filterNot {
                    it.relativeTo(app).path.let { path ->
                        path.startsWith("debug") || path.startsWith("test")
                    }
                }.flatMap { file -> writes(file).map { "${file.relativeTo(app).path}: ${it.trim()}" } }
                .toList()
        assertEquals(emptyList<String>(), shipping)
        // And the debug receiver is where it's set, so a rename can't leave this test checking nothing.
        assertTrue(
            app.resolve("debug").walkTopDown().any { it.isFile && it.extension == "kt" && writes(it).isNotEmpty() },
        )
    }
}
