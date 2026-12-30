package com.casco.kettle.ios

import com.casco.kettle.domain.MAX_IMPORT_BYTES
import com.casco.kettle.shell.importer.FilePick
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.Foundation.NSCocoaErrorDomain
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSFileCoordinator
import platform.Foundation.NSFileCoordinatorReadingImmediatelyAvailableMetadataOnly
import platform.Foundation.NSFileCoordinatorReadingWithoutChanges
import platform.Foundation.NSFileHandle
import platform.Foundation.NSFileReadUnknownError
import platform.Foundation.NSURL
import platform.Foundation.NSURLFileSizeKey
import platform.Foundation.NSURLIsRegularFileKey
import platform.Foundation.fileHandleForReadingFromURL
import platform.Foundation.lastPathComponent
import platform.Foundation.promisedItemResourceValuesForKeys
import platform.posix.memcpy

/**
 * [url], a file of the reader's from outside the app, read whole or refused ([readAtMost]), and only ever read.
 * Blocks while iCloud fetches one that isn't on the phone, so never on the main thread.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal fun readOutsideFile(url: NSURL): FilePick {
    // False for a file already inside the app's own folder, which needs no leave to read.
    val scoped = url.startAccessingSecurityScopedResource()
    try {
        return refusedUnfetched(url) ?: memScoped {
            val refused = alloc<ObjCObjectVar<NSError?>>()
            var picked: FilePick? = null
            NSFileCoordinator(filePresenter = null).coordinateReadingItemAtURL(
                url,
                options = NSFileCoordinatorReadingWithoutChanges,
                error = refused.ptr,
            ) { current -> picked = readAtMost(current ?: url) }
            picked ?: refused.value.asFailure()
        }
    } finally {
        if (scoped) url.stopAccessingSecurityScopedResource()
    }
}

/** Why [url] isn't worth fetching, by what its provider says of it: coordinating the read fetches it whole. */
@OptIn(ExperimentalForeignApi::class)
private fun refusedUnfetched(url: NSURL): FilePick? {
    var refusal: FilePick? = null
    NSFileCoordinator(filePresenter = null).coordinateReadingItemAtURL(
        url,
        options = NSFileCoordinatorReadingImmediatelyAvailableMetadataOnly,
        error = null,
    ) { current -> refusal = refusedAs((current ?: url).promisedItemResourceValuesForKeys(DECLARED, null)) }
    return refusal
}

/**
 * The refusal a file's own [declared] size or kind earns. Null where it declares neither, which leaves it to the
 * read. Anything but a regular file is refused, since opening a pipe waits for a writer that may never come.
 */
internal fun refusedAs(declared: Map<Any?, *>?): FilePick? {
    val size = (declared?.get(NSURLFileSizeKey) as? Number)?.toLong() ?: 0
    return when {
        declared?.get(NSURLIsRegularFileKey) == false -> {
            NSError.errorWithDomain(NSCocoaErrorDomain, NSFileReadUnknownError, userInfo = null).asFailure()
        }

        size > MAX_IMPORT_BYTES -> {
            FilePick.TooLarge
        }

        else -> {
            null
        }
    }
}

internal val DECLARED = listOf(NSURLFileSizeKey, NSURLIsRegularFileKey)

/**
 * At most a byte past what an import takes, whatever the file says its size is. A failure is in iOS's own
 * words: the screen says at which step.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal fun readAtMost(url: NSURL): FilePick =
    memScoped {
        val refused = alloc<ObjCObjectVar<NSError?>>()
        val file = NSFileHandle.fileHandleForReadingFromURL(url, refused.ptr) ?: return refused.value.asFailure()
        val data =
            try {
                file.readDataUpToLength(MAX_IMPORT_BYTES.toULong() + 1u, refused.ptr)
            } finally {
                file.closeAndReturnError(null)
            }
        when {
            data == null -> refused.value.asFailure()
            data.length > MAX_IMPORT_BYTES.toULong() -> FilePick.TooLarge
            else -> FilePick.Picked(url.lastPathComponent.orEmpty(), data.length.toLong(), data.decoded())
        }
    }

private fun NSError?.asFailure() = FilePick.Failed(this?.localizedDescription.orEmpty())

@OptIn(ExperimentalForeignApi::class)
private fun NSData.decoded(): String {
    val copy = ByteArray(length.toInt())
    if (copy.isNotEmpty()) copy.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return copy.decodeToString()
}
