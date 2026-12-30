package com.casco.kettle.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [dumpLoadedYaml]'s limits one at a time, each past what only it stops. What the launch does with a
 * file past them is `PrepareLibraryTest`'s.
 */
class WriteLimitTest {
    private fun loaded(text: String) = (loadYaml(text) as YamlLoad.Loaded).value

    private fun aliases(count: Int) = List(count) { "*a" }.joinToString()

    @Test
    fun `an alias to itself is past the depth`() = assertFalse(isWritable(loaded("junk: &a [*a]\n")))

    @Test
    fun `a bomb of empty lists is past the nodes`() =
        assertFalse(isWritable(loaded("a: &a [${List(500) { "[]" }.joinToString()}]\njunk: [${aliases(900)}]\n")))

    @Test
    fun `one long text repeated is past the text and not the nodes`() {
        val tree = loaded("a: &a ${"x".repeat(5_000)}\njunk: [${aliases(900)}]\n")

        assertTrue(isWritable(tree))
        assertNull(dumpLoadedYaml(tree))
    }

    /** Folded a word or so to a line, each indented as deep as it sits: far more than the words themselves. */
    @Test
    fun `short words folded deep down are past the text`() {
        val tree = loaded("a: &a ${"[".repeat(90)}\"${"a ".repeat(2_000)}\"${"]".repeat(90)}\njunk: [${aliases(20)}]\n")

        assertTrue(isWritable(tree))
        assertNull(dumpLoadedYaml(tree))
    }

    @Test
    fun `a file without tricks is written`() {
        val exercise = "  - { id: bench, name: Bench press, type: reps, config: { sets: 5, target_reps_min: 5 } }\n"

        assertNotNull(dumpLoadedYaml(loaded("version: 1\nexercises:\n${exercise.repeat(1_000)}")))
    }
}
