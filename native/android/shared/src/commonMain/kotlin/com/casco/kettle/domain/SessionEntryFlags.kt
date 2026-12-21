package com.casco.kettle.domain

// History's editor's one on-or-off field, a for time's Finished (#653), and what it decides about the rest.

/**
 * The fields [form] shows of [entry]'s: a for time's extra reps only while it is unfinished, since a
 * finished run has no unfinished round to hold them.
 */
fun visibleFields(
    entry: SessionEntry,
    form: SetForm,
): List<EntryField> =
    entryFields(entry).orEmpty().filter {
        it != EntryField.ExtraReps ||
            !(entry is SessionEntry.ForTime && form.finished)
    }

/** [this] with its Finished switch set; switching it on clears the extra reps, which only unfinished runs hold. */
fun SetForm.withFinished(on: Boolean): SetForm {
    val values = values + (EntryField.Finished to if (on) FLAG_ON else FLAG_OFF)
    return copy(values = if (on) values + (EntryField.ExtraReps to "") else values)
}

/** Whether [this] form's Finished switch is on. */
val SetForm.finished: Boolean get() = values[EntryField.Finished] == FLAG_ON
