package com.casco.kettle.shell.sessioneditor

import com.casco.kettle.domain.EntryDraft
import com.casco.kettle.domain.EntryField
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.entryFields
import com.casco.kettle.domain.logsSets
import com.casco.kettle.domain.visibleFields

/** One exercise's table and what it needs: which draft it is, the editor, and the reader's units. */
internal class TableContext(
    val editor: Editor,
    val index: Int,
    val draft: EntryDraft,
    val units: UnitSystem,
    /** The exercise's name, the user's, verbatim. */
    val name: String,
) {
    /** Its columns: a for time's extra reps only while it's unfinished, and it has one row to ask (#653). */
    val fields: List<EntryField> =
        draft.forms.singleOrNull()?.let { visibleFields(draft.entry, it) } ?: entryFields(draft.entry).orEmpty()

    /** Reps and holds log sets, numbered; the other types log one result, a single row with no number. */
    val perSet: Boolean = draft.logsSets
}
