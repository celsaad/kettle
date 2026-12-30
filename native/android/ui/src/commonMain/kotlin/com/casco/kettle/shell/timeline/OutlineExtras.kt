package com.casco.kettle.shell.timeline

import com.casco.kettle.domain.UnitSystem

/**
 * What the workout preview's outline adds to its items (#280, #439), the preview's question being what to
 * pick up: a reps step's target weight in [units], and each exercise's rest between sets from [rests], by
 * member key.
 */
data class OutlineExtras(
    val units: UnitSystem,
    val rests: Map<String, Double>,
)
