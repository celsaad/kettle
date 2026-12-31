package com.casco.kettle.ios

import com.casco.kettle.storage.writeAtomically
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BackStackFileTest {
    private val root = NSTemporaryDirectory() + NSUUID().UUIDString
    private val file = BackStackFile("$root/back-stack")

    @OptIn(ExperimentalForeignApi::class)
    @AfterTest
    fun clear() {
        NSFileManager.defaultManager.removeItemAtPath(root, error = null)
    }

    @Test
    fun `the screens come back as they were kept and once`() {
        val open = listOf("/library?section=exercises", "/exercise?id=pushups")
        file.keep(listOf("/"))
        file.keep(open)
        assertEquals(open, file.take())
        assertNull(file.take())
    }

    @Test
    fun `a file that can't be written or isn't there costs nothing`() {
        assertNull(file.take())
        writeAtomically("$root/taken", "a file, where a folder has to go")
        val refused = BackStackFile("$root/taken/back-stack")
        refused.keep(listOf("/"))
        assertNull(refused.take())
        // A folder in its place is there and can't be read.
        assertNull(BackStackFile(root).take())
    }
}
