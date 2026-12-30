package com.casco.kettle.shell.programeditor

import com.casco.kettle.domain.Library
import com.casco.kettle.domain.Program
import com.casco.kettle.domain.ProgramDraft
import com.casco.kettle.domain.ProgramProblem
import com.casco.kettle.domain.ProgramSubmit
import com.casco.kettle.domain.savesSameAs
import com.casco.kettle.domain.submitProgram
import com.casco.kettle.domain.withProgram
import com.casco.kettle.domain.withoutProgram
import com.casco.kettle.shell.files.LibraryItemKind
import com.casco.kettle.shell.files.Submitted

/** A program's rules for its [com.casco.kettle.shell.files.LibraryItemEditor]. */
internal object ProgramKind : LibraryItemKind<Program, ProgramDraft, ProgramProblem> {
    override fun nameOf(item: Program) = item.name

    override fun draftName(draft: ProgramDraft) = draft.name

    override fun isNameTaken(problem: ProgramProblem) = problem is ProgramProblem.NameTaken

    override fun same(
        draft: ProgramDraft,
        other: ProgramDraft,
    ) = draft.savesSameAs(other)

    override fun submit(
        draft: ProgramDraft,
        existing: Program?,
        library: Library,
    ): Submitted<Program, ProgramProblem> =
        when (val submitted = submitProgram(draft, existing, library.programs)) {
            is ProgramSubmit.Refused -> Submitted.Refused(submitted.problem)
            is ProgramSubmit.Built -> Submitted.Built(submitted.program)
        }

    override fun withItem(
        latest: Library,
        item: Program,
        existing: Program?,
    ) = latest.withProgram(item)

    override fun without(
        latest: Library,
        item: Program,
    ) = latest.withoutProgram(item.id)

    /** Nothing: no other item points at a program, so its Delete asks nothing first, unlike a workout's. */
    override fun usedBy(
        library: Library,
        item: Program,
    ) = emptyList<String>()
}
