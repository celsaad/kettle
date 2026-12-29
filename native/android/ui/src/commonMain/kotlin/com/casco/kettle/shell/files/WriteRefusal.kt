package com.casco.kettle.shell.files

import androidx.compose.runtime.Composable
import com.casco.kettle.domain.MAX_YAML_CODE_POINTS
import com.casco.kettle.storage.IOException
import com.casco.kettle.storage.LibraryTooLargeException
import com.casco.kettle.storage.SecurityException
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.common_deleteFailed
import com.casco.kettle.ui.res.common_libraryTooLarge
import com.casco.kettle.ui.res.common_saveFailed
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Runs [write], and returns why the disk refused it, or null once it landed: a full disk, or a
 * permission withdrawn (a `SecurityException`, which often has no message, so its name stands in and
 * the refusal still says something rather than Save looking dead). Every [StoredFiles] write goes
 * through it, so each screen words a refusal the same way.
 */
suspend fun writeOrRefusal(write: suspend () -> Unit): String? =
    try {
        write()
        null
    } catch (e: IOException) {
        e.words
    } catch (e: SecurityException) {
        e.words
    }

/** What a refusal says of itself: its message, or its name where it has none. */
private val Exception.words: String get() = message ?: this::class.simpleName.orEmpty()

/** Why a library write didn't land: the disk's own words, or a library too large to open again. */
sealed interface LibraryWriteRefusal {
    data class Disk(
        val detail: String,
    ) : LibraryWriteRefusal

    data object TooLarge : LibraryWriteRefusal
}

/**
 * [writeOrRefusal], for a write of the library, which alone can be refused for its size: that refusal is
 * ours to word, so it comes back as [LibraryWriteRefusal.TooLarge] for the screen to translate rather
 * than as an English detail.
 */
suspend fun libraryWriteOrRefusal(write: suspend () -> Unit): LibraryWriteRefusal? =
    try {
        write()
        null
    } catch (_: LibraryTooLargeException) {
        // Before the IOException it is, which would take it as the disk's.
        LibraryWriteRefusal.TooLarge
    } catch (e: IOException) {
        LibraryWriteRefusal.Disk(e.words)
    } catch (e: SecurityException) {
        LibraryWriteRefusal.Disk(e.words)
    }

/** A library item's refused write in words, framed by what it was: the three editors' one wording. */
@Composable
fun LibraryItemOutcome.Refused.text(): String =
    refusal.text(
        when (action) {
            LibraryItemOutcome.Action.Save -> Res.string.common_saveFailed
            LibraryItemOutcome.Action.Delete -> Res.string.common_deleteFailed
        },
    )

/** [this] in words: the disk's detail inside [framing] ("Couldn't save: {{detail}}"), or the size's own. */
@Composable
fun LibraryWriteRefusal.text(framing: StringResource): String =
    when (this) {
        is LibraryWriteRefusal.Disk -> {
            stringResource(framing, detail)
        }

        LibraryWriteRefusal.TooLarge -> {
            stringResource(
                Res.string.common_libraryTooLarge,
                MAX_YAML_CODE_POINTS / BYTES_PER_MB,
            )
        }
    }

private const val BYTES_PER_MB = 1024 * 1024
