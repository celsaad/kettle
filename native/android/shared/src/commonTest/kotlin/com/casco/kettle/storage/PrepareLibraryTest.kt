package com.casco.kettle.storage

import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.MAX_YAML_CODE_POINTS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Instant

/**
 * Native's launch-time read of `exercises.yaml` (#220, #221), RN's `loadLibrary` recovery until the
 * library flip: RN's recovery cases, ported. The repair's own arithmetic is the
 * conformance suite's.
 */
class PrepareLibraryTest : TempDirTest() {
    private val file get() = dir.resolve("exercises.yaml")

    private val seed = Library(1, emptyList(), emptyList(), emptyList())

    private val at = Instant.parse("2026-11-04T12:30:15.042Z")

    private fun prepare() = prepareLibrary(file.path, { seed }) { at }

    private fun libraryWith(
        sets: Int,
        extra: String = "",
    ) = """
        |version: 1
        |exercises:
        |  - id: bench
        |    name: Bench
        |    type: reps
        |    config: { sets: $sets, target_reps_min: 5, rest_sec: 60 }
        |workouts: []
        |programs: []
        |$extra
        """.trimMargin()

    @Test
    fun `a first launch writes the seed`() {
        assertEquals(PreparedLibrary.Seeded, prepare())

        assertEquals(seed, readLibrary(file.path))
    }

    @Test
    fun `leaves a library that reads completely alone`() {
        val text = libraryWith(5)
        file.writeText(text)

        assertEquals(PreparedLibrary.Found, prepare())

        assertEquals(text, file.readText())
        assertEquals(listOf("exercises.yaml"), dir.list())
    }

    @Test
    fun `clamps a library the ceilings refuse rather than replacing it and saves the repair`() {
        file.writeText(libraryWith(200_000))

        assertIs<PreparedLibrary.Repaired>(prepare())

        val bench = readLibrary(file.path)?.exercises?.single()
        assertEquals("Bench", bench?.name)
        assertEquals(500L, (bench?.config as ExerciseConfig.Reps).sets)
        assertEquals(listOf("exercises.yaml"), dir.list())
    }

    // The repair rewrites the raw tree, keys the schema ignores included, which the ordinary parse never
    // walks, so each of these has to be refused by the repair itself: ending the process, they would end
    // every launch with the file still in place.
    private fun assertSetAside(junk: String) {
        val text = libraryWith(200_000, junk)
        file.writeText(text)

        val prepared = prepare() as PreparedLibrary.Reseeded

        assertEquals(text, prepared.quarantined?.let(::readText))
        assertEquals(seed, readLibrary(file.path))
    }

    @Test
    fun `sets aside a library to repair that holds an alias to itself`() = assertSetAside("junk: &a [*a]\n")

    @Test
    fun `sets aside a library to repair that holds an alias bomb`() =
        assertSetAside(
            "j0: &j0 [x]\n" +
                (1..9).joinToString("") { i -> "j$i: &j$i [${List(10) { "*j${i - 1}" }.joinToString()}]\n" },
        )

    // Each clamp copies its exercise whole, so this has to be refused before the first. Red by
    // running out of the test JVM's 512 MB, Gradle's default.
    @Test
    fun `sets aside a library to repair whose one long exercise is listed over and over`() {
        val keys = (1..20_000).joinToString { "k$it: 1" }
        val exercise = "{ id: a, name: A, type: reps, config: { sets: 200000, target_reps_min: 5, $keys } }"
        file.writeText("version: 1\nexercises:\n  - &e $exercise\n" + "  - *e\n".repeat(900) + "workouts: []\n")

        assertIs<PreparedLibrary.Reseeded>(prepare())
    }

    // Few nodes, so only the text they'd write counts them.
    @Test
    fun `sets aside a library to repair that repeats one long text`() =
        assertSetAside("long: &long ${"x".repeat(100_000)}\njunk: [${List(900) { "*long" }.joinToString()}]\n")

    /** The limits are only for what couldn't be written back: aliases, and nesting the loader takes, survive. */
    @Test
    fun `repairs a library with ordinary aliases and the deepest nesting the loader takes`() {
        val deepest = "[".repeat(98) + "x" + "]".repeat(98)
        file.writeText(libraryWith(200_000, "shared: &s { a: 1 }\njunk: [*s, *s]\ndeep: $deepest\n"))

        assertIs<PreparedLibrary.Repaired>(prepare())
    }

    // Read whole, a file this large could exhaust the heap before the parser's cap refused it.
    @Test
    fun `sets a library too large to parse aside unread and reseeds`() {
        file.writeText(libraryWith(5, "notes: ${"x".repeat(4 * MAX_YAML_CODE_POINTS)}\n"))
        val bytes = file.length()

        val prepared = prepare() as PreparedLibrary.Reseeded

        // Set aside by its size, not refused by the parser after a read.
        assertEquals("tooLarge: $bytes bytes", prepared.why)
        assertEquals(bytes, prepared.quarantined?.let(::fileSize))
        assertEquals(seed, readLibrary(file.path))
    }

    @Test
    fun `moves a library broken some other way aside before the seed replaces it`() {
        val text = libraryWith(3, "  - id: broken\n")
        file.writeText(text)

        val prepared = prepare() as PreparedLibrary.Reseeded

        assertEquals(dir.resolve("exercises.invalid-2026-11-04T12-30-15-042Z.yaml").path, prepared.quarantined)
        assertEquals(text, prepared.quarantined?.let(::readText))
        assertEquals(seed, readLibrary(file.path))
    }

    @Test
    fun `quarantines a file that is not YAML at all`() {
        file.writeText("exercises: [unclosed")

        val prepared = prepare() as PreparedLibrary.Reseeded

        assertEquals("exercises: [unclosed", prepared.quarantined?.let(::readText))
    }

    // Logged, and the parser's own message shows the line it stopped at.
    @Test
    fun `says why a library was refused without quoting it`() {
        file.writeText(libraryWith(5, "notes: @my sore knee\n"))
        assertEquals("invalidYaml at line 9, column 8", (prepare() as PreparedLibrary.Reseeded).why)

        val override = "{ exercise: bench, config: { my sore knee: [] } }"
        val week = "{ week: 1, workout: w, overrides: [$override, $override] }"
        file.writeText(
            "version: 1\nexercises: [1, 2, 3, 4]\nworkouts: []\nprograms: [{ id: p, name: P, weeks: [$week] }]\n",
        )
        assertEquals(
            "schemaMismatch: exercises.0, exercises.1, exercises.2, exercises.3, " +
                "programs.0.weeks.0.overrides.0.config and 1 more",
            (prepare() as PreparedLibrary.Reseeded).why,
        )
    }

    @Test
    fun `still reseeds when the rescue itself fails`() {
        file.writeText("exercises: [unclosed")
        // A directory where the rescue's file would go, so its rename can't land.
        dir.resolve("exercises.invalid-2026-11-04T12-30-15-042Z.yaml").resolve("occupied").mkdirs()

        val prepared = prepare() as PreparedLibrary.Reseeded

        assertNull(prepared.quarantined)
        assertEquals(seed, readLibrary(file.path))
    }
}
