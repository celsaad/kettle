package com.casco.kettle.art

/** One path command and what follows it, up to the next. `e` is an exponent's, never a command. */
private val COMMAND = Regex("""([A-DF-Za-df-z])([^A-DF-Za-df-z]*)""")

private val PATH_NUMBER = Regex("""[+-]?(\d+\.?\d*|\.\d+)([eE][+-]?\d+)?""")

private const val FLAG = "flag"

/** What each path command takes, or takes again for each repeat it leaves unwritten. */
private val ARGUMENTS =
    mapOf(
        "M" to "x y",
        "L" to "x y",
        "H" to "x",
        "V" to "y",
        "C" to "x1 y1 x2 y2 x y",
        "S" to "x2 y2 x y",
        "Q" to "x1 y1 x y",
        "T" to "x y",
        "A" to "rx ry rotation $FLAG $FLAG x y",
        "Z" to "",
    ).mapValues { (_, names) -> names.split(' ').filter(String::isNotEmpty) }

/**
 * What is wrong with [data] as SVG path syntax, or null. Compose, which draws the result, reads past what
 * it can't use, so a number dropped from an arc would ship the drawing with that stroke missing.
 */
internal fun pathDataProblem(data: String): String? {
    val commands = COMMAND.findAll(data).toList()
    val startsWithMove = data.trimStart().startsWith("M", ignoreCase = true)
    return if (startsWithMove) {
        commands.firstNotNullOfOrNull { commandProblem(it.groupValues[1], it.groupValues[2]) }
    } else {
        "it has to start with a move"
    }
}

private fun commandProblem(
    command: String,
    rest: String,
): String? {
    val takes = ARGUMENTS[command.uppercase()] ?: return "$command is no command"
    val numbers = PATH_NUMBER.findAll(rest).map { it.value }.toList()
    val complete = if (takes.isEmpty()) numbers.isEmpty() else numbers.isNotEmpty() && numbers.size % takes.size == 0
    return when {
        PATH_NUMBER.replace(rest, "").any { it != ',' && !it.isWhitespace() } -> {
            "$command takes only numbers"
        }

        !complete -> {
            "$command takes ${takes.size} numbers, not ${numbers.size}"
        }

        numbers.withIndex().any { (i, number) -> takes[i % takes.size] == FLAG && number !in setOf("0", "1") } -> {
            "$command's flags are 0 or 1"
        }

        else -> {
            null
        }
    }
}
