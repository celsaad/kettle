package com.casco.kettle.ios

import com.casco.kettle.storage.IOException
import com.casco.kettle.storage.deleteFile
import com.casco.kettle.storage.fileExists
import com.casco.kettle.storage.readText
import com.casco.kettle.storage.writeAtomically

/**
 * The screens that were open, at [path], for when iOS ends Kettle in the background (#772): a route a line, as
 * `Navigator.saved` has them. Losing them costs a tap or two, so a failure is logged and no more.
 *
 * A file of Kettle's rather than iOS's own scene storage, which lost them every time the scene was a new one: on
 * the first run, and on the first after the reader swiped Kettle away. iOS doesn't say whether it or the reader
 * ended the app, so unlike Android's, these come back after a swipe too.
 */
internal class BackStackFile(
    private val path: String,
) {
    fun keep(routes: List<String>) = unlessRefused { writeAtomically(path, routes.joinToString("\n")) } ?: Unit

    /**
     * Gone once read, so a screen that couldn't be shown again without a crash is only tried once: none come
     * back while the file won't go.
     */
    fun take(): List<String>? =
        unlessRefused {
            if (!fileExists(path)) return null
            readText(path).split('\n').takeIf { deleteFile(path) }
        }

    private inline fun <T> unlessRefused(act: () -> T): T? =
        try {
            act()
        } catch (refused: IOException) {
            SystemLog.log("The open screens' file failed: ${refused.message}")
            null
        }
}
