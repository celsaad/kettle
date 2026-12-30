package com.casco.kettle.shell.export

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import com.casco.kettle.domain.HISTORY_BACKUP_NAME
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.isoInstant
import com.casco.kettle.domain.serializeSessionArchiveYaml
import com.casco.kettle.shell.files.StoragePaths
import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.storage.sessionFile
import com.casco.kettle.storage.writeAtomically
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.settings_shareHistoryTitle
import com.casco.kettle.ui.res.settings_shareLibraryTitle
import com.casco.kettle.ui.res.settings_shareSessionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** [FileShare] through Android's share sheet, a file at a time from [paths] by the shell's own provider. */
class SheetFileShare(
    private val activity: Activity,
    private val paths: StoragePaths,
) : FileShare {
    override fun library(): String? =
        share(File(paths.library), Strings().getString(Res.string.settings_shareLibraryTitle))

    /** The file [sessionFile] names, which refuses an id that would reach outside the log. */
    override fun session(id: String): String? {
        val file =
            try {
                File(sessionFile(paths.sessions, id))
            } catch (error: IOException) {
                return error.reason()
            }
        return share(file, Strings().getString(Res.string.settings_shareSessionTitle, id))
    }

    /**
     * Writes [sessions] as one archive under the cache, replaced each time, and shares that: a whole log
     * can't arrive as the directory it's kept in.
     */
    override suspend fun history(sessions: List<Session>): String? {
        val file = File(activity.cacheDir, "$EXPORTS/$HISTORY_BACKUP_NAME")
        try {
            withContext(Dispatchers.IO) {
                writeAtomically(
                    file.path,
                    serializeSessionArchiveYaml(sessions, isoInstant(System.currentTimeMillis())),
                )
            }
        } catch (error: IOException) {
            return error.reason()
        }
        return share(file, Strings().getString(Res.string.settings_shareHistoryTitle))
    }

    /**
     * `application/x-yaml`, as RN's. The chooser's title is translated, since Android shows it; the
     * session id in it is user data, interpolated.
     */
    private fun share(
        file: File,
        title: String,
    ): String? =
        try {
            if (!file.exists()) throw FileNotFoundException(file.name)
            val uri = FileProvider.getUriForFile(activity, "${activity.packageName}$AUTHORITY", file)
            val send =
                Intent(Intent.ACTION_SEND).apply {
                    type = YAML_MIME_TYPE
                    putExtra(Intent.EXTRA_STREAM, uri)
                    // The clip as well as the extra: the grant reaches the app chosen through it.
                    clipData = ClipData.newRawUri(file.name, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            activity.startActivity(Intent.createChooser(send, title))
            null
        } catch (error: FileNotFoundException) {
            error.reason()
        } catch (error: ActivityNotFoundException) {
            error.reason()
        } catch (error: IllegalArgumentException) {
            // getUriForFile's refusal of a path outside res/xml/shared_files.xml.
            error.reason()
        }

    override fun logRefused(reason: String?) {
        if (reason != null) Log.w("FileShare", "The share sheet didn't open: $reason")
    }

    private companion object {
        /** The manifest's `ShellFileProvider` authority, after the package name. */
        const val AUTHORITY = ".shell.files"
        const val EXPORTS = "exports"
    }
}

/** What both the share and the backup folder call a library or an archive: RN's, kept. */
internal const val YAML_MIME_TYPE = "application/x-yaml"

/** The reason to show for [this], which a platform exception doesn't always carry as a message. */
private fun Throwable.reason() = message ?: toString()

/**
 * The shell's own, so its paths and authority can't collide with a library's provider in the merged
 * manifest, which keys providers by class name. Its paths are the manifest's meta-data, not a
 * constructor argument: `getUriForFile` finds them by authority, and never asks the instance.
 */
class ShellFileProvider : FileProvider()
