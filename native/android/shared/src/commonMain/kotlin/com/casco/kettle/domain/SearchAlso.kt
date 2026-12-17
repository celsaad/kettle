package com.casco.kettle.domain

/*
 * Search by a name and then a second field (#394): Library's exercises by their equipment as the row
 * shows it, and the spans a row draws as the match. The name rules are `Search.kt`'s, held by
 * `conformance/search.yaml`; this adds the second field's tier and its word rule.
 */

/**
 * A word of a secondary field (#394): as [NAME_WORD], except that `_` stays inside a word. A YAML key
 * such as `pull_up_bar` is then one word, which no display name has, so typing the key never finds an
 * item by the words it would split into ("pull up bar"), while "pull up" still finds "Pull-up bar".
 */
private val KEY_WORD = Regex("[\\p{L}\\p{N}_][\\p{L}\\p{N}\\p{M}_]*")

private fun keyWordsOf(value: String): List<String> = foldedWords(value, KEY_WORD)

/** Which field a search found an item by. */
enum class MatchedBy {
    /** Its name, by [rankByName]'s rules. */
    Name,

    /** Only its secondary text, which ranks it below every name match. */
    Also,
}

/** One item [rankByNameThen] kept, and what found it: null when the query has no words and everything shows. */
class Ranked<T>(
    val item: T,
    val by: MatchedBy?,
)

/**
 * [rankByName], then the items whose name doesn't match but whose [alsoOf] text does, ranked the same
 * way among themselves (#394): Library's exercises, found by their equipment as the reader sees it. A
 * name match always ranks first, so searching "bench" lists Bench Press before an exercise that only
 * needs a bench. The secondary text is read by [KEY_WORD], never the name rule, and without typo
 * tolerance: a row listed only for its equipment shows the matched words as the reason it's there, and
 * a typo has no run of letters to show.
 */
fun <T> rankByNameThen(
    items: List<T>,
    query: String,
    nameOf: (T) -> String,
    alsoOf: (T) -> String,
): List<Ranked<T>> {
    val tokens = wordsOf(query)
    if (tokens.isEmpty()) return items.map { Ranked(it, null) }
    val keyTokens = keyWordsOf(query)
    val tiers = items.map { matchTier(tokens, nameOf(it)) }
    // `sortedBy` is stable, so each tier keeps the list's order, as rankByName's do.
    val named = items.indices.filter { tiers[it] != null }.sortedBy { tiers[it] }
    val also =
        items.indices
            .filter { tiers[it] == null }
            .mapNotNull { i -> matchTier(keyTokens, alsoOf(items[i]), ::keyWordsOf, typos = false)?.let { i to it } }
            .sortedBy { it.second }
    return named.map { Ranked(items[it], MatchedBy.Name) } + also.map { Ranked(items[it.first], MatchedBy.Also) }
}

/**
 * Where each of [query]'s words was found in [text], as ranges of [text]'s own characters, for a screen
 * to draw the match (#394). [by] says which word rule found it. A word's start wins over the inside of a
 * word, as the ranking's tiers do; a word matched only as a typo has no span, since no run of letters
 * is the match.
 *
 * The ranges count UTF-16 units, as Compose's text offsets do; the corpus writes them as code points,
 * which is what every platform can agree on (`conformance/README.md`). Folding is done a code point at
 * a time to keep each one's place, which can differ from folding the whole string where folding joins
 * or reads across code points: a final sigma, a combining dakuten after its kana, conjoining Hangul
 * jamo. The app's own names are precomposed, so only text a user typed that way can hit it, and it loses
 * a highlight, never a result.
 */
fun matchSpans(
    text: String,
    query: String,
    by: MatchedBy,
): List<IntRange> {
    val rule = if (by == MatchedBy.Name) NAME_WORD else KEY_WORD
    val folded = foldWithOrigin(text)
    val words = rule.findAll(folded.text).toList()
    val tokens = foldedWords(query, rule)
    return tokens
        .mapNotNull { token ->
            val start =
                words.firstOrNull { it.value.startsWith(token) }?.range?.first
                    ?: words.firstNotNullOfOrNull { word ->
                        word.value
                            .indexOf(token)
                            .takeIf { it >= 0 }
                            ?.let { word.range.first + it }
                    }
            start?.let { folded.originalRange(it, it + token.length) }
        }.sortedBy { it.first }
}

/** A folded string, and for each of its characters the index in the original it came from. */
private class Folded(
    val text: String,
    private val origin: IntArray,
    private val length: Int,
) {
    /**
     * The original characters behind folded `start until end`. The end is the next kept character's
     * origin, so a combining mark folded away after the match stays with the letter it marks.
     */
    fun originalRange(
        start: Int,
        end: Int,
    ): IntRange = origin[start] until (if (end < origin.size) origin[end] else length)
}

private fun foldWithOrigin(value: String): Folded {
    val text = StringBuilder(value.length)
    val origin = ArrayList<Int>(value.length)
    var i = 0
    while (i < value.length) {
        val pair = value[i].isHighSurrogate() && i + 1 < value.length && value[i + 1].isLowSurrogate()
        val width = if (pair) 2 else 1
        val piece = foldKana(foldName(value.substring(i, i + width)))
        repeat(piece.length) { origin += i }
        text.append(piece)
        i += width
    }
    return Folded(text.toString(), origin.toIntArray(), value.length)
}
