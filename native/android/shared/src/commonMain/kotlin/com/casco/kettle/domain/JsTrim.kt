package com.casco.kettle.domain

/**
 * [value] without the whitespace JavaScript's `String.prototype.trim` removes, spelled out so the
 * format doesn't depend on a platform's idea of whitespace: Kotlin's `trim()` keeps U+FEFF and drops
 * U+001C–U+001F, both unlike JS. The set is ECMAScript's WhiteSpace and LineTerminator. The format
 * trims by it wherever it trims: an equipment item, and a program's day label (#461).
 */
internal fun jsTrim(value: String): String = value.trim { it in JS_WHITESPACE }

private const val JS_WHITESPACE =
    "\t\n\u000B\u000C\r \u00A0\u1680\u2000\u2001\u2002\u2003\u2004\u2005\u2006\u2007\u2008\u2009" +
        "\u200A\u2028\u2029\u202F\u205F\u3000\uFEFF"
