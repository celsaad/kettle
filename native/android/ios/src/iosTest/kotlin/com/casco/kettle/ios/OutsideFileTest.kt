package com.casco.kettle.ios

import com.casco.kettle.domain.MAX_IMPORT_BYTES
import com.casco.kettle.shell.importer.FilePick
import com.casco.kettle.storage.fileExists
import com.casco.kettle.storage.writeAtomically
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.posix.mkfifo
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * What Kettle makes of a file from outside it: read whole or refused, and the copy iOS made for it gone after.
 * Without iOS's file coordinator, whose service these tests' bare process has none of: a read through it is
 * checked by hand.
 */
class OutsideFileTest {
    private val root = NSTemporaryDirectory() + NSUUID().UUIDString
    private val inbox = "$root/Inbox"
    private val opened = OpenedFiles(inbox, ::readAtMost)

    @OptIn(ExperimentalForeignApi::class)
    @AfterTest
    fun clear() {
        NSFileManager.defaultManager.removeItemAtPath(root, error = null)
    }

    private fun file(
        path: String,
        text: String = "version: 1\n",
    ): NSURL {
        writeAtomically(path, text)
        return NSURL.fileURLWithPath(path)
    }

    private fun open(url: NSURL) = runBlocking { opened.read(opened.hold(url)) }

    @Test
    fun `a file comes with its name and size and its text`() {
        val text = "version: 1 # Olá, 腕立て\n"
        assertEquals(
            FilePick.Picked("腕立て 1.yaml", text.encodeToByteArray().size.toLong(), text),
            readAtMost(file("$root/腕立て 1.yaml", text)),
        )
    }

    @Test
    fun `a file at the limit is read and one byte past it is refused`() {
        assertIs<FilePick.Picked>(readAtMost(file("$root/full.yaml", "a".repeat(MAX_IMPORT_BYTES))))
        assertEquals(FilePick.TooLarge, readAtMost(file("$root/over.yaml", "a".repeat(MAX_IMPORT_BYTES + 1))))
    }

    @Test
    fun `an empty file is a file`() {
        assertEquals(FilePick.Picked("empty.yaml", 0, ""), readAtMost(file("$root/empty.yaml", "")))
    }

    @Test
    fun `a file that is gone and a folder are each refused with a reason`() {
        val gone = assertIs<FilePick.Failed>(readAtMost(NSURL.fileURLWithPath("$root/gone.yaml")))
        assertTrue(gone.detail.isNotBlank())

        file("$root/folder.yaml/inside.yaml")
        val folder = assertIs<FilePick.Failed>(readAtMost(NSURL.fileURLWithPath("$root/folder.yaml")))
        assertTrue(folder.detail.isNotBlank())
    }

    @OptIn(ExperimentalForeignApi::class)
    @Test
    fun `a file that says it is too large or is no file is refused unread`() {
        fun refusal(path: String) = refusedAs(NSURL.fileURLWithPath(path).resourceValuesForKeys(DECLARED, error = null))

        file("$root/full.yaml", "a".repeat(MAX_IMPORT_BYTES))
        file("$root/over.yaml", "a".repeat(MAX_IMPORT_BYTES + 1))
        mkfifo("$root/pipe.yaml", 0x1b6u)
        assertNull(refusal("$root/full.yaml"))
        assertEquals(FilePick.TooLarge, refusal("$root/over.yaml"))
        assertTrue(assertIs<FilePick.Failed>(refusal("$root/pipe.yaml")).detail.isNotBlank())
        assertNull(refusal("$root/gone.yaml"))
    }

    @Test
    fun `the copy goes by either of the inbox's names`() {
        file("$inbox/plan.yaml")
        assertIs<FilePick.Picked>(open(NSURL.fileURLWithPath("/private$inbox/plan.yaml")))
        assertFalse(fileExists("$inbox/plan.yaml"))
    }

    @Test
    fun `the copy iOS made goes once it is read`() {
        assertIs<FilePick.Picked>(open(file("$inbox/plan.yaml")))
        assertFalse(fileExists("$inbox/plan.yaml"))
    }

    @Test
    fun `a file opened where it is stays`() {
        assertIs<FilePick.Picked>(open(file("$root/plan.yaml")))
        assertTrue(fileExists("$root/plan.yaml"))
    }

    @Test
    fun `a file under a folder of the inbox stays`() {
        assertIs<FilePick.Picked>(open(file("$inbox/kept/plan.yaml")))
        assertTrue(fileExists("$inbox/kept/plan.yaml"))
    }

    @Test
    fun `a file opened over one still waiting takes its place and its copy goes`() {
        val first = opened.hold(file("$inbox/first.yaml"))
        val second = opened.hold(file("$inbox/second.yaml", "second"))

        assertFalse(fileExists("$inbox/first.yaml"))
        assertEquals(FilePick.Cancelled, runBlocking { opened.read(first) })
        assertEquals(FilePick.Picked("second.yaml", 6, "second"), runBlocking { opened.read(second) })
    }

    @Test
    fun `the same copy opened twice is still there to read`() {
        opened.hold(file("$inbox/plan.yaml"))
        assertIs<FilePick.Picked>(open(NSURL.fileURLWithPath("$inbox/plan.yaml")))
    }

    @Test
    fun `a file is read once`() {
        val uri = opened.hold(file("$root/plan.yaml"))
        assertIs<FilePick.Picked>(runBlocking { opened.read(uri) })
        assertEquals(FilePick.Cancelled, runBlocking { opened.read(uri) })
    }
}
