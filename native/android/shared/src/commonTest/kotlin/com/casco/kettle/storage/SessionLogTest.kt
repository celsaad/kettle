package com.casco.kettle.storage

import com.casco.kettle.domain.SessionLog
import kotlin.test.Test
import kotlin.test.assertEquals

/** The disk's side of `SessionLog`'s reading. What a file means is the corpus's. */
class SessionLogTest : TempDirTest() {
    private fun session(
        id: String,
        startedAt: String,
    ) = "version: 1\nid: $id\nworkout: w\nstarted_at: $startedAt\nended_at: null\nentries: []\n"

    private fun write(
        name: String,
        text: String,
    ) = dir.resolve(name).writeText(text)

    @Test
    fun `every session file is read newest first`() {
        write("a.yaml", session("a", "2026-10-01T08:00:00.000Z"))
        write("c.yaml", session("c", "2026-10-03T08:00:00.000Z"))
        write("b.yaml", session("b", "2026-10-02T08:00:00.000Z"))

        assertEquals(listOf("c", "b", "a"), readSessionLog(dir.path).sessions.map { it.id })
    }

    @Test
    fun `a file that can't be read is named among the errors and the rest still are`() {
        write("good.yaml", session("good", "2026-10-01T08:00:00.000Z"))
        write("broken.yaml", "version: [\n")
        write("wrong.yaml", "version: 1\nid: wrong\n")

        val log = readSessionLog(dir.path)

        assertEquals(listOf("good"), log.sessions.map { it.id })
        assertEquals(
            listOf("broken.yaml (invalidYaml)", "wrong.yaml (schemaMismatch)"),
            log.errors.map { it.substringBefore(":") },
        )
    }

    /**
     * What an interrupted `tar -xf` leaves on an emulator killed before writeback (#333): every file
     * there and zero bytes long. Each one is an error History names, never a crash or a lost neighbour.
     */
    @Test
    fun `an empty file is named among the errors and the rest still are`() {
        write("a.yaml", session("a", "2026-10-01T08:00:00.000Z"))
        write("empty.yaml", "")
        write("b.yaml", session("b", "2026-10-02T08:00:00.000Z"))

        val log = readSessionLog(dir.path)

        assertEquals(listOf("b", "a"), log.sessions.map { it.id })
        assertEquals(listOf("empty.yaml (invalidYaml)"), log.errors.map { it.substringBefore(":") })
    }

    @Test
    fun `only yaml files are sessions`() {
        write("a.yaml", session("a", "2026-10-01T08:00:00.000Z"))
        write("notes.txt", "not a session")
        dir.resolve("folder.yaml").mkdirs()

        val log = readSessionLog(dir.path)

        assertEquals(listOf("a"), log.sessions.map { it.id })
        assertEquals(emptyList<String>(), log.errors)
    }

    /** RN creates the folder on its first storage call, which a native read can beat on a first launch. */
    @Test
    fun `no folder yet is an empty log`() {
        assertEquals(SessionLog.Empty, readSessionLog(dir.resolve("sessions").path))
    }

    @Test
    fun `sessions that started together come out in file-name order and so do the errors`() {
        write("b.yaml", session("b", "2026-10-01T08:00:00.000Z"))
        write("a.yaml", session("a", "2026-10-01T08:00:00.000Z"))
        write("a-b.yaml", session("a-b", "2026-10-01T08:00:00.000Z"))
        write("z.yaml", "version: [\n")
        write("m.yaml", "version: [\n")

        val log = readSessionLog(dir.path)

        // By name, "a-b.yaml" sorts before "a.yaml", though the id "a" sorts before "a-b".
        assertEquals(listOf("a-b", "a", "b"), log.sessions.map { it.id })
        assertEquals(listOf("m.yaml", "z.yaml"), log.errors.map { it.substringBefore(" ") })
        assertEquals(listOf("a-b.yaml", "a.yaml", "b.yaml"), log.files)
    }
}
