package com.casco.kettle.theme

import java.io.File

private const val FONTS_FLAG = "--fonts"

private const val USAGE =
    "usage: <theme.json> <output source dir> | $FONTS_FLAG <theme.json> <fonts dir> <output res dir>"

/**
 * theme.json written as one Kotlin source file under the output, at the path its package names, for
 * `:app`. With `--fonts` it is instead each face its `Fonts` names, copied out of the fonts dir
 * (`native/android/theme/fonts`, committed with their licences; see the decision log) into the output's
 * `font/`, for `:ui`'s `composeResources`. The generated families name those faces through `Res`, so
 * one the second run didn't copy fails to compile in the first's output. The output is cleared first,
 * so nothing an earlier run wrote can linger in it.
 */
fun main(args: Array<String>) {
    if (args.firstOrNull() == FONTS_FLAG) {
        require(args.size == FONTS_ARGS) { USAGE }
        val (themeFile, fonts, output) = args.drop(1)
        copyFonts(File(themeFile).readText(), File(fonts), File(output))
    } else {
        require(args.size == SOURCE_ARGS) { USAGE }
        val (themeFile, output) = args
        val kotlin = generateTheme(File(themeFile).readText())
        File(output).deleteRecursively()
        File(output, OUTPUT_PACKAGE.replace('.', '/')).apply { mkdirs() }.resolve("GeneratedTheme.kt").writeText(kotlin)
    }
}

private const val SOURCE_ARGS = 2
private const val FONTS_ARGS = 4

private fun copyFonts(
    json: String,
    fonts: File,
    output: File,
) {
    val faces = fontFaces(parseTheme(json)).map { File(fonts, it.path) to it }
    val missing = faces.filterNot { it.first.isFile }.map { it.first.path }
    require(missing.isEmpty()) {
        "theme.json's Fonts name faces the fonts dir doesn't have; add their files there. Missing: $missing"
    }
    val fontDir = output.apply { deleteRecursively() }.resolve("font").apply { mkdirs() }
    for ((file, face) in faces) file.copyTo(fontDir.resolve("${face.resource}.ttf"))
}
