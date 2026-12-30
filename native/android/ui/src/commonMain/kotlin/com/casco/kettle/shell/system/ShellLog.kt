package com.casco.kettle.shell.system

/**
 * Where code with nobody watching says what went wrong: the platform's log, which the app passes in. The
 * runner's, whose failures cost an effect rather than the session (#297), so a line is all there is of one.
 */
fun interface ShellLog {
    /** [tag] is the part of the app speaking, as logcat files it. */
    fun warn(
        tag: String,
        message: String,
        error: Throwable?,
    )
}

/** [ShellLog.warn] with nothing thrown. */
fun ShellLog.warn(
    tag: String,
    message: String,
) = warn(tag, message, null)
