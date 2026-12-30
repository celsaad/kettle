package com.casco.kettle.ios

import com.casco.kettle.shell.files.StoragePaths
import com.casco.kettle.storage.readText
import com.casco.kettle.storage.sessionFile
import com.casco.kettle.storage.writeAtomically
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import platform.Foundation.lastPathComponent
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** What each export hands the share sheet, and why one doesn't. The sheet itself is iOS's, driven by hand. */
class ShareSheetTest {
    private val root = NSTemporaryDirectory() + NSUUID().UUIDString
    private val paths = StoragePaths(root)
    private val shown = mutableListOf<String?>()
    private var shows = true
    private val share =
        ShareSheet(paths, exports = "$root/exports") {
            shown += it.lastPathComponent
            shows
        }

    @OptIn(ExperimentalForeignApi::class)
    @AfterTest
    fun clear() {
        NSFileManager.defaultManager.removeItemAtPath(root, error = null)
    }

    @Test
    fun `the library goes as its own file and says which is missing`() {
        assertEquals("exercises.yaml", share.library())
        assertEquals(emptyList(), shown)

        writeAtomically(paths.library, "version: 1\n")
        assertNull(share.library())
        assertEquals(listOf<String?>("exercises.yaml"), shown)
    }

    @Test
    fun `a session goes as its own file`() {
        writeAtomically(sessionFile(paths.sessions, "one"), "id: one\n")
        assertNull(share.session("one"))
        assertEquals(listOf<String?>(sessionFile(paths.sessions, "one").substringAfterLast('/')), shown)
    }

    @Test
    fun `a session's id never names a file outside the log`() {
        writeAtomically(paths.library, "version: 1\n")
        assertNotNull(share.session("../exercises"))
        assertEquals(emptyList(), shown)
    }

    @Test
    fun `the log goes as one archive made again each time`() {
        writeAtomically("$root/exports/kettle-history.yaml", "the last one")
        assertNull(runBlocking { share.history(emptyList()) })
        assertContains(readText("$root/exports/kettle-history.yaml"), "sessions")
        assertEquals(listOf<String?>("kettle-history.yaml"), shown)
    }

    @Test
    fun `a sheet that couldn't open is a reason and not a success`() {
        shows = false
        writeAtomically(paths.library, "version: 1\n")
        assertNotNull(share.library())
    }
}
