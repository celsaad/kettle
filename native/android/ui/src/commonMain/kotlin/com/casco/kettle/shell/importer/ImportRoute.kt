package com.casco.kettle.shell.importer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.nav.rememberCloseThis
import com.casco.kettle.shell.system.LocalAppServices
import com.casco.kettle.shell.system.LocalSystemActions
import com.casco.kettle.shell.system.LocalSystemPickers
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.common_copied
import org.jetbrains.compose.resources.stringResource

/**
 * What the route table draws at `Destination.Import`, as Home's first-run link and Settings open it, or
 * the file sheet on one source (#413): the screen on the system's picker and the shell.
 */
@Composable
fun ImportRoute(params: Map<String, String> = emptyMap()) {
    val app = LocalAppServices.current
    val system = LocalSystemActions.current
    val pickFile = LocalSystemPickers.current.rememberFilePicker()
    val copied = stringResource(Res.string.common_copied)
    val close = rememberCloseThis()
    // Taken once per screen: a recreated one finds the slot empty and opens on its sources as usual.
    val shared = remember { params[IMPORT_SHARED_PARAM]?.let(SharedLibraryInbox.process::take) }
    val incoming =
        remember(shared) {
            when (shared) {
                is SharedLibrary.Text -> Incoming.Text(shared.text)
                is SharedLibrary.File -> Incoming.File { app.readShared(shared.uri) }
                null -> null
            }
        }
    ImportScreen(
        LocalLatestFiles.current,
        app.content,
        remember(pickFile, system, copied, close) {
            ImportActions(
                pickFile = pickFile,
                close = close,
                copy = { text -> system.copy(text).also { if (it) system.confirmCopy(copied) } },
                readClipboard = system::readClipboard,
                share = system::shareText,
            )
        },
        ImportOpening(
            // Shared text opens on the paste box it fills, a shared file on the file row, so a refusal has
            // its source to try again from.
            when (shared) {
                is SharedLibrary.Text -> ImportStart.Paste
                is SharedLibrary.File -> ImportStart.File
                null -> ImportStart.of(params[IMPORT_SOURCE_PARAM])
            },
            shareFailed = params[IMPORT_SHARE_FAILED_PARAM] == "true",
            shared = incoming,
        ),
    )
}
