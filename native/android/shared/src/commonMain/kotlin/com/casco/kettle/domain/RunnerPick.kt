package com.casco.kettle.domain

/**
 * [pick] applied: the reps set on screen takes its load and reps, and the engine holds the load until the
 * set is logged (#410). Refused off a reps set or once its set is gone, as every input edit is.
 */
internal fun pickLoad(
    state: RunnerState,
    pick: RunnerCommand.PickLoad,
): RunnerTransition {
    val aimed = pick.visit == state.snapshot.visit
    if (!aimed || state.snapshot.step !is RunnerStep.Reps) return unchanged(state)
    val edited = editInputs(state, pick, now = state.snapshot.updatedAt)
    return edited.copy(state = edited.state.copy(pickedLoadKg = edited.state.snapshot.inputs.weightKg))
}

/**
 * The library taking the load picked for [step] as it is logged, if it is a reps set whose load is still
 * the one picked: a load changed after the tap is the user's own, and adopts nothing.
 */
internal fun adopted(
    state: RunnerState,
    step: RunnerStep,
): RunnerEffect.AdoptLoad? {
    val picked = state.pickedLoadKg
    val reps = step as? RunnerStep.Reps
    return if (picked != null && reps != null && state.snapshot.inputs.weightKg == picked) {
        RunnerEffect.AdoptLoad(reps.exerciseId, picked)
    } else {
        null
    }
}
