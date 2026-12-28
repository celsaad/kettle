package com.casco.kettle.repochecks

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * The short idle limit session-check sets (#744) can only be set from the debug build: RunnerHost holds it
 * in every build, so a release build ending a user's session after 20 seconds is one stray assignment
 * away. Only `src/debug`, where the RunnerCommandReceiver lives and which no release build compiles, may
 * assign it; a test may too, as tests never ship.
 */
class DebugOnlyIdleLimitTest {
    private val app = File(repoRoot, "native/android/app/src")

    private val assignment = Regex("""idleLimitOverrideMs\s*=(?!=)""")

    @Test
    fun `only the debug build assigns the idle limit override`() {
        val shipping =
            app
                .walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .filterNot {
                    it.relativeTo(app).path.let { path ->
                        path.startsWith("debug") || path.startsWith("test")
                    }
                }.filter { file ->
                    file.readLines().any {
                        assignment.containsMatchIn(it) &&
                            !it.trimStart().startsWith("@Volatile")
                    }
                }.map { it.relativeTo(app).path }
                .toList()
        assertEquals(emptyList<String>(), shipping)
        // And the debug receiver is where it's set, so a rename can't leave this test checking nothing.
        assertTrue(app.resolve("debug").walkTopDown().any { it.isFile && it.readText().contains(assignment) })
    }
}
