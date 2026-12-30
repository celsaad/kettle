package com.casco.kettle.domain

// Whether an editor holds anything a close would lose (#766): not whether its draft was ever touched, but
// whether a Save would write something else than the draft it opened with. A block added and taken back
// off, or an optional field typed into and cleared, leaves nothing to ask about, though the draft's keys
// have moved on and the field now holds "" where it had no value at all.

/** The blocks without their keys: where one came from is nothing to Save, only what it is and its place. */
fun WorkoutDraft.savesSameAs(other: WorkoutDraft): Boolean =
    name.trim() == other.name.trim() && blocks.map { it.block.trimmedName() } ==
        other.blocks.map { it.block.trimmedName() }

/** The weeks with their keys: a slot removed and added again is a new one, which its sessions don't follow. */
fun ProgramDraft.savesSameAs(other: ProgramDraft): Boolean =
    name.trim() == other.name.trim() && weeks.map { it.copy(week = it.week.trimmed()) } ==
        other.weeks.map { it.copy(week = it.week.trimmed()) }

fun ExerciseDraft.savesSameAs(other: ExerciseDraft): Boolean = settled() == other.settled()

private fun ExerciseDraft.settled() = copy(name = name.trim(), notes = notes.trim(), values = values.filled())

/** The form's fields alone: [other] is this form as it opened, on the same target. */
fun OverrideForm.savesSameAs(other: OverrideForm): Boolean = values.filled() == other.values.filled()

/** A session's drafts, entry by entry and set by set. */
fun List<EntryDraft>.savesSameAs(other: List<EntryDraft>): Boolean = map { it.settled() } == other.map { it.settled() }

private fun EntryDraft.settled() =
    copy(forms = forms.map { it.copy(values = it.values.filled()) }, entryValues = entryValues.filled())

/** A cleared field is one with no value, as every form reads it. */
private fun <K> Map<K, String>.filled() = filterValues { it.isNotBlank() }
