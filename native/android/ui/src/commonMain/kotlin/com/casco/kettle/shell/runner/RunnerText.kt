package com.casco.kettle.shell.runner

import com.casco.kettle.domain.CircuitPosition
import com.casco.kettle.domain.IntervalProgress
import com.casco.kettle.domain.LoggedUnit
import com.casco.kettle.domain.PreviousSet
import com.casco.kettle.domain.StepPreview
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.jsNumber
import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.shell.i18n.timeText
import com.casco.kettle.shell.i18n.weightText
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.format_adHocSession
import com.casco.kettle.ui.res.format_metres
import com.casco.kettle.ui.res.format_oneRepMax
import com.casco.kettle.ui.res.format_previous_bodyweight
import com.casco.kettle.ui.res.format_previous_hold
import com.casco.kettle.ui.res.format_previous_loaded
import com.casco.kettle.ui.res.format_previous_loadedDistance
import com.casco.kettle.ui.res.format_rep
import com.casco.kettle.ui.res.format_rep_zero
import com.casco.kettle.ui.res.preview_interval
import com.casco.kettle.ui.res.preview_noTarget
import com.casco.kettle.ui.res.preview_repsTarget
import com.casco.kettle.ui.res.preview_round
import com.casco.kettle.ui.res.preview_roundOf
import com.casco.kettle.ui.res.preview_set
import com.casco.kettle.ui.res.session_logged_minute
import com.casco.kettle.ui.res.session_logged_rest
import com.casco.kettle.ui.res.session_logged_round
import com.casco.kettle.ui.res.session_logged_roundBodyweight
import com.casco.kettle.ui.res.session_logged_roundHold
import com.casco.kettle.ui.res.session_logged_roundLoaded
import com.casco.kettle.ui.res.session_logged_roundLoadedDistance
import com.casco.kettle.ui.res.session_logged_setBodyweight
import com.casco.kettle.ui.res.session_logged_setHold
import com.casco.kettle.ui.res.session_logged_setLoaded
import com.casco.kettle.ui.res.session_logged_setLoadedDistance
import org.jetbrains.compose.resources.StringResource

// The runner's words, as RN's formatter and the session components assembled them. In one
// place because `:strings` numbers a key's placeholders in the alphabetical order of their names, not
// in the order they read: `preview.interval` is (progress, variant). Every call here is in that
// order, and the Compose tests in `pt` catch one that isn't. User data (names, notes) goes in verbatim.

/** The workout's name verbatim, or the ad-hoc stand-in. */
fun Strings.sessionName(workoutName: String?): String = workoutName ?: getString(Res.string.format_adHocSession)

internal fun Strings.reps(count: Long): String =
    pluralText(Res.plurals.format_rep, Res.string.format_rep_zero, count.toInt())

/**
 * What Undo would take back, after "Logged": "set 1 · 10 × 48.5 lb", "round 3", or the entry's name. A
 * circuit's member logs a round, which "set 2" read as a second set of the same move (#473), and says
 * whose round, "Pull-ups · round 2 · 6 × 20 kg", since the rest it shows on is between two moves.
 */
fun Strings.loggedText(
    logged: LoggedUnit,
    units: UnitSystem,
): String =
    when (logged) {
        is LoggedUnit.Set -> {
            setText(logged.number, logged.circuitExercise, logged.set, units)
        }

        is LoggedUnit.Round -> {
            getString(Res.string.session_logged_round, "${logged.number}")
        }

        is LoggedUnit.Minute -> {
            getString(Res.string.session_logged_minute, "${logged.number}")
        }

        is LoggedUnit.Entry -> {
            logged.exerciseName ?: getString(Res.string.session_logged_rest)
        }
    }

/**
 * One logged set after its number, "set 2 · 8 × 60 kg", or a circuit member's, which is its round, after
 * its [circuitExercise] name verbatim: "Pull-ups · round 2 · 6 × 20 kg". The name sorts between the
 * index and the rest of the placeholders, so it slots in second whichever key is said.
 */
private fun Strings.setText(
    number: Int,
    circuitExercise: String?,
    set: PreviousSet,
    units: UnitSystem,
): String {
    val lead = listOfNotNull("$number", circuitExercise)

    // getString only takes varargs, and the copy the spread makes is of two to four strings, once a rest.
    @Suppress("SpreadOperator")
    fun say(
        setKey: StringResource,
        roundKey: StringResource,
        vararg rest: String,
    ) = getString(if (circuitExercise == null) setKey else roundKey, *(lead + rest).toTypedArray())

    return when (set) {
        is PreviousSet.Hold -> {
            say(Res.string.session_logged_setHold, Res.string.session_logged_roundHold, timeText(set.holdSec))
        }

        is PreviousSet.LoadedDistance -> {
            val kg = set.weightKg?.takeIf { it > 0 }
            if (kg == null) {
                say(Res.string.session_logged_setHold, Res.string.session_logged_roundHold, timeText(set.durationSec))
            } else {
                say(
                    Res.string.session_logged_setLoadedDistance,
                    Res.string.session_logged_roundLoadedDistance,
                    timeText(set.durationSec),
                    weightText(kg, units),
                )
            }
        }

        is PreviousSet.Reps -> {
            val kg = set.weightKg?.takeIf { it > 0 }
            if (kg == null) {
                say(Res.string.session_logged_setBodyweight, Res.string.session_logged_roundBodyweight, reps(set.reps))
            } else {
                say(
                    Res.string.session_logged_setLoaded,
                    Res.string.session_logged_roundLoaded,
                    "${set.reps}",
                    weightText(kg, units),
                )
            }
        }
    }
}

/**
 * A rest's line under "Next: Squat" (#473), as the board writes it: "Set 2 of 4 · 48.5 lb · 8–12 reps".
 * In a circuit a set or hold's [circuit] round stands in for the set, since a member's set there is the
 * round; the load is what the set will open on ([openingLoadKg]), so the rest and the set can't disagree.
 */
@Suppress("CyclomaticComplexMethod") // one branch per kind of preview: splitting it would hide a missing one
fun Strings.previewDetail(
    preview: StepPreview,
    circuit: CircuitPosition?,
    loadKg: Double?,
    units: UnitSystem,
): String {
    val round = circuit?.let { getString(Res.string.preview_roundOf, "${it.round}", "${it.rounds}") }
    val parts =
        when (preview) {
            is StepPreview.Hold -> {
                listOf(
                    round ?: getString(Res.string.preview_set, "${preview.setIndex}", "${preview.setTotal}"),
                    preview.target?.let { holdTargetText(it) } ?: getString(Res.string.preview_noTarget),
                )
            }

            is StepPreview.Reps -> {
                listOfNotNull(
                    round ?: getString(Res.string.preview_set, "${preview.setIndex}", "${preview.setTotal}"),
                    loadKg?.takeIf { it > 0 }?.let { weightText(it, units) },
                    // A single target is a count, so it takes the plural forms: "1 rep", not "1 reps".
                    preview.target.max?.let { getString(Res.string.preview_repsTarget, repsTargetText(preview.target)) }
                        ?: reps(preview.target.min),
                )
            }

            is StepPreview.LoadedDistance -> {
                loadedDistancePreview(preview, round, loadKg, units)
            }

            is StepPreview.Interval -> {
                // Unchanged (#473 named the reps line): an interval's own round, which in a circuit a HIIT
                // member runs all of on each visit, so the circuit's round would misname it.
                val progress =
                    when (val at = preview.progress) {
                        is IntervalProgress.Round -> getString(Res.string.preview_round, "${at.index}", "${at.total}")
                        is IntervalProgress.Seconds -> timeText(at.seconds)
                    }
                listOf(getString(Res.string.preview_interval, progress, variantName(preview.variant)))
            }
        }
    return parts.joinToString(" · ")
}

/** "Set 2 of 4 · 50 m · 152 kg", or the circuit's [round] for the set. */
private fun Strings.loadedDistancePreview(
    preview: StepPreview.LoadedDistance,
    round: String?,
    loadKg: Double?,
    units: UnitSystem,
): List<String> =
    listOfNotNull(
        round ?: getString(Res.string.preview_set, "${preview.setIndex}", "${preview.setTotal}"),
        getString(Res.string.format_metres, jsNumber(preview.distanceMeters)),
        loadKg?.takeIf { it > 0 }?.let { weightText(it, units) },
    )

/**
 * "Last time · 60 kg × 8 reps", or the bodyweight and hold forms. A loaded distance's is "Last time ·
 * 152 kg · 0:41", adding "· 40 m" when that entry's distance isn't [distanceMeters], today's (#669).
 */
fun Strings.previousSetText(
    previous: PreviousSet,
    units: UnitSystem,
    distanceMeters: Double? = null,
): String =
    when (previous) {
        is PreviousSet.LoadedDistance -> {
            val kg = previous.weightKg?.takeIf { it > 0 }
            val time = timeText(previous.durationSec)
            val text =
                kg?.let { getString(Res.string.format_previous_loadedDistance, time, weightText(it, units)) }
                    ?: getString(Res.string.format_previous_hold, time)
            val distance =
                getString(Res.string.format_metres, jsNumber(previous.distanceMeters))
                    .takeIf { previous.distanceMeters != distanceMeters }
            listOfNotNull(text, distance).joinToString(" · ")
        }

        is PreviousSet.Hold -> {
            getString(Res.string.format_previous_hold, timeText(previous.holdSec))
        }

        is PreviousSet.Reps -> {
            val kg = previous.weightKg?.takeIf { it > 0 }
            if (kg == null) {
                getString(Res.string.format_previous_bodyweight, reps(previous.reps))
            } else {
                getString(Res.string.format_previous_loaded, reps(previous.reps), weightText(kg, units))
            }
        }
    }

fun Strings.oneRepMaxText(
    kg: Double,
    units: UnitSystem,
): String = getString(Res.string.format_oneRepMax, weightText(kg, units))
