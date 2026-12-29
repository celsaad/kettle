package com.casco.kettle.theme

/** Where the generated file lives in `:app`, as its package and as the path under a source root. */
const val OUTPUT_PACKAGE = "com.casco.kettle.shell.theme"

/** `:ui`'s `Res`, whose fonts the generated families are made of. */
private const val RES_PACKAGE = "com.casco.kettle.ui.res"

/**
 * theme.json as one Kotlin file: `Colors`' two schemes as `LightColors` and `DarkColors`,
 * `RunnerColors` as an object holding a `RunnerPalette` per field, `Spacing` and `MaxContentWidth` in
 * dp, `Fonts` as a `FontFamily` per typeface, and `Type` as text styles in sp, each in its role's
 * family, which screens read through `KettleType`.
 */
fun generateTheme(json: String): String {
    val theme = parseTheme(json)
    return buildString {
        appendLine("// Generated from theme.json by :theme. Edit theme.json, not this file.")
        appendLine("package $OUTPUT_PACKAGE")
        appendLine()
        appendLine("import androidx.compose.runtime.Composable")
        appendLine("import androidx.compose.runtime.Immutable")
        appendLine("import androidx.compose.runtime.ReadOnlyComposable")
        appendLine("import androidx.compose.runtime.remember")
        appendLine("import androidx.compose.runtime.staticCompositionLocalOf")
        appendLine("import androidx.compose.ui.graphics.Color")
        appendLine("import androidx.compose.ui.text.TextStyle")
        appendLine("import androidx.compose.ui.text.font.FontFamily")
        appendLine("import androidx.compose.ui.text.font.FontWeight")
        appendLine("import androidx.compose.ui.unit.dp")
        appendLine("import androidx.compose.ui.unit.sp")
        appendLine("import $RES_PACKAGE.Res")
        for (name in fontFaces(theme).map { it.resource }.sorted()) appendLine("import $RES_PACKAGE.$name")
        appendLine("import org.jetbrains.compose.resources.Font")
        appendLine()
        appendSchemes(theme.light, theme.dark)
        appendRunner(theme.runner)
        appendObject("Spacing", theme.spacing) { "$it.dp" }
        appendLine("val MaxContentWidth = ${theme.maxContentWidth}.dp")
        appendLine()
        appendFamilies(fontFaces(theme))
        appendTypography(theme)
    }
}

/**
 * Every face `Fonts` names, once each: what `main` copies into `Res`'s `font/`, and the generated
 * families point at.
 */
fun fontFaces(theme: Theme): List<Face> = theme.fonts.values.distinct()

/**
 * A `FontFamily` per typeface, holding each of its faces lightest first, so a `fontWeight` set on top of
 * a role's style in code picks a bundled face where there is one rather than a synthesised one.
 * Composable, because that is the only way `Res` hands out a font.
 */
private fun StringBuilder.appendFamilies(faces: List<Face>) {
    appendLine("/** `Fonts`' typefaces, each a family of the faces theme.json names in it. */")
    val families = faces.groupBy { it.family }
    for ((index, entry) in families.entries.withIndex()) {
        if (index > 0) appendLine()
        appendLine("private val ${entry.key}: FontFamily")
        appendLine("    @Composable")
        appendLine("    get() =")
        appendLine("        FontFamily(")
        for (face in entry.value.sortedBy { it.weight }) {
            appendLine("            Font(Res.font.${face.resource}, FontWeight.${face.weightName}),")
        }
        appendLine("        )")
    }
    appendLine()
}

/**
 * `Type`'s styles as a class over the families, since a family made of `Res`'s fonts exists only in
 * composition; `rememberKettleTypography`, which `KettleTheme` provides; and `KettleType`, which reads
 * whichever is provided by each token's name. Outside a `KettleTheme` that is the same sizes and
 * weights in the platform's font, as `KettleTheme.colors` is light there: the widget, which Glance
 * composes with no font of ours to draw in, reads its sizes from it.
 */
private fun StringBuilder.appendTypography(theme: Theme) {
    val families = fontFaces(theme).map { it.family }.distinct()
    appendLine("/** `Type`: each style in its `Fonts` role's family and weight. */")
    appendLine("@Immutable")
    appendLine("internal class KettleTypography(")
    for (family in families) appendLine("    ${family.asParameter()}: FontFamily,")
    appendLine(") {")
    for ((key, style) in theme.type) {
        appendLine("    val $key = ${textStyle(style, theme.fonts.getValue(style.font))}")
    }
    appendLine()
    appendTokens(theme.type.keys)
    appendLine("}")
    appendLine()
    appendLine("/** [KettleTypography] in the bundled typefaces, for `KettleTheme` to provide. */")
    appendLine("@Composable")
    appendLine("internal fun rememberKettleTypography(): KettleTypography {")
    for (family in families) appendLine("    val ${family.asParameter()} = $family")
    val arguments = families.joinToString { it.asParameter() }
    appendLine("    return remember($arguments) { KettleTypography($arguments) }")
    appendLine("}")
    appendLine()
    appendLine("/** What [KettleType] reads: outside a `KettleTheme`, the same sizes in the platform's font. */")
    appendLine("internal val LocalKettleTypography =")
    appendLine("    staticCompositionLocalOf { KettleTypography(${families.joinToString { "FontFamily.Default" }}) }")
    appendLine()
    appendLine("/** `Type`'s styles, as the theme around the caller sets them. */")
    appendLine("object KettleType {")
    for (key in theme.type.keys) {
        appendLine("    val $key: TextStyle")
        appendLine("        @Composable")
        appendLine("        @ReadOnlyComposable")
        appendLine("        get() = LocalKettleTypography.current.$key")
        if (key != theme.type.keys.last()) appendLine()
    }
    appendLine("}")
}

/** A typeface's name as a parameter's: `HankenGrotesk` is `hankenGrotesk`. */
private fun String.asParameter() = replaceFirstChar(Char::lowercase)

/** A `TextStyle` call on one line, negative spacing parenthesised as Kotlin needs before `.sp`. */
private fun textStyle(
    style: TypeStyle,
    face: Face,
): String {
    val sp = { value: String -> if (value.startsWith("-")) "($value).sp" else "$value.sp" }
    val arguments =
        listOfNotNull(
            "fontFamily = ${face.family.asParameter()}",
            "fontWeight = FontWeight.${face.weightName}",
            style.fontSize?.let { "fontSize = ${sp(it)}" },
            style.lineHeight?.let { "lineHeight = ${sp(it)}" },
            style.letterSpacing?.let { "letterSpacing = ${sp(it)}" },
        )
    return "TextStyle(${arguments.joinToString()})"
}

private fun <T> StringBuilder.appendObject(
    name: String,
    tokens: Map<String, T>,
    render: (T) -> String,
) {
    appendLine("object $name {")
    for ((key, value) in tokens) appendLine("    val $key = ${render(value)}")
    appendLine()
    appendTokens(tokens.keys)
    appendLine("}")
    appendLine()
}

internal fun StringBuilder.appendTokens(keys: Set<String>) {
    appendLine("    /** Every token by its theme.json name, in file order. */")
    appendLine("    internal val tokens =")
    appendLine("        listOf(")
    for (key in keys) appendLine("            \"$key\" to $key,")
    appendLine("        )")
}
