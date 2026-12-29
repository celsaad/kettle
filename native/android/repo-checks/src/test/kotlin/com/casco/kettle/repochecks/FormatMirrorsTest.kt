package com.casco.kettle.repochecks

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The format has hand-maintained mirrors beside `content/library-schema.json`, and the samples
 * test covers only their samples. Their type tables were checked by eye, which failed the first time
 * it mattered: the published reference shipped with `emom` taking `rounds` instead of
 * `total_minutes` and `amrap` missing its required `time_cap_sec`, plausible enough to read as right
 * and refused on import. So each table is parsed and diffed against the schema file's config fields:
 * their names, whether each is optional, and whether it takes whole numbers only (`int`), which the
 * published page once claimed of a `rest_sec` that takes any number. Ranges, units and prose are
 * still the author's.
 *
 * The product plan's type table names fields in prose ("work sec, rest sec") rather than as the
 * format spells them, so it isn't a mirror this can read.
 */
class FormatMirrorsTest {
    /**
     * A config field as a mirror states it. Each type's fields are a list sorted by name, not a set, so
     * a row pasted twice into a table is a difference rather than a duplicate the set swallows.
     */
    private data class Field(
        val name: String,
        val optional: Boolean,
        val whole: Boolean,
    )

    /** Each exercise type's config fields, from the schema file the assistant brief carries. */
    private val expected: Map<String, List<Field>> =
        Json
            .parseToJsonElement(repoText("content/library-schema.json"))
            .jsonObject
            .path("properties", "exercises", "items")
            .getValue("oneOf")
            .jsonArray
            .associate { option ->
                val properties = option.jsonObject.path("properties")
                val config = properties.path("config")
                val required =
                    config["required"]
                        ?.jsonArray
                        ?.map { it.jsonPrimitive.content }
                        .orEmpty()
                        .toSet()
                val fields = config["properties"]?.jsonObject.orEmpty()
                properties
                    .path("type")
                    .getValue("const")
                    .jsonPrimitive.content to
                    fields
                        .map { (name, schema) ->
                            val type =
                                schema.jsonObject
                                    .getValue("type")
                                    .jsonPrimitive.content
                            Field(name, name !in required, type == "integer")
                        }.sortedBy { it.name }
            }

    private fun JsonObject.path(vararg keys: String): JsonObject =
        keys.fold(this) { node, key -> node.getValue(key).jsonObject }

    /**
     * The markdown mirror is a row per type: `` | `emom` | `interval_sec` (>0), … | notes | ``. Fields
     * are read from the second cell only, since the notes cell backticks field names in prose, and a
     * field is `` `name` `` followed by its parenthesised constraints, which keeps the
     * `` ≥ `target_reps_min` `` inside another field's constraints from reading as a field.
     */
    private fun markdown(): Map<String, List<Field>> {
        val found = LinkedHashMap<String, List<Field>>()
        for (line in repoText("docs/authoring-exercises-yaml.md").lines()) {
            val cells = line.split('|')
            val type = cells.getOrNull(1)?.trim()?.replace("`", "")
            if (cells.size < MIN_ROW_CELLS || type !in expected || type in found) continue
            found[type!!] =
                Regex("""`([a-z_]+)`\s*\(([^)]*)\)""")
                    .findAll(cells[2])
                    .map { field(it.groupValues[1], it.groupValues[2]) }
                    .sortedBy { it.name }
                    .toList()
        }
        return found
    }

    /**
     * The site mirror is an `<h3>type</h3>` per type, then a table whose first column is the field.
     * Only a row's first `<code>` is its field, since the meaning column cites others. Each section is
     * cut at its first `</table>`: without that, the last type absorbs every table below it (circuits,
     * programs) and reports their columns as its own config, which is how the parser first failed, and
     * quietly enough to pass for a documentation bug.
     */
    private fun site(): Map<String, List<Field>> =
        repoText("site/format.html")
            .split("<h3>")
            .drop(1)
            .map { it.substringBefore("</h3>").trim() to it }
            .filter { (type, section) -> type in expected && "<table" in section }
            .map { (type, section) ->
                type to section.substring(section.indexOf("<table"), section.indexOf("</table>"))
            }.filter { (_, table) -> "<th>config field</th>" in table }
            .distinctBy { (type, _) -> type }
            .associate { (type, table) -> type to configFields(table) }

    /** A field as its mirror words it: both say `optional`, and `int` for a whole number. */
    private fun field(
        name: String,
        constraints: String,
    ) = Field(name, "optional" in constraints, WHOLE.containsMatchIn(constraints))

    /** A row's field is its first cell's `<code>`, and its second cell is what the page says of it. */
    private fun configFields(table: String): List<Field> =
        TABLE_ROW
            .findAll(table)
            .mapNotNull { row ->
                val cells = TABLE_CELL.findAll(row.groupValues[1]).map { it.groupValues[1] }.toList()
                val name = cells.firstOrNull()?.let { FIELD_CODE.find(it)?.groupValues?.get(1) }
                name?.let { field(it, cells.getOrElse(1) { "" }) }
            }.sortedBy { it.name }
            .toList()

    @Test
    fun `reads every exercise type from the schema file`() {
        // Both diffs below compare whole maps, so an empty read would make them agree with an empty page.
        assertEquals(EXERCISE_TYPES, expected.keys.size)
    }

    @Test
    fun `the authoring reference states every type's config fields as the schema does`() {
        // Compared whole: a type the parser stopped finding shows up as a missing key, not a pass.
        assertEquals(expected, markdown())
    }

    @Test
    fun `the published format page states every type's config fields as the schema does`() {
        assertEquals(expected, site())
    }

    /**
     * Each mirror lists the known equipment (#393) as the vocabulary file has it, in its order: the
     * list an author copies a spelling from, so a key renamed in the file and not on the page is a
     * spelling the page teaches and the app reads as the author's own words, untranslated.
     */
    @Test
    fun `every mirror lists the known equipment as the vocabulary file does`() {
        val listed =
            mapOf(
                "site/format.html" to
                    INLINE_CODE
                        .findAll(
                            repoText("site/format.html")
                                .substringAfter("<p data-known-equipment>")
                                .substringBefore("</p>"),
                        ).map { it.groupValues[1] }
                        .toList(),
                "docs/authoring-exercises-yaml.md" to
                    markdownKeys("docs/authoring-exercises-yaml.md", "<!-- known-equipment -->"),
                "docs/product-plan.md" to
                    markdownKeys("docs/product-plan.md", "The known items are `content/equipment.json`'s:"),
                // The assistant brief carries the schema file whole, so its description is what steers an
                // assistant's spelling toward known items.
                "content/library-schema.json" to
                    schemaEquipment()
                        .getValue("description")
                        .jsonPrimitive.content
                        .substringAfter("Known items: ")
                        .removeSuffix(".")
                        .split(", "),
            )
        assertTrue(vocabulary.isNotEmpty())
        assertEquals(listed.mapValues { vocabulary }, listed)
    }

    /** The schema file's one statement of `equipment`, which every exercise type refers to. */
    private fun schemaEquipment(): JsonObject {
        val schema = Json.parseToJsonElement(repoText("content/library-schema.json")).jsonObject
        val ref = "#/\$defs/equipment"
        val refs =
            schema
                .path("properties", "exercises", "items")
                .getValue("oneOf")
                .jsonArray
                .map {
                    it.jsonObject
                        .path("properties", "equipment")
                        .getValue("\$ref")
                        .jsonPrimitive.content
                }
        assertEquals(List(EXERCISE_TYPES) { ref }, refs)
        return schema.path("\$defs", "equipment")
    }

    /** The backticked keys on the lines after [anchor]'s, up to the first that isn't one. */
    private fun markdownKeys(
        path: String,
        anchor: String,
    ): List<String> =
        repoText(path)
            .substringAfter(anchor)
            .lines()
            .drop(1)
            .takeWhile { it.trim().startsWith('`') }
            .flatMap { line -> Regex("`([^`]+)`").findAll(line).map { it.groupValues[1] } }

    private companion object {
        val INLINE_CODE = Regex("""<code class="inl">([^<]+)</code>""")

        /** `| type | fields | notes |` splits into five, both ends empty. */
        const val MIN_ROW_CELLS = 4

        /** How many types the format has, also what the seed demonstrates (`ShippedSeedTest`). */
        const val EXERCISE_TYPES = 9
        val WHOLE = Regex("""\bint\b""")
        val TABLE_ROW = Regex("""<tr>([\s\S]*?)</tr>""")
        val TABLE_CELL = Regex("""<td>([\s\S]*?)</td>""")
        val FIELD_CODE = Regex("<code>([a-z_]+)</code>")
    }
}
