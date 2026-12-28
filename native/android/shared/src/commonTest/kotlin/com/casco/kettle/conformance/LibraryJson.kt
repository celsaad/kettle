package com.casco.kettle.conformance

import com.casco.kettle.domain.BlockConfigOverride
import com.casco.kettle.domain.CircuitMember
import com.casco.kettle.domain.Exercise
import com.casco.kettle.domain.ExerciseConfig
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.MergeError
import com.casco.kettle.domain.MergeResult
import com.casco.kettle.domain.OverrideMerge
import com.casco.kettle.domain.OverrideValue
import com.casco.kettle.domain.Program
import com.casco.kettle.domain.ProgramOverride
import com.casco.kettle.domain.ProgramWeek
import com.casco.kettle.domain.ResolvedWeek
import com.casco.kettle.domain.Workout
import com.casco.kettle.domain.WorkoutBlock
import com.casco.kettle.domain.optionals
import com.casco.kettle.domain.overrideValues
import com.casco.kettle.domain.toRaw

/**
 * The library's camelCase domain model as the goldens hold it, written out by hand like
 * `sessionJson`, so the corpus is checked against its own spelling of every key rather than the
 * writer's. An absent optional is left out, never written as null, through the writer's own
 * [optionals]: a helper that only drops nulls has no spelling to get wrong.
 */
internal fun libraryJson(library: Library): Map<String, Any?> =
    mapOf(
        "version" to library.version,
        "exercises" to library.exercises.map(::exerciseJson),
        "workouts" to library.workouts.map(::workoutJson),
        "programs" to library.programs.map(::programJson),
    )

private fun exerciseJson(exercise: Exercise): Map<String, Any?> =
    buildMap {
        put("id", exercise.id)
        put("name", exercise.name)
        val (type, config) = configJson(exercise.config)
        put("type", type)
        put("config", config)
        exercise.notes?.let { put("notes", it) }
        // Empty is none, and an absent optional is absent in a golden.
        exercise.equipment.takeIf { it.isNotEmpty() }?.let { put("equipment", it) }
        exercise.next?.let { put("next", it) }
    }

private fun configJson(config: ExerciseConfig): Pair<String, Map<String, Any?>> =
    configFields(config).let { (type, fields) -> type to optionals(*fields.toTypedArray()) }

/**
 * A config's type and every field it has, absent ones as null, in the order the goldens hold
 * (TS's, which Kotlin kept when it took them over, so a regeneration never churns on key order).
 * [exerciseMergeJson] puts a patched config back into it.
 */
private fun configFields(config: ExerciseConfig): Pair<String, List<Pair<String, Any?>>> =
    when (config) {
        is ExerciseConfig.Hiit -> {
            "hiit" to listOf("workSec" to config.workSec, "restSec" to config.restSec, "rounds" to config.rounds)
        }

        is ExerciseConfig.Emom -> {
            "emom" to
                listOf(
                    "intervalSec" to config.intervalSec,
                    "totalMinutes" to config.totalMinutes,
                    "targetReps" to config.targetReps,
                )
        }

        is ExerciseConfig.Amrap -> {
            "amrap" to listOf("timeCapSec" to config.timeCapSec, "targetWeightKg" to config.targetWeightKg)
        }

        is ExerciseConfig.ForTime -> {
            "for_time" to
                listOf(
                    "rounds" to config.rounds,
                    "timeCapSec" to config.timeCapSec,
                    "targetWeightKg" to config.targetWeightKg,
                )
        }

        is ExerciseConfig.LoadedDistance -> {
            "loaded_distance" to
                listOf(
                    "distanceMeters" to config.distanceMeters,
                    "sets" to config.sets,
                    "restSec" to config.restSec,
                    "targetWeightKg" to config.targetWeightKg,
                )
        }

        is ExerciseConfig.Reps -> {
            "reps" to
                listOf(
                    "sets" to config.sets,
                    "targetRepsMin" to config.targetRepsMin,
                    "targetRepsMax" to config.targetRepsMax,
                    "targetWeightKg" to config.targetWeightKg,
                    "restSec" to config.restSec,
                )
        }

        is ExerciseConfig.TimedHold -> {
            "timed_hold" to
                listOf(
                    "sets" to config.sets,
                    "holdSecMin" to config.holdSecMin,
                    "holdSecMax" to config.holdSecMax,
                    "restSec" to config.restSec,
                )
        }

        is ExerciseConfig.Cardio -> {
            "cardio" to listOf("durationSec" to config.durationSec, "distanceMeters" to config.distanceMeters)
        }

        is ExerciseConfig.Rest -> {
            "rest" to listOf("durationSec" to config.durationSec)
        }
    }

private fun workoutJson(workout: Workout): Map<String, Any?> =
    mapOf("id" to workout.id, "name" to workout.name, "blocks" to workout.blocks.map(::blockJson))

private fun blockJson(block: WorkoutBlock): Map<String, Any?> = optionals(*blockFields(block).toTypedArray())

/** A block's every field, absent ones as null, in the goldens' order (see [configFields]). */
private fun blockFields(block: WorkoutBlock): List<Pair<String, Any?>> =
    when (block) {
        is WorkoutBlock.ExerciseBlock -> {
            listOf(
                "kind" to "exercise",
                "exerciseId" to block.exerciseId,
                "configOverride" to block.configOverride?.let(::overrideJson),
            )
        }

        is WorkoutBlock.Circuit -> {
            listOf(
                "kind" to "circuit",
                "id" to block.id,
                "rounds" to block.rounds,
                "restBetweenExercisesSec" to block.restBetweenExercisesSec,
                "restBetweenRoundsSec" to block.restBetweenRoundsSec,
                "members" to block.members.map(::memberJson),
                // Only when set (#699), so an unnamed circuit's golden reads as it always has.
            ) + listOfNotNull(block.name?.let { "name" to it })
        }
    }

private fun memberJson(member: CircuitMember): Map<String, Any?> =
    optionals("exerciseId" to member.exerciseId, "configOverride" to member.configOverride?.let(::overrideJson))

private fun overrideJson(override: BlockConfigOverride): Map<String, Any?> =
    optionals("durationSec" to override.durationSec)

private fun programJson(program: Program): Map<String, Any?> =
    mapOf("id" to program.id, "name" to program.name, "weeks" to program.weeks.map(::weekJson))

private fun weekJson(week: ProgramWeek): Map<String, Any?> =
    when (week) {
        is ProgramWeek.Training -> {
            optionals(
                "week" to week.week,
                "day" to week.day,
                "workoutId" to week.workoutId,
                "notes" to week.notes,
                "overrides" to week.overrides?.map(::programOverrideJson),
            )
        }

        is ProgramWeek.RestDay -> {
            optionals("week" to week.week, "day" to week.day, "restDay" to true, "notes" to week.notes)
        }
    }

private fun programOverrideJson(override: ProgramOverride): Map<String, Any?> {
    val config = override.config.mapValues { (_, value) -> value.toRaw() }
    return when (override) {
        is ProgramOverride.ExerciseOverride -> {
            mapOf("kind" to "exercise", "exerciseId" to override.exerciseId, "config" to config)
        }

        is ProgramOverride.BlockOverride -> {
            mapOf("kind" to "block", "blockId" to override.blockId, "config" to config)
        }
    }
}

/** A merge result in the goldens' shape. A refusal's `day` is left out when the week has none. */
internal fun mergeJson(result: MergeResult): Map<String, Any?> =
    when (result) {
        is MergeResult.Ok -> {
            mapOf(
                "ok" to true,
                "library" to libraryJson(result.library),
                "summary" to
                    mapOf(
                        "newExercises" to result.summary.newExercises,
                        "updatedExercises" to result.summary.updatedExercises,
                        "newWorkouts" to result.summary.newWorkouts,
                        "updatedWorkouts" to result.summary.updatedWorkouts,
                        "newPrograms" to result.summary.newPrograms,
                        "updatedPrograms" to result.summary.updatedPrograms,
                    ),
            )
        }

        is MergeResult.Refused -> {
            mapOf("ok" to false, "error" to mergeErrorJson(result.error))
        }
    }

private fun mergeErrorJson(error: MergeError): Map<String, Any?> =
    when (error) {
        is MergeError.UnknownExercise -> {
            mapOf("kind" to "unknownExercise", "workoutId" to error.workoutId, "exerciseId" to error.exerciseId)
        }

        is MergeError.UnknownWorkout -> {
            optionals(
                "kind" to "unknownWorkout",
                "programId" to error.programId,
                "week" to error.week,
                "day" to error.day,
                "workoutId" to error.workoutId,
            )
        }

        is MergeError.UnknownNext -> {
            mapOf("kind" to "unknownNext", "exerciseId" to error.exerciseId, "nextId" to error.nextId)
        }

        is MergeError.NextOfOtherType -> {
            mapOf("kind" to "nextOfOtherType", "exerciseId" to error.exerciseId, "nextId" to error.nextId)
        }

        is MergeError.NextLoops -> {
            mapOf("kind" to "nextLoops", "exerciseId" to error.exerciseId)
        }
    }

/** A corpus op's `config:` as the patch it stands for: every value a number or a string. */
internal fun overrideConfig(config: Map<*, *>): Map<String, OverrideValue> =
    overrideValues(config.entries.associate { (key, value) -> key as String to value })

internal fun patchJson(patch: Map<String, OverrideValue>): Map<String, Any> =
    patch.mapValues { (_, value) -> value.toRaw() }

/**
 * TS's `asAuthored` is the target itself with the patch spread over it. Here it is only the patched
 * fields, raw, since a value like `sets: "abc"` has no typed home, so the goldens' whole object is put
 * back together from the target's own JSON with those fields laid over it.
 */
internal fun exerciseMergeJson(
    target: Exercise,
    merge: OverrideMerge<Exercise>,
): Map<String, Any?> =
    overrideMergeJson(
        merge,
        exerciseJson(merge.effective),
        exerciseJson(target) + ("config" to inOrder(camelCase(merge.asAuthored), configFields(target.config).second)),
    )

internal fun blockMergeJson(
    target: WorkoutBlock,
    merge: OverrideMerge<WorkoutBlock>,
): Map<String, Any?> =
    overrideMergeJson(
        merge,
        blockJson(merge.effective),
        inOrder(blockJson(target) + camelCase(merge.asAuthored), blockFields(target)),
    )

/**
 * [map]'s keys in the order of [fields], the shape's own. A plain `+` appends a key the target
 * didn't have, which is the same JSON but a different golden file. A key [fields] doesn't name goes
 * last; none can, since `asAuthored` holds only the target type's own overridable fields.
 */
private fun inOrder(
    map: Map<String, Any?>,
    fields: List<Pair<String, Any?>>,
): Map<String, Any?> {
    val order = fields.map { it.first }
    return map.entries
        .sortedBy { (key, _) -> order.indexOf(key).let { if (it < 0) order.size else it } }
        .associate { it.toPair() }
}

private fun overrideMergeJson(
    merge: OverrideMerge<*>,
    effective: Map<String, Any?>,
    asAuthored: Map<String, Any?>,
): Map<String, Any?> =
    mapOf(
        "effective" to effective,
        "asAuthored" to asAuthored,
        "report" to mapOf("refused" to merge.report.refused, "unknownKeys" to merge.report.unknownKeys),
    )

/**
 * A raw patch keyed as the domain model is. Every key but one is its snake_case name in camelCase;
 * `target_weight` is the exception, because the domain names the unit every stored weight is in.
 */
private fun camelCase(patch: Map<String, OverrideValue>): Map<String, Any?> =
    patch.entries.associate { (key, value) ->
        val name =
            if (key == "target_weight") {
                "targetWeightKg"
            } else {
                key.replace(Regex("_([a-z])")) { it.groupValues[1].uppercase() }
            }
        name to value.toRaw()
    }

internal fun resolvedJson(resolved: ResolvedWeek): Map<String, Any?> =
    mapOf("workout" to workoutJson(resolved.workout), "exercises" to resolved.exercises.map(::exerciseJson))
