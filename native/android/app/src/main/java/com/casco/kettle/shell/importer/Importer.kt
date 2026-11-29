package com.casco.kettle.shell.importer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.casco.kettle.domain.ImportPreview
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.MAX_IMPORT_BYTES
import com.casco.kettle.domain.MergeError
import com.casco.kettle.domain.MergeResult
import com.casco.kettle.domain.ParseResult
import com.casco.kettle.domain.SlotClash
import com.casco.kettle.domain.exceedsImportSize
import com.casco.kettle.domain.fencedYaml
import com.casco.kettle.domain.librarySlotClash
import com.casco.kettle.domain.mergeLibraries
import com.casco.kettle.domain.parseLibraryYaml
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.files.LibraryChange
import com.casco.kettle.shell.files.LibraryWriteRefusal
import com.casco.kettle.shell.files.libraryWriteOrRefusal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What Import asks of the shell, as parameters so a test hears each one. [pickFile] is the system
 * document picker and the read after it. [copy] and [share] say
 * whether they took, so neither a "Copied" nor silence is ever claimed over one that didn't.
 */
class ImportActions(
    val pickFile: suspend () -> FilePick,
    val close: () -> Unit,
    val copy: (String) -> Boolean,
    /** Null where the clipboard refused to be read; blank where it held nothing. */
    val readClipboard: () -> String?,
    val share: (String) -> Boolean,
)

/** Why the clipboard didn't fill the box: nothing came back, or it couldn't be read at all. */
enum class PasteNote { Empty, Refused }

/** A library handed over by another app (#514), as Import takes it: the text, or a file's read. */
sealed interface Incoming {
    data class Text(
        val text: String,
    ) : Incoming

    class File(
        val read: suspend () -> FilePick,
    ) : Incoming
}

/**
 * A library another app handed over (#514), reviewed as a picked file or a paste is. Shared text goes
 * through the paste box, so the prose a chat sends around the YAML is there to trim when it's refused.
 */
internal fun Importer.receive(shared: Incoming) {
    when (shared) {
        is Incoming.Text -> {
            pasting = true
            // Past the limit it's refused without filling the box: laying out up to a binder's megabyte
            // of text, with no tap from the user, would stall the screen for nothing.
            if (exceedsImportSize(shared.text)) {
                reviewPaste(shared.text)
            } else {
                edit(shared.text)
                reviewPaste()
            }
        }

        is Incoming.File -> {
            pickFile(shared.read)
        }
    }
}

/** What the system document picker gave back. [Failed] carries the platform's own words. */
sealed interface FilePick {
    data object Cancelled : FilePick

    data class Picked(
        val name: String,
        val sizeBytes: Long,
        val text: String,
    ) : FilePick

    data class Failed(
        val detail: String,
    ) : FilePick

    /** Past [MAX_IMPORT_BYTES], found while reading, so a huge file is never held whole. */
    data object TooLarge : FilePick
}

/** Where a preview came from, which its card names: a file, a paste, or a bundled pack. */
sealed interface ImportSource {
    data class File(
        val name: String,
        val sizeBytes: Long,
    ) : ImportSource

    data class Pasted(
        val lines: Int,
    ) : ImportSource

    data class Pack(
        val id: String,
    ) : ImportSource
}

/**
 * Why nothing was merged, as data the screen words. The parse and merge refusals are about the content,
 * and their ids and details are the file's own, never translated; the rest are about getting the file
 * in or the library out.
 */
sealed interface ImportRefusal {
    data class InvalidYaml(
        val detail: String,
    ) : ImportRefusal

    data class SchemaMismatch(
        val detail: String,
    ) : ImportRefusal

    /**
     * A schema refusal that is the slot rule's alone (#461), worded with the week and the day rather
     * than a path. Never repaired here, as the launch repairs a file on disk: what the file meant is
     * its author's to say, and the import is where they're still there to say it.
     */
    data class SlotRule(
        val clash: SlotClash,
    ) : ImportRefusal

    data class Merge(
        val error: MergeError,
    ) : ImportRefusal

    data object LibraryNotLoaded : ImportRefusal

    data class ReadFailed(
        val detail: String,
    ) : ImportRefusal

    data class SaveFailed(
        val refusal: LibraryWriteRefusal,
    ) : ImportRefusal

    /**
     * Past [MAX_IMPORT_BYTES]. Not about the content in the sense a report needs: no one fixes a file
     * that size by editing it, so there is nothing to hand back.
     */
    data object TooLarge : ImportRefusal
}

/**
 * Whether whoever wrote the YAML can act on this, which is what earns it a report to hand back. A
 * file that couldn't be read, a disk that wouldn't take the write or a library not yet read are not
 * the content's fault, and offering an assistant "no space left on device" would ask it to fix
 * something it can't reach.
 */
val ImportRefusal.aboutContent: Boolean
    get() =
        this is ImportRefusal.InvalidYaml ||
            this is ImportRefusal.SchemaMismatch ||
            this is ImportRefusal.SlotRule ||
            this is ImportRefusal.Merge

/**
 * Which source a refusal answers, so it's drawn under that source rather than after all of them (#289):
 * below three starter packs it sat off screen, and Review read as a button that did nothing. [Preview]
 * is a Merge that wouldn't write, when the sources are already gone and the preview is all there is.
 */
sealed interface RefusalSite {
    data object File : RefusalSite

    data object Paste : RefusalSite

    data class Pack(
        val id: String,
    ) : RefusalSite

    data object Preview : RefusalSite
}

/**
 * A refusal and where it's drawn. Deliberately not a data class: each refusal is its own instance, so
 * the screen keys on it and the same refusal twice is a new node, announced again (see [RefusalBlock]).
 */
class Refused(
    val why: ImportRefusal,
    val at: RefusalSite,
)

private val ImportSource.site: RefusalSite
    get() =
        when (this) {
            is ImportSource.File -> RefusalSite.File
            is ImportSource.Pasted -> RefusalSite.Paste
            is ImportSource.Pack -> RefusalSite.Pack(id)
        }

/**
 * A preview waiting on Merge: what it came from, the library it parsed to, and what merging it into the
 * library as Review saw it would write. Merge merges [incoming] again, into the library as it is then
 * (#610), so [preview] is what it writes only while nothing else has.
 */
data class ReadyMerge(
    val source: ImportSource,
    val incoming: Library,
    val preview: ImportPreview,
)

/** What Merge came to, once the lock was had. */
private sealed interface Merged {
    class Applied(
        val preview: ImportPreview,
    ) : Merged

    class Refused(
        val error: MergeError,
    ) : Merged
}

/**
 * The incoming library merged into [latest]: written, with what Applied lists, or refused. The preview
 * Review made while [latest] is still the library it was made against, else one of this merge.
 */
private fun ReadyMerge.into(
    latest: Library,
    knownEquipment: Set<String>,
): LibraryChange<Merged> =
    when (val result = mergeLibraries(latest, incoming)) {
        is MergeResult.Ok -> {
            val shown =
                if (latest == preview.before) {
                    preview
                } else {
                    ImportPreview(latest, result.library, result.summary, knownEquipment)
                }
            LibraryChange.Write(result.library, Merged.Applied(shown))
        }

        is MergeResult.Refused -> {
            LibraryChange.Keep(Merged.Refused(result.error))
        }
    }

/**
 * One visit to Import (#244), as RN's Import screen held it in hooks: the sources, the preview, the one
 * write, and what landed. Every source reaches [review], so a pack or a paste is refused for exactly
 * the reasons and in the words a file is: there is no second path that could accept what this refuses.
 */
internal class Importer(
    private val files: LatestFiles,
    private val scope: CoroutineScope,
    private val actions: ImportActions,
    /** The equipment vocabulary's keys, which the preview compares items by (#393). */
    private val knownEquipment: Set<String>,
) {
    /** The picker and the read after it, which is when a second source could race the first. */
    var busy by mutableStateOf(false)
        private set
    var refused by mutableStateOf<Refused?>(null)
        private set
    var ready by mutableStateOf<ReadyMerge?>(null)
        private set

    /**
     * What landed: the preview kept at the write, for the result card's items and their names (#443).
     * The card leaves the diffs behind on purpose, being about a "before" that no longer exists.
     */
    var applied by mutableStateOf<ImportPreview?>(null)
        private set

    var pasting by mutableStateOf(false)
    var pasted by mutableStateOf("")
        private set

    var pasteNote by mutableStateOf<PasteNote?>(null)
        private set

    /** The brief out and the refusal back: the two hand-offs to an assistant. */
    val handoff = Handoff(scope, actions.copy, actions.share)

    /**
     * One flag for both lists, which never show together: someone who opened the full list to find an
     * id is the same person reading what landed. No reset between files, since there is no second file:
     * the sources are gone once a preview is up, and the only ways out are Cancel and Merge.
     */
    var showAll by mutableStateOf(false)

    private var writing by mutableStateOf(false)

    /** Merge can be pressed: a preview is up and nothing is in flight. */
    val canMerge: Boolean get() = ready != null && !busy && !writing

    /** Cancel and Done. */
    val close = actions.close

    /** The system picker's file, or [read], a file another app handed over (#514). */
    fun pickFile(read: suspend () -> FilePick = actions.pickFile) {
        if (busy) return
        clear()
        busy = true
        scope.launch {
            try {
                when (val pick = read()) {
                    FilePick.Cancelled -> Unit
                    is FilePick.Failed -> refuse(ImportRefusal.ReadFailed(pick.detail), RefusalSite.File)
                    FilePick.TooLarge -> refuse(ImportRefusal.TooLarge, RefusalSite.File)
                    is FilePick.Picked -> review(pick.text, ImportSource.File(pick.name, pick.sizeBytes))
                }
            } finally {
                // A failed pick leaves the picker usable, rather than a dead screen.
                busy = false
            }
        }
    }

    /**
     * Typing clears the clipboard's note too: it describes one attempt at filling the box, and left
     * standing beside a box filled by hand it would still claim there was nothing to paste.
     */
    fun edit(text: String) {
        pasted = text
        pasteNote = null
    }

    /**
     * Fills the box from the clipboard and stops there: the box is where the chat's prose that came along
     * with the YAML can be seen, and Review stays the only way past it. A blank clipboard says so rather
     * than leaving a tap that visibly did nothing.
     */
    fun pasteFromClipboard() {
        pasteNote = null
        val text = actions.readClipboard()
        when {
            text == null -> pasteNote = PasteNote.Refused
            text.isBlank() -> pasteNote = PasteNote.Empty
            else -> pasted = text
        }
    }

    /** Trimmed, so the count describes the YAML and not the blank lines a chat window appended. */
    fun reviewPaste(text: String = pasted) {
        if (busy) return
        clear()
        // A chat reply's one fenced block (#569), the box still showing all that arrived; past the import
        // limit, the size refusal comes first, as it did.
        val text = (if (exceedsImportSize(text)) text else fencedYaml(text) ?: text).trim()
        // Blank never reaches the parser, whose "the input is empty" would be an accusation before
        // anything was done wrong.
        pasteNote = null
        if (text.isEmpty()) return
        review(text, ImportSource.Pasted(text.split('\n').size))
    }

    /**
     * [library] is the pack already in the reader's language: what a merge writes is the user's own
     * data from then on, so it's frozen at the language of the tap, never re-picked on a later change.
     */
    fun reviewPack(
        id: String,
        library: Library,
    ) {
        if (busy) return
        clear()
        reviewLibrary(library, ImportSource.Pack(id))
    }

    /**
     * Merges the incoming library into the library as it is under its lock, and writes that, then says
     * what landed rather than closing: the change is a few ids folded into dozens, so a sheet that
     * vanished was the only sign it happened, and read the same as a button that did nothing.
     *
     * Not the library merged at Review (#610): the preview stays up under anything a link opens over it,
     * and an edit saved there, or a session's adopt, would be undone by writing it. Nearly always nothing
     * has, and what's written is what was previewed; otherwise Applied lists the merge as made. Incoming
     * items replace by id either way, so the difference is only the other writes this keeps. A merge the
     * library now refuses, an exercise deleted since Review, writes nothing and is refused under the
     * preview. Not cancelled with the screen once it starts: a write that lands is shown only by the call
     * that made it, so one cut off after the disk would leave the old library on screen.
     */
    fun merge() {
        val merge = ready ?: return
        if (!canMerge) return
        writing = true
        scope.launch {
            withContext(NonCancellable) {
                var outcome: Merged? = null
                val saveError =
                    libraryWriteOrRefusal { outcome = files.changeLibrary { merge.into(it, knownEquipment) } }
                writing = false
                when (val landed = outcome) {
                    is Merged.Applied -> {
                        // A retry after a failed write: the failure's slot is still drawn under Applied.
                        refused = null
                        applied = landed.preview
                        ready = null
                    }

                    is Merged.Refused -> {
                        refuse(ImportRefusal.Merge(landed.error), RefusalSite.Preview)
                    }

                    null -> {
                        saveError?.let { refuse(ImportRefusal.SaveFailed(it), RefusalSite.Preview) }
                    }
                }
            }
        }
    }

    private fun clear() {
        refused = null
        ready = null
    }

    /** Every refusal comes through here, so none can stand under a "Copied" left from a different one. */
    private fun refuse(
        why: ImportRefusal,
        at: RefusalSite,
    ) {
        refused = Refused(why, at)
        handoff.forget()
    }

    private fun review(
        text: String,
        source: ImportSource,
    ) {
        // Before the parse, which is on this thread and slows with the square of a long scalar: a paste
        // has no read to stop it earlier, as a picked file's has. In bytes, as the file's is, so the two
        // sources take the same text.
        if (exceedsImportSize(text)) {
            refuse(ImportRefusal.TooLarge, source.site)
            return
        }
        when (val parsed = parseLibraryYaml(text)) {
            is ParseResult.Ok -> {
                reviewLibrary(parsed.value, source)
            }

            is ParseResult.InvalidYaml -> {
                refuse(ImportRefusal.InvalidYaml(parsed.detail), source.site)
            }

            is ParseResult.SchemaMismatch -> {
                val why =
                    librarySlotClash(text)?.let(ImportRefusal::SlotRule) ?: ImportRefusal.SchemaMismatch(parsed.detail)
                refuse(why, source.site)
            }
        }
    }

    private fun reviewLibrary(
        incoming: Library,
        source: ImportSource,
    ) {
        val current = files.library
        if (current == null) {
            refuse(ImportRefusal.LibraryNotLoaded, source.site)
            return
        }
        when (val merged = mergeLibraries(current, incoming)) {
            is MergeResult.Ok -> {
                ready =
                    ReadyMerge(
                        source,
                        incoming,
                        ImportPreview(current, merged.library, merged.summary, knownEquipment),
                    )
            }

            is MergeResult.Refused -> {
                refuse(ImportRefusal.Merge(merged.error), source.site)
            }
        }
    }
}
