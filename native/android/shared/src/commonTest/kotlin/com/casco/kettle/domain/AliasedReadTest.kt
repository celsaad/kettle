package com.casco.kettle.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Where a schema's read gives up on aliases under keys it knows, which iOS would otherwise be ended by.
 * That it does is the corpus's (`aliases-multiplied-through-known-keys`).
 */
class AliasedReadTest {
    private fun program(weeks: String) = "version: 1\nexercises: []\nworkouts: []\nprograms:\n$weeks"

    private fun aliases(
        name: String,
        count: Int,
    ) = List(count) { "*$name" }.joinToString()

    private fun refused(text: String) = assertIs<ParseResult.SchemaMismatch>(parseLibraryYaml(text))

    /** As large as the loader takes, near enough: what the file writes out is never counted against it. */
    @Test
    fun `a file without aliases is read however many values it holds`() {
        val weeks = (1..100_000).joinToString("") { "- {week: $it,workout: a}\n" }

        assertIs<ParseResult.Ok<Library>>(
            parseLibraryYaml(program("- id: p\n  name: P\n  weeks:\n  ${weeks.trimEnd().replace("\n", "\n  ")}\n")),
        )
    }

    /** The last week is one no check over the weeks could take, left unread as the reader gave up. */
    @Test
    fun `nothing past the limit is checked`() {
        val overrides = "[&o { exercise: a, config: { sets: 1 } }, ${aliases("o", 499)}]"
        val weeks = "[&w { week: 1, workout: a, overrides: $overrides }, ${aliases("w", 499)}, oops]"

        assertEquals(listOf("(root)"), refused(program("  - { id: p, name: P, weeks: $weeks }\n")).paths)
    }

    /** Few values, so only what their refusals write counts them. After a `?`, a key has no length limit. */
    @Test
    fun `a long key refused at every alias to it stops being listed`() {
        val override = "{ exercise: a, config: { ? ${"k".repeat(100_000)} : [] } }"
        val weeks = "[{ week: 1, workout: a, overrides: [&o $override, ${aliases("o", 900)}] }]"

        val refusal = refused(program("  - { id: p, name: P, weeks: $weeks }\n"))

        assertTrue("(root)" in refusal.paths)
        assertTrue(refusal.detail.length < 2 * MAX_YAML_CODE_POINTS, "${refusal.detail.length} characters")
    }

    /** One clash and then the limit: the slots aren't all that is wrong with the file. */
    @Test
    fun `a file given up on isn't refused for its slots alone`() {
        val clash = "{ id: c, name: C, weeks: [{ week: 1, workout: a }, { week: 1, workout: a }] }"
        val overrides = "[&o { exercise: a, config: { sets: 1 } }, ${aliases("o", 499)}]"
        val weeks = "[&w { week: 1, workout: a, overrides: $overrides }, ${aliases("w", 499)}]"

        assertNull(librarySlotClash(program("  - $clash\n  - { id: p, name: P, weeks: $weeks }\n")))
    }

    @Test
    fun `a refusal says where it is apart from the message that quotes the file`() {
        fun at(text: String) = assertIs<ParseResult.InvalidYaml>(parseLibraryYaml(text)).at

        assertEquals(TextPosition(2, 8), at("version: 1\nnotes: @mine\n"))
        assertEquals(TextPosition(2, 1), at("version: 1\nversion: 2\n"))
        assertEquals(TextPosition(3, 1), at("version: 1\nnotes: \"my\nknee\"\n"))
        assertEquals(TextPosition(3, 3), at("a:\n  b: 1\n \tc: 2\n"))
        // Of the whole file, so nowhere in it.
        assertNull(at(""))
    }
}
