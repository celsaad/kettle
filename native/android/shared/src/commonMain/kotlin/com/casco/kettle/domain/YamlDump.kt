package com.casco.kettle.domain

import it.krzeminski.snakeyaml.engine.kmp.api.Dump
import it.krzeminski.snakeyaml.engine.kmp.api.DumpSettings
import it.krzeminski.snakeyaml.engine.kmp.api.StreamDataWriter
import it.krzeminski.snakeyaml.engine.kmp.common.FlowStyle

/**
 * Writes a tree of maps, lists and scalars. The layout is not pinned, only that it reads back, so a
 * string that would load as something else (`"300"`, `"yes"`, `"null"`) is quoted by the same
 * resolver the loader uses.
 */
internal fun dumpYaml(value: Any?): String = yamlDump().dumpToString(wholeNumbers(value))

private fun yamlDump() = Dump(DumpSettings(schema = YamlCoreSchema, defaultFlowStyle = FlowStyle.BLOCK))

/**
 * [dumpYaml] of [tree], a loaded file's, or null where it couldn't be read back. An alias is a shared
 * reference, and a dump writes it out in full at each place, unknown keys included, which the schema
 * readers never walk. So one naming itself (`junk: &a [*a]`) has no end, and a few lines of aliases to
 * aliases have more than memory holds. Neither can be left to fail: Kotlin/Native can't catch a stack
 * overflow or an exhausted heap, and a stored library that ends the process ends every launch.
 *
 * The text is stopped as it is written, not worked out beforehand: folding and indentation can write
 * many times what the tree holds.
 */
internal fun dumpLoadedYaml(tree: Any?): String? {
    if (!isWritable(tree)) return null
    val out = CappedText()
    return try {
        yamlDump().dump(wholeNumbers(tree), out)
        out.toString()
    } catch (_: TextTooLongException) {
        null
    }
}

/**
 * Whether [tree] is no deeper than the loader takes, which its dump would have to meet anyway, and has
 * few enough nodes, each counted at every alias to it, for the dump to hold.
 */
internal fun isWritable(tree: Any?): Boolean = NodeBudget().covers(tree, depth = 1)

/** Stops at the first limit passed, so the walk is as bounded as what it allows. */
private class NodeBudget {
    private var left = MAX_WRITTEN_NODES

    fun covers(
        value: Any?,
        depth: Int,
    ): Boolean {
        left--
        if (depth > MAX_DEPTH || left < 0) return false
        return when (value) {
            is Map<*, *> -> value.all { (key, item) -> covers(key, depth + 1) && covers(item, depth + 1) }
            is List<*> -> value.all { covers(it, depth + 1) }
            else -> true
        }
    }
}

/** What a dump has written, up to the most the loader reads. Chars, as in `writeLibraryFile`. */
private class CappedText : StreamDataWriter {
    private val text = StringBuilder()

    override fun write(str: String) = write(str, 0, str.length)

    override fun write(
        str: String,
        off: Int,
        len: Int,
    ) {
        if (text.length + len > MAX_YAML_CODE_POINTS) throw TextTooLongException()
        text.append(str, off, off + len)
    }

    override fun toString() = text.toString()
}

private class TextTooLongException : Exception()

/** Keys and values both count. Thousands of exercises, far past any library a person keeps. */
private const val MAX_WRITTEN_NODES = 250_000

/**
 * Writes a whole `Double` as the integer it is, `rest_sec: 90` rather than `90.0`, as js-yaml writes a
 * JS number. The files are hand-edited, and a save shouldn't rewrite every number in them. Both read
 * back as the same `Double`. Negative zero is left alone, since `0` would read back as positive zero.
 */
private fun wholeNumbers(value: Any?): Any? =
    when (value) {
        is Double -> {
            val negativeZero = value == 0.0 && 1 / value < 0
            if (isSafeWhole(value) && !negativeZero) value.toLong() else value
        }

        is Map<*, *> -> {
            value.mapValues { (_, item) -> wholeNumbers(item) }
        }

        is List<*> -> {
            value.map(::wholeNumbers)
        }

        else -> {
            value
        }
    }

/**
 * A mapping for [dumpYaml], in the order given, with every null left out: each nullable a writer hands
 * it is an optional, and `key: null` would read back as a refusal.
 */
internal fun optionals(vararg entries: Pair<String, Any?>): Map<String, Any?> =
    entries.filter { it.second != null }.toMap(LinkedHashMap())
