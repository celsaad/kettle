package com.casco.kettle.domain

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlin.math.abs
import kotlin.time.Instant

/**
 * One exercise's trend over a window. [points] and [sessions] are oldest first.
 */
data class ExerciseProgress(
    val exerciseId: String,
    val kind: RecordKind,
    val points: List<Double>,
    val latest: Double,
    val delta: Double,
    /** When the most recent session in the window started. */
    val lastTrainedAt: Instant,
    val bestEver: Boolean,
    val sessions: List<ProgressSession>,
    /** A loaded distance never logged with a load charts its time instead (#669), where down is good. */
    val timeLine: Boolean = false,
) {
    /** [delta] in the direction that is better: a for time's falling time is a gain (#650). */
    val gain: Double get() = if (kind.lowerIsBetter || timeLine) -delta else delta
}

/**
 * [at] is when the session started. An [Instant] rather than the file's string, where RN keeps the
 * string: the selector has already parsed it, and every reader of it needs it as a time.
 */
data class ProgressSession(
    val at: Instant,
    val value: Double,
    val newBest: Boolean,
)

/** Getting stronger, split the way it renders. */
data class ProgressView(
    val movers: List<ExerciseProgress>,
    val steady: List<ExerciseProgress>,
    val fixedHoldsLeftOut: Int,
)

/**
 * How far back Getting stronger looks, and the progress screen a row opens with it: one constant, so a
 * row and the chart behind it never measure different windows. Eight weeks: four is two or three
 * sessions of most exercises, which is not a trend; eight is long enough for a number to move and short
 * enough to still be about what you're doing now.
 */
const val TREND_WEEKS = 8

/**
 * Per-exercise progress over the last [weeks] weeks before [now], over the window [trendWindowStart] gives.
 *
 * A `startedAt` that isn't an instant is left out, as RN's `new Date` comparisons leave out an invalid
 * date. Ties in the order break on the id by code unit, where RN's `localeCompare` collates; the two
 * differ only between ids that differ by case or punctuation, trained on the same instant.
 */
fun exerciseProgress(
    sessions: List<Session>,
    exercises: List<Exercise>,
    weeks: Int,
    now: Instant,
    zone: TimeZone,
): ProgressView {
    val windowStart = trendWindowStart(now, weeks, zone)
    val fixedHolds = exercises.filter(::isFixedTargetHold).map { it.id }.toSet()

    // The whole log, oldest first: whether a value is a best depends on everything before the window.
    val finished =
        sessions
            .mapNotNull { session -> session.startedInstant()?.let { session to it } }
            .filter { (session, startedAt) -> session.endedAt != null && startedAt <= now }
            .sortedBy { (_, startedAt) -> startedAt }
    val walk = walkLog(finished, windowStart)

    // Two sessions minimum, of the kind the latest competed on. Fixed holds are counted only past that
    // floor, so the note the screen shows is about rows that would otherwise have been there.
    val trends =
        walk.windowed.mapNotNull { (exerciseId, points) ->
            val last = points.last()
            linePoints(points, last)
                .takeIf { it.size >= 2 }
                ?.let { exerciseId to it }
        }
    val (fixed, measured) = trends.partition { (exerciseId) -> exerciseId in fixedHolds }
    val rows =
        measured.map { (exerciseId, points) ->
            // Trained when last logged, not when last charted: a loaded distance's line can leave out its
            // newest session, an unloaded one among loaded (#693 review).
            val trainedAt =
                walk.windowed
                    .getValue(exerciseId)
                    .last()
                    .at
            row(exerciseId, points, walk.records, windowStart, trainedAt)
        }

    val byRecency =
        compareByDescending<ExerciseProgress> { it.lastTrainedAt }.thenBy { it.exerciseId }
    val gainsFirst =
        compareBy<ExerciseProgress> { it.gain <= 0 }
            .thenByDescending { abs(it.delta) / maxOf(it.points.first(), 1.0) }
            .then(byRecency)
    return ProgressView(
        movers = rows.filter { it.delta != 0.0 }.sortedWith(gainsFirst),
        steady = rows.filter { it.delta == 0.0 }.sortedWith(byRecency),
        fixedHoldsLeftOut = fixed.size,
    )
}

/** Each exercise's points inside the window, and every best across the whole log, by [recordKey]. */
private class Walk(
    val windowed: Map<String, List<Point>>,
    val records: Map<String, Record>,
)

/**
 * One pass over [finished], oldest first: a point per exercise and kind per session, at the better of
 * two entries for one exercise, marked when it beat everything logged before it.
 */
private fun walkLog(
    finished: List<Pair<Session, Instant>>,
    windowStart: Instant,
): Walk {
    val windowed = LinkedHashMap<String, MutableList<Point>>()
    val records = HashMap<String, Record>()
    for ((session, startedAt) in finished) {
        val inSession = LinkedHashMap<String, Point>()
        for (entry in session.entries) {
            val best = entryBest(entry) ?: continue
            val key = recordKey(entry.exercise, best.kind)
            val held = inSession[key]?.best
            if (held == null || best beats held) {
                inSession[key] = Point(entry.exercise, startedAt, best.kind, best.value, best, newBest = false)
            }
        }
        for ((key, point) in inSession) {
            val record = records[key]
            val newBest = record != null && point.best beats record.best
            if (record == null || newBest) records[key] = Record(point.best, raisedAt = startedAt.takeIf { newBest })
            // A for time's line is its finished times (#650): an unfinished run counts for its record only.
            val charted = point.best.forTime?.finished != false
            if (startedAt >= windowStart && charted) {
                windowed.getOrPut(point.exercise) { mutableListOf() } += point.copy(newBest = newBest)
            }
        }
    }
    return Walk(windowed, records)
}

private fun row(
    exerciseId: String,
    points: List<Point>,
    records: Map<String, Record>,
    windowStart: Instant,
    lastTrainedAt: Instant,
): ExerciseProgress {
    val values = points.map { it.value }
    val latest = values.last()
    val record = records.getValue(recordKey(exerciseId, points.last().kind))
    return ExerciseProgress(
        exerciseId = exerciseId,
        kind = points.last().kind,
        points = values,
        latest = latest,
        delta = latest - values.first(),
        lastTrainedAt = lastTrainedAt,
        bestEver =
            points.last().best.rank == record.best.rank && record.raisedAt != null && record.raisedAt >= windowStart,
        sessions = points.map { ProgressSession(it.at, it.value, it.newBest) },
        timeLine =
            points
                .last()
                .best.loadedDistance
                ?.loaded == false,
    )
}

/**
 * The points one line charts: those of the kind the latest competed on, over the same race. A loaded
 * distance's line holds the newest distance only, and is its load as soon as any entry there carried
 * one, its time otherwise (#669). A point's value is already the load or the time to match.
 *
 * "Any entry" is read at the newest distance, since a change of distance restarts the line: loads from
 * an earlier distance don't turn this one's time line into a load line. Once the line is the load, an
 * unloaded session at that distance has no load to plot and is left off it, though it still counts as
 * trained.
 */
private fun linePoints(
    points: List<Point>,
    last: Point,
): List<Point> {
    val same = points.filter { it.kind == last.kind && sameRace(it, last) }
    val distance = last.best.loadedDistance?.distanceMeters ?: return same
    val atDistance = same.filter { it.best.loadedDistance?.distanceMeters == distance }
    return if (atDistance.any { it.best.loadedDistance?.loaded == true }) {
        atDistance.filter { it.best.loadedDistance?.loaded == true }
    } else {
        atDistance
    }
}

/**
 * Where a window of [weeks] before [now] starts: calendar days in [zone], as RN's `setDate` counts
 * them, so a window across a DST change isn't an hour short. Public so the progress chart's axis starts
 * where the row's "since" does.
 */
fun trendWindowStart(
    now: Instant,
    weeks: Int,
    zone: TimeZone,
): Instant = now.minus(weeks * DAYS_PER_WEEK, DateTimeUnit.DAY, zone)

/** Falls back to the raw id for an exercise since deleted from the library: user data either way. */
fun exerciseName(
    exercises: List<Exercise>,
    id: String,
): String = exercises.firstOrNull { it.id == id }?.name ?: id

private data class Point(
    val exercise: String,
    val at: Instant,
    val kind: RecordKind,
    val value: Double,
    val best: EntryBest,
    val newBest: Boolean,
)

/**
 * Whether two points are times over the same race: a for time's line holds only the newest rounds and
 * load, since a time over 4 rounds or a heavier bar isn't a slower 3-round time (#650). Every other kind
 * charts one number throughout.
 */
private fun sameRace(
    point: Point,
    last: Point,
): Boolean {
    val run = point.best.forTime
    val latest = last.best.forTime
    return run == null || latest == null ||
        (run.roundsCompleted == latest.roundsCompleted && run.weightKg == latest.weightKg)
}

/** The best so far for one exercise and kind, and when it was last raised by beating an earlier one. */
private data class Record(
    val best: EntryBest,
    val raisedAt: Instant?,
)

/** A timed hold the runner ends at one fixed target, so its logged time is a copy of its config. */
internal fun isFixedTargetHold(exercise: Exercise): Boolean {
    val config = exercise.config as? ExerciseConfig.TimedHold ?: return false
    val min = config.holdSecMin
    return min != null && min > 0 && (config.holdSecMax == null || config.holdSecMax == min)
}

internal const val DAYS_PER_WEEK = 7
