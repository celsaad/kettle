package com.casco.kettle.domain

/**
 * A program, read, held by `conformance/library.yaml`. Every refinement here is gated by
 * [SchemaReader.refined], so which of them a document reports matches the zod the format began in.
 */
internal fun SchemaReader.program(
    value: Any?,
    path: Path,
): Program? {
    val fields = fields(value, path) ?: return null
    return refined(fields, {
        val id = fields.required("id", SchemaReader::nonEmpty)
        val name = fields.required("name", SchemaReader::nonEmpty)
        val weeks = fields.required("weeks") { v, p -> list(v, p, minSize = 1) { item, at -> week(item, at) } }
        if (id != null && name != null && weeks != null) Program(id, name, weeks) else null
    }) {
        val weeks = it.rawItems("weeks")
        slotRule(it.rawString("id").orEmpty(), weeks)
        if (weeks.all(::isRestDay)) {
            refuse(it.path + "weeks", "needs at least one week that runs a workout", fatal = false)
        }
    }
}

/**
 * The slot rule (#461). A slot is its `(week, day)`, the pair a logged session records, so that pair
 * has to name one slot: a week with one slot may leave `day` out, and a week with two or more labels
 * every slot, each differently. Each slot that breaks it is refused at its own `day`, in slot order,
 * and recorded for Import's message ([SchemaReader.slotClashes]). A label is blank and compared as
 * the program editor saves it, trimmed, so `A` and `A ` are one label; JavaScript's trim, so no
 * platform's idea of whitespace decides it ([jsTrim]).
 */
private fun SchemaReader.slotRule(
    programId: String,
    weeks: List<Fields>,
) {
    weeks.groupBy(::weekNumber).values.filter { it.size > 1 }.forEach { slots ->
        val seen = mutableSetOf<String>()
        slots.forEach { slot ->
            val day = slot.rawString("day")?.let(::jsTrim).orEmpty()
            val week = slot.rawNumber("week")!!.toLong()
            val refusal =
                when {
                    day.isEmpty() -> SlotClash(programId, week, null) to UNLABELLED_SLOT
                    !seen.add(day) -> SlotClash(programId, week, day) to REPEATED_SLOT
                    else -> null
                }
            refusal?.let { (clash, message) ->
                slotClashes += clash
                refuse(slot.path + "day", message, fatal = false)
            }
        }
    }
}

/**
 * Which week a slot is in: `1` and `1.0` are one week, `0` and `-0.0` too. Adding `0.0` folds the
 * negative zero that a boxed `Double` comparison would otherwise keep apart.
 */
private fun weekNumber(week: Fields): Double = week.rawNumber("week")!! + 0.0

/** The slot rule's two refusals, which `LibrarySchemaFileTest` names as refinements the file can't state. */
internal const val UNLABELLED_SLOT = "a week with more than one slot labels each with a day"

internal const val REPEATED_SLOT = "repeats another slot's day in its week"

private fun isRestDay(week: Fields): Boolean = week.raw("rest_day") == true

private fun SchemaReader.week(
    value: Any?,
    path: Path,
): ProgramWeek? {
    val fields = fields(value, path) ?: return null
    return refined(fields, { readWeek(fields) }) {
        val rest = isRestDay(it)
        val workout = it.path + "workout"
        if (!rest && !it.has("workout")) refuse(workout, "needs a workout unless rest_day: true", fatal = false)
        if (rest && it.has("workout")) refuse(workout, "a rest_day week cannot name a workout", fatal = false)
        if (rest &&
            it.has("overrides")
        ) {
            refuse(it.path + "overrides", "a rest_day week has nothing to override", fatal = false)
        }
    }
}

/**
 * Both shapes read every key, so a key the other shape forbids is still type-checked. `rest_day:
 * false` is a training week, and the writer never emits it.
 */
private fun SchemaReader.readWeek(fields: Fields): ProgramWeek? {
    val week = fields.required("week", positiveInteger)
    val day = fields.optional("day", SchemaReader::string)
    val workout = fields.optional("workout", SchemaReader::nonEmpty)
    val restDay = fields.optional("rest_day", SchemaReader::boolean)
    val notes = fields.optional("notes", SchemaReader::string)
    val overrides = fields.optional("overrides") { v, p -> list(v, p) { item, at -> override(item, at) } }
    return when {
        week == null -> null

        restDay == true -> ProgramWeek.RestDay(week, day, notes)

        // The refinement refuses a training week without a workout, so this null is never the result.
        workout == null -> null

        else -> ProgramWeek.Training(week, day, workout, notes, overrides)
    }
}

/** Targets exactly one of an exercise or a circuit block. An empty id counts as no target, as in TS. */
private fun SchemaReader.override(
    value: Any?,
    path: Path,
): ProgramOverride? {
    val fields = fields(value, path) ?: return null
    return refined(fields, {
        val exercise = fields.optional("exercise", SchemaReader::nonEmpty)
        val block = fields.optional("block", SchemaReader::nonEmpty)
        val config = fields.required("config", overrideConfig)
        when {
            config == null -> null
            block != null -> ProgramOverride.BlockOverride(block, config)
            exercise != null -> ProgramOverride.ExerciseOverride(exercise, config)
            else -> null
        }
    }) {
        val targets = listOf("exercise", "block").count { key -> it.rawString(key).orEmpty().isNotEmpty() }
        if (targets != 1) refuse(it.path, "must specify exactly one of exercise or block", fatal = false)
    }
}

/**
 * `z.record(z.string(), z.union([z.number(), z.string()]))`: a free-form patch, checked only when it
 * is applied. Keys arrive as whatever the loader typed them; js-yaml makes every key a string first,
 * so [jsKey] does the same. The loader has already refused two keys that spell the same, so no value
 * is lost doing it.
 */
private val overrideConfig: Read<Map<String, OverrideValue>> = { value, path ->
    if (value !is Map<*, *>) {
        refuse(path, "expected a mapping")
    } else {
        val entries =
            value.entries.map { (key, item) ->
                val name = jsKey(key)
                name to overrideValue(item, path + name)
            }
        if (entries.any { it.second == null }) null else entries.associate { (name, item) -> name to item!! }
    }
}

private fun SchemaReader.overrideValue(
    value: Any?,
    path: Path,
): OverrideValue? =
    when {
        value is String -> OverrideValue.Text(value)
        value is Number && value.toDouble().isFinite() -> OverrideValue.Numeric(value.toDouble())
        else -> refuse(path, "expected a number or a string")
    }
