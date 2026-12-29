package com.casco.kettle.art

import java.io.File

private const val DRAWABLES_FLAG = "--drawables"

private const val USAGE = "usage: [$DRAWABLES_FLAG] <art.json> <art dir> <output dir>"
private const val PATHS = 3

/**
 * The id lookup for the art directory's drawings as one Kotlin file under the output, for `:app`. With
 * `--drawables` it is instead every `.svg` there, written as the output's `drawable/art_<drawing>.xml`,
 * for `:ui`'s `composeResources`. Either way the whole set is read and held to the subset first, and
 * the lookup names each drawable through `Res`, so the two can't disagree and compile. The output is
 * cleared first, so a deleted drawing can't linger from an earlier build. Other files in the art
 * directory (the README) are not art.
 */
fun main(args: Array<String>) {
    val drawables = args.firstOrNull() == DRAWABLES_FLAG
    val paths = if (drawables) args.drop(1) else args.toList()
    require(paths.size == PATHS) { USAGE }
    val (artJson, artDir, output) = paths
    val svgs =
        File(artDir)
            .listFiles { file -> file.extension == "svg" }
            .orEmpty()
            .sortedBy { it.name }
            .associate { it.nameWithoutExtension to it.readText() }
    val art = generateArt(File(artJson).readText(), svgs)

    val out = File(output).apply { deleteRecursively() }
    if (drawables) {
        val dir = out.resolve("drawable").apply { mkdirs() }
        for ((name, xml) in art.drawables) dir.resolve("$name.xml").writeText(xml)
    } else {
        out
            .resolve(
                OUTPUT_PACKAGE.replace('.', '/'),
            ).apply { mkdirs() }
            .resolve("ArtDrawables.kt")
            .writeText(art.lookup)
    }
}
