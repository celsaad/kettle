package com.casco.kettle.shell.system

import androidx.compose.runtime.staticCompositionLocalOf

/** What a screen asks of the system around it, which the app passes in ([LocalSystemActions]). */
interface SystemActions {
    /** [text] onto the clipboard; false where it refused, so a control never claims a copy that didn't happen. */
    fun copy(text: String): Boolean

    /** The clipboard's text, blank when it holds none, or null where it refused to be read. */
    fun readClipboard(): String?

    /** Tells a screen reader a copy landed, in [words], where the system doesn't announce copies itself. */
    fun confirmCopy(words: String)

    /** [text] handed to the share sheet, as text rather than a file; false where no sheet could open. */
    fun shareText(text: String): Boolean

    /** Opens [url]; false where nothing on the device does, and the caller falls back to copying it. */
    fun openLink(url: String): Boolean

    /** [words] shown over whatever screen is up, for a notice whose own screen has closed. */
    fun notify(words: String)
}

/** The app's [SystemActions]. A screen that reads it can't be shown without them. */
val LocalSystemActions = staticCompositionLocalOf<SystemActions> { error("No SystemActions: the shell provides them") }
