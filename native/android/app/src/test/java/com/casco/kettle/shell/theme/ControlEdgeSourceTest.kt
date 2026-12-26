package com.casco.kettle.shell.theme

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * No control edged in `border`, the decorative hairline (#718). It measures 1.22–1.30:1 on every surface,
 * so a control drawn with no fill of its own, or only the surface's, had no visible edge at WCAG 1.4.11's
 * 3:1; its edge is `lineStrong` in the shell and `outline` in the runner. #569 found one such control
 * by eye, and #718 found the same edge across the editors, Import and the runner's keypad, which is why
 * this is a scan: Compose exposes no border colour to Robolectric, so a UI test can't see it.
 *
 * It reads one modifier chain at a time: an edge whose colour names `border` (either branch of an if
 * included), or a `card` with no `edge`, in the same chain as a `clickable`, `selectable` or
 * `toggleable`, with the colour on the edge's own line. What gets past it, the price of a scan over a UI
 * test: an edge on an inner box inside the target (the sheet's ×, Home's gear, the picker's checkbox, the
 * type pill); one behind a helper or held in a val (the runner's `keyFace`, Import's Cancel); a chain
 * whose tap comes in from outside or sits on a child (the picker's row, the override row); a colour
 * wrapped onto the next line; and a text field, which takes no tap modifier at all.
 */
class ControlEdgeSourceTest {
    // An edge in `border`, or a card without an edge of its own, whose default is `border`.
    private val edge =
        Regex("""^\s*\)?\.(?:(?:border|dashedBorder)\(.*[cC]olors\.border\b|card\((?![^)]*\bedge\s*=))""")
    private val interactive = Regex("""\.(?:clickable|combinedClickable|selectable|toggleable)\b""")

    @Test
    fun `no interactive modifier chain draws its edge in border`() {
        val hits =
            File("src/main/java")
                .walkTopDown()
                .filter { it.extension == "kt" }
                .flatMap { file ->
                    val lines = file.readLines()
                    lines.indices
                        .filter { edge.containsMatchIn(lines[it]) }
                        .filter { interactive.containsMatchIn(chain(lines, it)) }
                        .map { "${file.name}:${it + 1}" }
                }.toList()
        assertEquals(emptyList<String>(), hits)
    }

    @Test
    fun `the scan finds an edge in border on a clickable chain`() {
        val lines =
            """
            Box(
                Modifier
                    .heightIn(min = 44.dp)
                    .border(1.dp, colors.border, shape)
                    .clickable(role = Role.Button, onClick = onClick),
            )
            """.trimIndent().lines()
        val at = lines.indexOfFirst { edge.containsMatchIn(it) }
        assertEquals(true, interactive.containsMatchIn(chain(lines, at)))
    }

    @Test
    fun `the scan finds a card left on its hairline on a clickable chain, and passes one given an edge`() {
        val bare =
            listOf("Row(", "    Modifier", "        .card(Radius)", "        .clickable(role = Role.Button) {},", ")")
        val edged = bare.map { it.replace(".card(Radius)", ".card(Radius, edge = colors.lineStrong)") }
        assertEquals(
            true,
            bare.indices.any {
                edge.containsMatchIn(bare[it]) &&
                    interactive.containsMatchIn(chain(bare, it))
            },
        )
        assertEquals(false, edged.any { edge.containsMatchIn(it) })
    }

    @Test
    fun `the scan leaves a card's edge, whose chain takes no taps`() {
        val lines =
            """
            Column(
                Modifier
                    .clip(CardShape)
                    .border(1.dp, colors.border, CardShape)
                    .padding(Spacing.three),
            ) {
                Text(name, Modifier.clickable(role = Role.Button) {})
            }
            """.trimIndent().lines()
        val at = lines.indexOfFirst { edge.containsMatchIn(it) }
        assertEquals(false, interactive.containsMatchIn(chain(lines, at)))
    }

    /**
     * The chain around line [at], as ktlint lays one out: a `.call(` per line at one indent, its arguments
     * deeper. Up to the line that starts it (`Modifier`, `modifier`), down to the first line back at that
     * indent or shallower that doesn't carry the chain on.
     */
    private fun chain(
        lines: List<String>,
        at: Int,
    ): String {
        val indent = lines[at].indentation()
        var start = at
        while (start > 0 && continues(lines[start], indent)) start--
        var end = at
        while (end + 1 < lines.size && continues(lines[end + 1], indent)) end++
        return lines.subList(start, end + 1).joinToString("\n")
    }

    private fun continues(
        line: String,
        indent: Int,
    ): Boolean {
        if (line.isBlank()) return false
        val trimmed = line.trimStart()
        return line.indentation() > indent || listOf(".", ").", "}.").any { trimmed.startsWith(it) }
    }

    private fun String.indentation() = takeWhile { it == ' ' }.length
}
