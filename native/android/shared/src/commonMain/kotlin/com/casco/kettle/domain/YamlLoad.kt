package com.casco.kettle.domain

import it.krzeminski.snakeyaml.engine.kmp.api.ConstructNode
import it.krzeminski.snakeyaml.engine.kmp.api.Dump
import it.krzeminski.snakeyaml.engine.kmp.api.DumpSettings
import it.krzeminski.snakeyaml.engine.kmp.api.Load
import it.krzeminski.snakeyaml.engine.kmp.api.LoadSettings
import it.krzeminski.snakeyaml.engine.kmp.api.lowlevel.Parse
import it.krzeminski.snakeyaml.engine.kmp.common.FlowStyle
import it.krzeminski.snakeyaml.engine.kmp.common.ScalarStyle
import it.krzeminski.snakeyaml.engine.kmp.constructor.ConstructYamlNull
import it.krzeminski.snakeyaml.engine.kmp.constructor.core.ConstructYamlCoreBool
import it.krzeminski.snakeyaml.engine.kmp.constructor.core.ConstructYamlCoreInt
import it.krzeminski.snakeyaml.engine.kmp.events.AliasEvent
import it.krzeminski.snakeyaml.engine.kmp.events.CollectionEndEvent
import it.krzeminski.snakeyaml.engine.kmp.events.CollectionStartEvent
import it.krzeminski.snakeyaml.engine.kmp.events.DocumentStartEvent
import it.krzeminski.snakeyaml.engine.kmp.events.Event
import it.krzeminski.snakeyaml.engine.kmp.events.MappingStartEvent
import it.krzeminski.snakeyaml.engine.kmp.events.NodeEvent
import it.krzeminski.snakeyaml.engine.kmp.events.ScalarEvent
import it.krzeminski.snakeyaml.engine.kmp.exceptions.ConstructorException
import it.krzeminski.snakeyaml.engine.kmp.exceptions.Mark
import it.krzeminski.snakeyaml.engine.kmp.exceptions.YamlEngineException
import it.krzeminski.snakeyaml.engine.kmp.nodes.Node
import it.krzeminski.snakeyaml.engine.kmp.nodes.ScalarNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.Tag
import it.krzeminski.snakeyaml.engine.kmp.resolver.BaseScalarResolver
import it.krzeminski.snakeyaml.engine.kmp.resolver.CoreScalarResolver
import it.krzeminski.snakeyaml.engine.kmp.resolver.ScalarResolver
import it.krzeminski.snakeyaml.engine.kmp.scanner.ScannerImpl
import it.krzeminski.snakeyaml.engine.kmp.scanner.StreamReader
import it.krzeminski.snakeyaml.engine.kmp.schema.Schema
import it.krzeminski.snakeyaml.engine.kmp.tokens.ScalarToken
import it.krzeminski.snakeyaml.engine.kmp.tokens.Token

/**
 * The YAML loader for the app's files: snakeyaml-engine-kmp, the multiplatform port of
 * snakeyaml-engine, held to what `js-yaml` 5 does. Those are the
 * rules in `conformance/README.md`, and each departure from the engine's defaults below is one of
 * them.
 *
 * Why this library: it is a YAML 1.2 loader, so the core schema is native rather than bolted on, and
 * it builds a plain tree of maps, lists and scalars for the validator to walk. A type-directed
 * decoder (kaml, or kotlinx.serialization over any parser) reads each scalar as the field's type,
 * which accepts an unquoted `300` where a string is required. It is also the one library that
 * reaches the iOS targets M8 needs with the same engine, so there is one loader to keep in line with
 * js-yaml, not two.
 */
internal sealed interface YamlLoad {
    data class Loaded(
        val value: Any?,
    ) : YamlLoad

    data class Invalid(
        val detail: String,
    ) : YamlLoad
}

internal fun loadYaml(text: String): YamlLoad =
    try {
        // Separate passes before anything is built. The events: more than MAX_ALIASES aliases are
        // refused, and depth is counted without the composer's recursion. A bomb under that count
        // loads, as shared references; what keeps it harmless is that the schema readers never walk
        // a value they refuse or don't know (SchemaReader), so a new whole-tree walk has to ask
        // [isWritable] first, as the repair does. The tokens: they alone say where a `-` was, and
        // how a line was indented (see [checkTokens]).
        (checkEvents(text) ?: checkTokens(text))?.let(YamlLoad::Invalid)
            ?: YamlLoad.Loaded(Load(loadSettings).loadOne(text))
    } catch (error: YamlEngineException) {
        YamlLoad.Invalid(error.message.orEmpty())
    }

/**
 * Writes a tree of maps, lists and scalars. The layout is not pinned, only that it reads back, so a
 * string that would load as something else (`"300"`, `"yes"`, `"null"`) is quoted by the same
 * resolver the loader uses.
 */
internal fun dumpYaml(value: Any?): String =
    Dump(DumpSettings(schema = YamlCoreSchema, defaultFlowStyle = FlowStyle.BLOCK)).dumpToString(wholeNumbers(value))

/**
 * Whether [tree], a loaded file's, can be written out by [dumpYaml] and read back. An alias is a shared
 * reference, and a dump writes it out in full at each place, unknown keys included, which the schema
 * readers never walk. So one naming itself (`junk: &a [*a]`) has no end, and a few lines of aliases to
 * aliases have more than memory holds. Neither can be left to fail: Kotlin/Native can't catch a stack
 * overflow or an exhausted heap, and a stored library that ends the process ends every launch.
 *
 * The depth and the text are the loader's own limits, which the written file would have to meet anyway.
 * [MAX_WRITTEN_NODES] is for the heap, which that much text in tiny nodes could still exhaust.
 */
internal fun isWritable(tree: Any?): Boolean = WriteBudget().covers(tree, depth = 1)

/** Stops at the first limit passed, so the walk is as bounded as what it allows. */
private class WriteBudget {
    private var nodes = MAX_WRITTEN_NODES
    private var chars = MAX_YAML_CODE_POINTS

    fun covers(
        value: Any?,
        depth: Int,
    ): Boolean {
        nodes--
        if (value is String) chars -= value.length
        if (depth > MAX_DEPTH || nodes < 0 || chars < 0) return false
        return when (value) {
            is Map<*, *> -> value.all { (key, item) -> covers(key, depth + 1) && covers(item, depth + 1) }
            is List<*> -> value.all { covers(it, depth + 1) }
            else -> true
        }
    }
}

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

/** js-yaml's `maxAliases`. The engine's own limit counts only aliases to collections. */
private const val MAX_ALIASES = 1000

/**
 * js-yaml's `maxDepth: 100` counts its own parse calls, not nodes, so the depth it allows depends on
 * syntax. Measured under a top-level mapping, which every file the app reads is, it allows 100 nodes
 * deep for flow collections, block mappings and mixed nesting, and 99 for a chain of block
 * sequences. Counting nodes matches all of those but the last. Nobody nests a workout 99 deep; the
 * limit is here so a hostile file can't overflow the composer's recursion.
 */
private const val MAX_DEPTH = 100

private fun checkEvents(text: String): String? {
    var aliases = 0
    var depth = 0
    var deepest = 0
    var sawDocument = false
    val keys = MappingKeys()
    var keyError: String? = null
    // The parser is a state machine, not a recursion, so walking every event of a hostile file is
    // linear in its length and needs no early exit.
    for (event in Parse(loadSettings).parse(text)) {
        keyError = keyError ?: keys.visit(event)
        when (event) {
            is DocumentStartEvent -> sawDocument = true
            is AliasEvent -> aliases++
            is CollectionStartEvent -> deepest = maxOf(deepest, ++depth)
            is CollectionEndEvent -> depth--
            is ScalarEvent -> deepest = maxOf(deepest, depth + 1)
            else -> Unit
        }
    }
    return when {
        aliases > MAX_ALIASES -> "aliases exceeded $MAX_ALIASES"

        deepest > MAX_DEPTH -> "nesting exceeded $MAX_DEPTH"

        keyError != null -> keyError

        // js-yaml refuses a stream with no document at all, but loads an explicit empty one (`---`)
        // as null, which the schema then refuses at (root). The engine returns null for both.
        !sawDocument -> "expected a document, but the input is empty"

        else -> null
    }
}

/**
 * js-yaml makes every key a string, as `String(key)` spells it, before it checks for duplicates, so
 * `1:` beside `"1":` (or `true:` beside `"true":`, `1.0:` beside `1:`) is a YAML error there. The
 * engine compares keys as it typed them, and loads that file. js-yaml also refuses a sequence or a
 * mapping as a key, written out or through an alias, where the engine builds one.
 *
 * Checked on the events rather than on the loaded tree, because an alias in the tree is a shared
 * reference: walking an alias bomb's tree is its expansion, where its events stay linear.
 */
private class MappingKeys {
    private class OpenCollection(
        val mapping: Boolean,
    ) {
        val keys = HashSet<String>()
        var atKey = true
    }

    private val open = ArrayDeque<OpenCollection>()

    // Each anchor's key spelling, null for a collection's, which is what makes an alias to it a
    // collection key. An alias to an anchor never defined has no entry, and is the engine's to refuse.
    private val anchors = HashMap<String, String?>()

    /** The error [event] makes, if any. */
    fun visit(event: Event): String? {
        val error = (event as? NodeEvent)?.let(::checkKey)
        when (event) {
            is ScalarEvent -> {
                event.anchor?.let { anchors[it.value] = jsKey(constructScalar(event)) }
            }

            is CollectionStartEvent -> {
                event.anchor?.let { anchors[it.value] = null }
                open.addLast(OpenCollection(event is MappingStartEvent))
            }

            is CollectionEndEvent -> {
                open.removeLast()
            }

            else -> {}
        }
        return error
    }

    private fun checkKey(event: NodeEvent): String? {
        // Flipped for a sequence too, where nothing reads it, so the flag needs no branch on the kind.
        val innermost = open.lastOrNull()
        val parent = innermost?.takeIf { it.mapping && it.atKey }
        innermost?.let { it.atKey = !it.atKey }
        val key = parent?.let { keyOf(event) }
        return when {
            parent == null -> null
            event is AliasEvent && event.alias.value !in anchors -> null
            key == null -> "complex keys are not supported"
            !parent.keys.add(key) -> "duplicated mapping key $key"
            else -> null
        }
    }

    /** Null for a sequence or a mapping, written out or through an alias. */
    private fun keyOf(event: NodeEvent): String? =
        when (event) {
            is ScalarEvent -> jsKey(constructScalar(event))
            is AliasEvent -> anchors[event.alias.value]
            else -> null
        }
}

/**
 * The two indentation rules the engine bends, checked over its tokens.
 *
 * A block key or a block sequence's `-` with a TAB anywhere before it on its line is refused, since
 * YAML indentation is spaces only (js-yaml's `firstTabInLine`). The engine treats a TAB after leading
 * spaces as more indentation, so `a:` / `  b: 1` / ` <TAB>c: 2` loads there with `c` beside `b`. A TAB
 * after the token (`-<TAB>x`, `a:<TAB>b`) is separation, so it isn't checked.
 *
 * A flow scalar's continuation line (plain, single- or double-quoted) must be indented, by spaces, past
 * the block collection it sits in: that collection's column plus one, or 0 at the top level. A TAB may
 * follow those spaces but never counts towards them. That is YAML 1.2's `s-flow-line-prefix(n+1)`, and
 * js-yaml's "deficient indentation". The engine skips TABs as it reads a continuation line
 * (krzema12/snakeyaml-engine-kmp#173) and checks quoted ones not at all, so it loads `a: "x` / `y"` and
 * `a: x` / `<TAB>y`. The same holds for every line of a flow collection after its first, the one
 * holding only its closing bracket too, so `a: [b,` / `c]` is refused. A line of only whitespace is an
 * empty line, fine at any indent, and a comment line is no token's, so neither is checked. Nor are
 * block scalars, where the two loaders agree.
 *
 * Not mirrored, deliberately: js-yaml 5 also refuses a TAB between tokens inside a flow collection under
 * a block node (`a: {b:<TAB>1}`), which YAML 1.2 allows as separation. Where the two part, the spec
 * decides (#382); the corpus pins it in the `tab-separating-in-*` cases and `tab-before-flow-value`.
 *
 * On tokens rather than events, because no event carries where a sequence's `-` was. An indentless
 * sequence (`a:` / `- x`) opens no collection token, and needs none: it sits at its parent's column,
 * so the required indent is the parent's.
 */
private fun checkTokens(text: String): String? {
    val indentation = TokenIndentation(text)
    return ScannerImpl(
        loadSettings,
        StreamReader(loadSettings, text),
    ).asSequence().firstNotNullOfOrNull(indentation::visit)
}

private class TokenIndentation(
    text: String,
) {
    // Split where the engine counts a new line, so a token's mark names the right one.
    private val lines = text.split("\r\n", "\n", "\r")
    private val hasTab = '\t' in text
    private var flowDepth = 0

    // The columns of the open block collections, innermost last.
    private val blocks = ArrayDeque<Int>()
    private var previousLine = -1

    private val requiredIndent get() = blocks.lastOrNull()?.plus(1) ?: 0

    /** The error [token] makes, if any. */
    fun visit(token: Token): String? = flowLine(token) ?: structure(token)

    // Inside a flow collection, closing bracket included, a token opening a line opens a continuation
    // line. Read before [structure] moves the depth.
    private fun flowLine(token: Token): String? {
        val line = token.startMark?.line ?: previousLine
        val opensLine = flowDepth > 0 && line > previousLine
        previousLine = token.endMark?.line ?: line
        return line.takeIf { opensLine && deficient(it) }?.let(::deficientIndentation)
    }

    private fun structure(token: Token): String? =
        when (token.tokenId) {
            Token.ID.BlockMappingStart, Token.ID.BlockSequenceStart -> {
                token.startMark?.let { blocks.addLast(it.column) }
                null
            }

            Token.ID.BlockEnd -> {
                blocks.removeLastOrNull()
                null
            }

            Token.ID.FlowMappingStart, Token.ID.FlowSequenceStart -> {
                flowDepth++
                null
            }

            Token.ID.FlowMappingEnd, Token.ID.FlowSequenceEnd -> {
                flowDepth--
                null
            }

            Token.ID.Key, Token.ID.BlockEntry -> {
                val tabIndented = hasTab && flowDepth == 0 && token.startMark?.let(::tabBefore) == true
                if (tabIndented) "tab characters must not be used in indentation" else null
            }

            Token.ID.Scalar -> {
                (token as ScalarToken).takeIf { it.style in FLOW_SCALAR_STYLES }?.let(::continuation)
            }

            else -> {
                null
            }
        }

    private fun continuation(scalar: ScalarToken): String? {
        val first = (scalar.startMark?.line ?: 0) + 1
        val last = scalar.endMark?.line ?: -1
        return (first..last).firstOrNull(::deficient)?.let(::deficientIndentation)
    }

    /**
     * Whether [line] holds anything but YAML whitespace, behind fewer leading spaces than
     * [requiredIndent]. Not `isBlank`, which takes NBSP and the full-width U+3000 for whitespace:
     * YAML's is space and TAB.
     */
    private fun deficient(line: Int): Boolean {
        val text = lines.getOrNull(line).orEmpty()
        return text.any { it != ' ' && it != '\t' } && text.takeWhile { it == ' ' }.length < requiredIndent
    }

    private fun deficientIndentation(line: Int) = "deficient indentation at line ${line + 1}"

    /** Whether a TAB comes before [mark] on its line. The engine's columns count code points, not chars. */
    private fun tabBefore(mark: Mark): Boolean {
        val text = lines.getOrNull(mark.line).orEmpty()
        var at = 0
        var seen = 0
        while (seen < mark.column && at < text.length && text[at] != '\t') {
            at += if (text[at].isHighSurrogate()) 2 else 1
            seen++
        }
        // Stopped short of the column with text left: on a TAB.
        return seen < mark.column && at < text.length
    }

    private companion object {
        val FLOW_SCALAR_STYLES = setOf(ScalarStyle.PLAIN, ScalarStyle.SINGLE_QUOTED, ScalarStyle.DOUBLE_QUOTED)
    }
}

/**
 * A scalar as the composer types it: an absent or `!` tag is resolved, any other is taken as written.
 * Called from the checks above, outside the engine's own wrapping, so a tag the value isn't (`!!int x`)
 * is turned into the engine's exception here. As a bare NumberFormatException it escaped every parser,
 * and 13 bytes in a stored file crashed each launch that read it.
 */
private fun constructScalar(event: ScalarEvent): Any? {
    val tag =
        event.tag?.takeIf { it != "!" }?.let(::Tag)
            ?: CoreResolver.resolve(event.value, event.implicit.canOmitTagInPlainScalar())
    val constructor = YamlCoreSchema.schemaTagConstructors[tag] ?: return event.value
    return try {
        constructor.construct(ScalarNode(tag, event.value, event.scalarStyle))
    } catch (error: NumberFormatException) {
        throw ConstructorException(
            null,
            null,
            "cannot construct $tag from ${event.value}: ${error.message}",
            event.startMark,
        )
    } ?: event.value
}

/**
 * The YAML 1.2 core schema as js-yaml has it, which the engine's `CoreSchema` departs from four ways:
 * - `<<` merge keys, which change what a file means (`conformance/session.yaml` has the case).
 * - `${NAME}` plain scalars get an environment-variable tag, inert today but read from the process
 *   environment the moment anyone sets `envConfig`. Out of the resolver, no setting can turn it on.
 * - `!!set`, and that env tag written out explicitly, still construct. js-yaml refuses both as
 *   unknown tags, so they are registered here as refusals.
 * - Floats: see [coreFloat].
 */
private object YamlCoreSchema : Schema {
    override val scalarResolver: ScalarResolver = CoreResolver

    override val schemaTagConstructors: Map<Tag, ConstructNode> =
        mapOf(
            Tag.NULL to ConstructYamlNull(),
            Tag.BOOL to ConstructYamlCoreBool(),
            Tag.INT to ConstructYamlCoreInt(),
            Tag.FLOAT to ConstructCoreFloat,
            Tag.SET to UnknownTag,
            Tag.ENV_TAG to UnknownTag,
        )
}

private object CoreResolver : ScalarResolver {
    private val patterns =
        object : BaseScalarResolver({
            addImplicitResolver(Tag.NULL, EMPTY, null)
            addImplicitResolver(Tag.BOOL, CoreScalarResolver.BOOL, "tfTF")
            // INT before FLOAT, whose pattern also matches integers.
            addImplicitResolver(Tag.INT, CoreScalarResolver.INT, "-+0123456789")
            addImplicitResolver(Tag.FLOAT, CoreScalarResolver.FLOAT, "-+0123456789.")
            addImplicitResolver(Tag.NULL, CoreScalarResolver.NULL, "n\u0000")
        }) {}

    override fun resolve(
        value: String,
        implicit: Boolean,
    ): Tag {
        val tag = patterns.resolve(value, implicit)
        return if (tag == Tag.FLOAT && coreFloat(value) == null) Tag.STR else tag
    }
}

/**
 * js-yaml's core float, which differs from the engine's in two places. A literal that overflows
 * (`1e400`) isn't a float at all, so it stays the string it was written as; only `.inf` spells
 * infinity. And `+.inf` is infinity, where the engine's constructor throws on the sign. Null when
 * [text] isn't a core float.
 */
private fun coreFloat(text: String): Double? {
    if (!CoreScalarResolver.FLOAT.matches(text)) return null
    val sign = if (text.startsWith("-")) -1.0 else 1.0
    return when (val unsigned = text.lowercase().removePrefix("-").removePrefix("+")) {
        ".inf" -> sign * Double.POSITIVE_INFINITY
        ".nan" -> Double.NaN
        else -> (sign * unsigned.toDouble()).takeIf { it.isFinite() }
    }
}

/**
 * Builds every float, plain ones included. It can only throw on an explicit `!!float`, because the
 * resolver tags a plain scalar a float only when [coreFloat] accepts it.
 */
private object ConstructCoreFloat : ConstructNode {
    override fun construct(node: Node?): Any {
        val text = (node as ScalarNode).value
        return coreFloat(text)
            ?: throw ConstructorException(null, null, "cannot resolve $text as a float", node.startMark)
    }
}

private object UnknownTag : ConstructNode {
    override fun construct(node: Node?): Any =
        throw ConstructorException(null, null, "unknown tag ${node?.tag}", node?.startMark)
}

// Keys duplicated as typed are refused by default, and [MappingKeys] refuses the ones only JS's
// spelling makes duplicate. The engine's input cap is kept, and spelled out, although js-yaml has none:
// scanning one long unbroken scalar is quadratic (4 MB took 6 s on a desktop JVM), and the library is
// parsed on the main thread at every launch, so an uncapped file pasted in once froze each launch after
// it. Over the cap, a stored library is quarantined and reseeded like any file that won't parse, which
// no real library comes near, and Import refuses anything past `MAX_IMPORT_BYTES` well before it.
private val loadSettings =
    LoadSettings(
        schema = YamlCoreSchema,
        maxAliasesForCollections = MAX_ALIASES,
        codePointLimit = MAX_YAML_CODE_POINTS,
    )

/**
 * The most any file is read at: the engine's own default, 3 MB. Public, since the library's writer
 * refuses to write a library this would not read back.
 */
const val MAX_YAML_CODE_POINTS = 3 * 1024 * 1024
