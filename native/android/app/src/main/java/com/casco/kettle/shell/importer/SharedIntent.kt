package com.casco.kettle.shell.importer

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.core.net.toUri

/**
 * The library in [this] intent, by the manifest's filters: `SEND` of `text/plain`, its stream or else
 * its text, and `VIEW` of a file typed as text or YAML. Not `application/octet-stream`, which `.yaml`
 * often arrives as: filtering on it would list Kettle for every binary file, so such a file goes through
 * Import's own picker. Null for anything else, a `kettle://` link included, and for an intent Recents
 * replays, which would import the same thing again.
 *
 * The launcher alias is exported, so an app can name it and skip the filters: a file is only ever a
 * `content:` URI ([fileUri]). An app naming it can open Import on any file, a picture say; the read is
 * bounded and off the main thread, and the parser refuses it.
 */
fun Intent.sharedLibrary(ownAuthority: String? = null): SharedLibrary? {
    val replayed = flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
    return when {
        replayed -> null
        action == Intent.ACTION_SEND && type?.lowercase() == SHARED_TEXT_TYPE -> sentLibrary(ownAuthority)
        action == Intent.ACTION_VIEW -> viewedLibrary(ownAuthority)
        else -> null
    }
}

/**
 * A `SEND`'s stream, else its text: a file shared from Files comes as a stream, and some apps put a
 * caption or the file's name in the text beside it, which reviewed instead would be refused. Read as a
 * `CharSequence`, since a styled one comes back null as a `String`.
 */
private fun Intent.sentLibrary(ownAuthority: String?): SharedLibrary? {
    val stream = IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java)
    fileUri(stream, ownAuthority)?.let { return SharedLibrary.File(it.toString()) }
    val text = getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
    return if (text.isNullOrBlank()) null else SharedLibrary.Text(text)
}

/**
 * A `VIEW` with no type in it is one the system matched on the provider's own type, which it leaves out
 * of the intent: asking the provider again, on the main thread, let a slow one stall the app (#569). An
 * explicit type is still held to the manifest's.
 */
private fun Intent.viewedLibrary(ownAuthority: String?): SharedLibrary? {
    val uri = fileUri(data, ownAuthority) ?: return null
    return if (type == null || type?.lowercase() in VIEWED_TYPES) SharedLibrary.File(uri.toString()) else null
}

/**
 * [uri] when it's another app's `content:` file: a `file:` path or `android.resource:` would be read
 * with Kettle's own access, a private file of its own included, and so would Kettle's own provider, which
 * no other app can be granted, so only a forged intent names it. Checked as parsed from its text, since that
 * is how it's read (`readShared`): an opaque URI has no authority until then.
 */
private fun fileUri(
    uri: Uri?,
    ownAuthority: String?,
): Uri? =
    uri?.toString()?.toUri()?.takeIf {
        // A user id before the authority, `0@…`, is stripped before the provider is found.
        it.scheme == ContentResolver.SCHEME_CONTENT && it.authority?.substringAfterLast('@') != ownAuthority
    }

/** Taken off [this] intent, so an activity made again with it doesn't import it twice. */
fun Intent.forgetSharedLibrary() {
    action = null
    data = null
    removeExtra(Intent.EXTRA_TEXT)
    removeExtra(Intent.EXTRA_STREAM)
}

private const val SHARED_TEXT_TYPE = "text/plain"

/** The manifest's `VIEW` types: `.yaml` has no registered one, so each that providers use. */
internal val VIEWED_TYPES = setOf("text/plain", "application/x-yaml", "application/yaml", "text/yaml")
