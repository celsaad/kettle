package com.casco.kettle.domain

/**
 * A stable id from a user-typed name: the same name gives the same id in any language
 * and however it was typed. Empty for a name with no letter or digit in it, which the caller refuses as
 * "could not derive an id".
 */
fun slugify(name: String): String = nameWords(foldName(name)).joinToString("-")

/**
 * The folding half of `slugify`: Latin diacritics stripped
 * through an NFD → strip → NFC round-trip, so a name compares the same however it was typed, and
 * only U+0300–U+036F, so Indic and Thai vowel signs survive as the letters they are.
 */
internal fun foldName(name: String): String =
    name
        .toNfd()
        .replace(COMBINING_DIACRITICS, "")
        .toNfc()
        .lowercase()

/** The letter-or-digit tokens of an already folded name; a token may carry marks after its first character. */
internal fun nameWords(folded: String): List<String> = NAME_WORD.findAll(folded).map { it.value }.toList()

/** [value] folded as search folds it (accents, case, kana), then split by [rule]. */
internal fun foldedWords(
    value: String,
    rule: Regex,
): List<String> = rule.findAll(foldKana(foldName(value))).map { it.value }.toList()

private val COMBINING_DIACRITICS = Regex("[\\u0300-\\u036f]")
internal val NAME_WORD = Regex("[\\p{L}\\p{N}][\\p{L}\\p{N}\\p{M}]*")
