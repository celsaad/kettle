package com.casco.kettle.ios

import com.casco.kettle.shell.importer.FilePick
import com.casco.kettle.storage.deleteFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSURL

/**
 * A file the reader opened in Kettle, from Files, Mail or AirDrop, from when iOS hands it over to when Import
 * reads it, which a running session can put off (`SharedOpener`). The URL itself is kept, since the leave to
 * read it goes with the object and not with its words. One at a time, as the inbox the screen takes it from.
 * Main thread only.
 *
 * What can't be read where it is arrives as a copy in [inbox], which nobody else would ever clear, so the copy
 * goes once it's read or replaced. No other file is touched.
 */
internal class OpenedFiles(
    private val inbox: String,
    private val readFile: (NSURL) -> FilePick = ::readOutsideFile,
) {
    private var waiting: NSURL? = null

    /** Keeps [url] for [read], which takes the words this returns. */
    fun hold(url: NSURL): String {
        waiting?.takeIf { it.path != url.path }?.let(::dropCopy)
        waiting = url
        return url.absoluteString.orEmpty()
    }

    /** The file held under [uri], once. A screen left before it asked has nobody to tell, as a pick cancelled. */
    suspend fun read(uri: String): FilePick {
        val url = waiting?.takeIf { it.absoluteString == uri } ?: return FilePick.Cancelled
        waiting = null
        // Outside the switch of thread, which a screen already closed never makes.
        return try {
            withContext(Dispatchers.IO) { readFile(url) }
        } finally {
            dropCopy(url)
        }
    }

    private fun dropCopy(url: NSURL) {
        // Resolved on both sides: iOS names the same folder with and without `/private` in front.
        val folder = NSURL.fileURLWithPath(inbox).resolved()
        val copy = url.resolved()
        if (copy.substringBeforeLast('/') == folder) deleteFile(copy)
    }

    private fun NSURL.resolved() =
        checkNotNull(URLByStandardizingPath?.URLByResolvingSymlinksInPath?.path) { "A file has a path" }
}
