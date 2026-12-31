package com.casco.kettle.ios

import com.casco.kettle.shell.files.ContentFiles
import com.casco.kettle.shell.files.LibraryGateLog
import com.casco.kettle.shell.system.ShellLog
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSBundle
import platform.Foundation.NSFileManager
import platform.Foundation.NSLog
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.stringWithContentsOfFile

/** [ContentFiles] in the app's bundle, which Xcode copies the repo's `content/` into as it is. */
@OptIn(ExperimentalForeignApi::class)
internal object BundleContent : ContentFiles {
    private val root = "${NSBundle.mainBundle.resourcePath}/content"

    override fun read(path: String): String =
        checkNotNull(NSString.stringWithContentsOfFile("$root/$path", NSUTF8StringEncoding, null)) {
            "No $path in the bundle's content"
        }

    override fun list(dir: String): List<String> =
        NSFileManager.defaultManager
            .contentsOfDirectoryAtPath("$root/$dir", null)
            .orEmpty()
            .map { it as String }
}

/** The system log, read with Console or `simctl spawn … log`. */
internal object SystemLog : LibraryGateLog, ShellLog {
    override fun info(message: String) = log(message)

    override fun warn(message: String) = log("Warning: $message")

    override fun failed(
        message: String,
        error: Exception,
    ) = log("Error: $message: $error")

    override fun warn(
        tag: String,
        message: String,
        error: Throwable?,
    ) = log("Warning: $tag: $message${if (error == null) "" else ": $error"}")

    // The words are the format, their own `%`s escaped. As an argument to "%@" a Kotlin string crosses as a C
    // one, which NSLog then reads as an object and crashes on.
    fun log(message: String) = NSLog(message.replace("%", "%%"))
}
