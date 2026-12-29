package com.casco.kettle.shell.runner

import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.RunnerPlan
import com.casco.kettle.domain.RunnerTransition
import com.casco.kettle.domain.Workout
import com.casco.kettle.domain.WorkoutBlock
import com.casco.kettle.domain.buildSteps
import com.casco.kettle.domain.startRunner

internal const val T0 = 1_785_142_800_000L // 2026-07-27T09:00:00Z

internal val PLANK =
    Exercise("plank", "Plank", ExerciseConfig.TimedHold(2, holdSecMin = 15.0, holdSecMax = 25.0, restSec = 30.0))
internal val PULLUPS = Exercise("pullups", "Pull-ups", ExerciseConfig.Reps(3, 6, targetWeightKg = 20.0, restSec = 90.0))
internal val BURPEES =
    Exercise("burpees", "Burpees", ExerciseConfig.Hiit(workSec = 40.0, restSec = 20.0, rounds = 2))
internal val ROW = Exercise("row", "Row", ExerciseConfig.Cardio(durationSec = 60.0))
internal val WALK = Exercise("walk", "Walk", ExerciseConfig.Cardio())
internal val GRINDER = Exercise("grinder", "Grinder", ExerciseConfig.Amrap(timeCapSec = 300.0))
internal val SWINGS =
    Exercise("swings", "KB Swings", ExerciseConfig.Emom(intervalSec = 60.0, totalMinutes = 2.0, targetReps = 10))
internal val FRAN =
    Exercise("fran", "Fran", ExerciseConfig.ForTime(rounds = 3, timeCapSec = 600.0, targetWeightKg = 40.0))
internal val SLED =
    Exercise("sled", "Sled push", ExerciseConfig.LoadedDistance(50.0, sets = 2, restSec = 90.0, targetWeightKg = 140.0))
internal val RUNNER_EXERCISES = listOf(PLANK, PULLUPS, BURPEES, ROW, WALK, GRINDER, SWINGS, FRAN, SLED)

internal fun workoutOf(vararg exercises: Exercise) =
    Workout("w", "Morning", exercises.map { WorkoutBlock.ExerciseBlock(it.id) })

internal fun planOf(vararg exercises: Exercise): RunnerPlan.Runnable {
    val workout = workoutOf(*exercises)
    return RunnerPlan.Runnable(workout, RUNNER_EXERCISES, buildSteps(workout, RUNNER_EXERCISES))
}

/** A session started at [now] on [exercises], one block each. */
internal fun started(
    vararg exercises: Exercise,
    now: Long = T0,
): RunnerTransition = startRunner(planOf(*exercises), null, now)
