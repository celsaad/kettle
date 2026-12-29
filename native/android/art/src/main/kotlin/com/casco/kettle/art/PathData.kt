package com.casco.kettle.art

private const val SPACE = """[ \t\r\n]*"""

private const val SEPARATOR = "$SPACE,?$SPACE"

/**
 * A number as Compose reads one, which is SVG's but for a leading `+`. Atomic, so `30` can't be split into
 * two to make up a count.
 */
private const val PATH_NUMBER = """(?>-?(?:\d+\.?\d*|\.\d+)(?:[eE][+-]?\d+)?)"""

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
    )

/** Each command's arguments as a pattern. An arc's flag is one digit, so it may run into what follows. */
private val PATTERNS =
    ARGUMENTS.mapValues { (_, names) ->
        val once = names.split(' ').joinToString(SEPARATOR) { if (it == FLAG) "[01]" else PATH_NUMBER }
        Regex(if (names.isEmpty()) SPACE else "$SPACE$once(?:$SEPARATOR$once)*$SPACE")
    }

/** One path command and what follows it, up to the next. `e` is an exponent's, never a command. */
private val COMMAND = Regex("""([A-DF-Za-df-z])([^A-DF-Za-df-z]*)""")

private val MOVE_FIRST = Regex("""$SPACE[Mm]""")

/**
 * What is wrong with [data] as SVG path syntax, or null. Compose, which draws the result, drops what it
 * can't read and draws the rest, so a number missing from an arc would ship the drawing without that
 * stroke.
 */
internal fun pathDataProblem(data: String): String? {
    if (MOVE_FIRST.matchAt(data, 0) == null) return "it has to start with a move"
    return COMMAND.findAll(data).firstNotNullOfOrNull { match ->
        val (command, rest) = match.destructured
        val takes = ARGUMENTS[command.uppercase()]
        when {
            takes == null -> "$command is no command"
            PATTERNS.getValue(command.uppercase()).matches(rest) -> null
            else -> "$command takes ${takes.ifEmpty { "nothing" }}, not \"${rest.trim()}\""
        }
    }
}
