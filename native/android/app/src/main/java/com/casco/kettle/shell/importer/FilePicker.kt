package com.casco.kettle.shell.importer

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.casco.kettle.domain.MAX_IMPORT_BYTES
import com.casco.kettle.storage.readAtMost
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * `OpenDocument` as one suspending call: the file's name, size and text, read off the main thread, or
 * why it couldn't be. Any type, as RN's picker: YAML has no MIME type providers agree on, and a filter
 * that greyed the user's own file out would be worse than one that let a photo through to the parser.
 * A process killed behind the picker loses the answer, and the row is tapped again.
 */
@Composable
internal fun rememberFilePicker(activity: Activity): suspend () -> FilePick {
    val waiting = remember { arrayOfNulls<CompletableDeferred<Uri?>>(1) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> waiting[0]?.complete(uri) }
    return remember(launcher) {
        suspend {
            val answer = CompletableDeferred<Uri?>().also { waiting[0] = it }
            try {
                launcher.launch(arrayOf("*/*"))
                answer.await()?.let { activity.readPicked(it) } ?: FilePick.Cancelled
            } catch (e: ActivityNotFoundException) {
                FilePick.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }
}

/**
 * [uri] read as a picked file. The platform's own message on a failure: it says what went wrong, and the
 * screen says at which step.
 */
internal suspend fun Context.readPicked(uri: Uri): FilePick = withContext(Dispatchers.IO) { readOrFail(uri) }

private fun Context.readOrFail(uri: Uri): FilePick =
    try {
        readPick(uri)
    } catch (e: IOException) {
        FilePick.Failed(e.message ?: e.javaClass.simpleName)
    } catch (e: SecurityException) {
        FilePick.Failed(e.message ?: e.javaClass.simpleName)
    }

private fun Context.readPick(uri: Uri): FilePick {
    val (name, size) =
        contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                cursor.getString(0) to if (cursor.isNull(1)) null else cursor.getLong(1)
            } ?: (null to null)
    // Bounded as well as checked: the provider's size is optional, and can be wrong.
    val bytes =
        if (size != null && size > MAX_IMPORT_BYTES) {
            null
        } else {
            val stream = contentResolver.openInputStream(uri) ?: throw IOException(uri.toString())
            stream.use { it.readAtMost(MAX_IMPORT_BYTES) }
        }
    return if (bytes == null) {
        FilePick.TooLarge
    } else {
        FilePick.Picked(name ?: uri.lastPathSegment.orEmpty(), size ?: bytes.size.toLong(), bytes.decodeToString())
    }
}
