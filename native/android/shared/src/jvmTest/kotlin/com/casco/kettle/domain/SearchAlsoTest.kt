package com.casco.kettle.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

/**
 * Library's search by name, then by equipment as the row shows it (#394), and the spans a row draws as
 * the match. The name rules are `conformance/search.yaml`'s; these hold what the second field adds.
 */
class SearchAlsoTest {
    /** A name and its equipment as displayed, the way Library hands both over. */
    private data class Row(
        val name: String,
        val shown: String = "",
    )

    private fun ranked(
        rows: List<Row>,
        query: String,
    ): List<Pair<String, MatchedBy?>> =
        rankByNameThen(rows, query, { it.name }) { it.shown }.map {
            it.item.name to
                it.by
        }

    @Nested
    inner class Ranking {
        private val library =
            listOf(
                Row("Bulgarian Split Squat", "Dumbbell, Bench"),
                Row("Bench Press", "Barbell, Plates, Bench, Rack"),
                Row("Pull-ups", "Pull-up bar"),
                Row("Plank"),
            )

        @Test
        fun `a name match ranks above one found only by its equipment`() {
            assertEquals(
                listOf("Bench Press" to MatchedBy.Name, "Bulgarian Split Squat" to MatchedBy.Also),
                ranked(library, "bench"),
            )
        }

        @Test
        fun `the equipment is matched as displayed, so a translated name finds it`() {
            val pt = listOf(Row("Bench Press", "Barra, Anilhas, Banco, Rack"), Row("Plank"))

            assertEquals(listOf("Bench Press" to MatchedBy.Also), ranked(pt, "banco"))
        }

        /** "pull_up_bar" splits into pull, up and bar by the name rule, which "Pull-up bar" would match. */
        @Test
        fun `a raw key never matches the equipment it names`() {
            assertEquals(emptyList<Pair<String, MatchedBy?>>(), ranked(library, "pull_up_bar"))
        }

        @Test
        fun `the displayed words still match, with their punctuation typed as spaces`() {
            assertEquals(listOf("Pull-ups" to MatchedBy.Name), ranked(library, "pull"))
            assertEquals(listOf("Pull-ups" to MatchedBy.Also), ranked(library, "up bar"))
        }

        @Test
        fun `every word must match within one field`() {
            assertEquals(listOf("Bench Press" to MatchedBy.Also), ranked(library, "barbell rack"))
        }

        @Test
        fun `a blank query keeps everything in order, found by nothing`() {
            assertEquals(library.map { it.name to null }, ranked(library, "  "))
        }

        /** A typo would list the row with nothing on it to mark, so it shows no reason for being there. */
        @Test
        fun `equipment is matched without typo tolerance, which names keep`() {
            val rows = listOf(Row("Goblet Squat", "Dumbbell"), Row("Dumbel Row"))

            assertEquals(listOf("Dumbel Row" to MatchedBy.Name), ranked(rows, "dumbell"))
        }

        @Test
        fun `equipment matches rank among themselves, word starts first`() {
            val rows = listOf(Row("A", "Superband"), Row("B", "Band"))

            assertEquals(listOf("B" to MatchedBy.Also, "A" to MatchedBy.Also), ranked(rows, "band"))
        }
    }

    @Nested
    inner class Spans {
        @Test
        fun `a word start is marked over the inside of a word`() {
            assertEquals(listOf(11..14), matchSpans("Superband, Band", "band", MatchedBy.Also))
        }

        @Test
        fun `each word of the query gets its own span, in the text's order`() {
            assertEquals(listOf(0..6, 9..12), matchSpans("Barbell, Plates", "plat barbell", MatchedBy.Also))
        }

        @Test
        fun `a match inside a word is marked where it falls`() {
            assertEquals(listOf(5..8), matchSpans("Superband", "band", MatchedBy.Also))
        }

        @Test
        fun `a folded accent maps back to the original characters`() {
            assertEquals(listOf(0..5), matchSpans("Flexão de braço", "flexao", MatchedBy.Name))
        }

        /** The match ends on the c, and the cedilla after it is part of the letter, so it's marked too. */
        @Test
        fun `a combining mark after the match stays with its letter`() {
            val decomposed = "Elevac\u0327a\u0303o"

            assertEquals(listOf(0 until 7), matchSpans(decomposed, "elevac", MatchedBy.Name))
        }

        @Test
        fun `a typo matches without a span`() {
            assertEquals(emptyList<IntRange>(), matchSpans("Bulgarian Split Squat", "bulgarain", MatchedBy.Name))
        }
    }
}
