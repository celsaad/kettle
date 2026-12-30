package com.casco.kettle.ios

import com.casco.kettle.shell.importer.FilePick
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.darwin.NSObject

/**
 * The system's document picker and the read after it, as one call. Any type, as on Android: a filter that
 * greyed the reader's own file out would be worse than one that let a photo through to the parser.
 *
 * Read where it is rather than from a copy, which iOS would make whole, however large, before it could be
 * refused.
 */
internal object DocumentPicker {
    // The picker holds its delegate weakly, so this is what keeps it to the answer.
    private var asking: Answer? = null

    suspend fun pick(): FilePick {
        val answer = Answer().also { asking = it }
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeItem), asCopy = false)
        picker.delegate = answer
        val url =
            try {
                if (present(picker)) answer.url.await() else null
            } finally {
                if (asking === answer) asking = null
            } ?: return FilePick.Cancelled
        return withContext(Dispatchers.IO) { readOutsideFile(url) }
    }

    /** iOS tells the delegate of the reader's own cancel, not of a picker the app took down. */
    fun cancel() {
        asking?.url?.complete(null)
    }

    private class Answer :
        NSObject(),
        UIDocumentPickerDelegateProtocol {
        val url = CompletableDeferred<NSURL?>()

        override fun documentPicker(
            controller: UIDocumentPickerViewController,
            didPickDocumentsAtURLs: List<*>,
        ) {
            url.complete(didPickDocumentsAtURLs.firstOrNull() as? NSURL)
        }

        override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
            url.complete(null)
        }
    }
}
