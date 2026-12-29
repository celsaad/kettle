package com.casco.kettle.strings

import java.io.File

private const val COMPOSE_FLAG = "--compose"

private val USAGE = listOf("[$COMPOSE_FLAG]", "<locales dir>", "<output res dir>")

/**
 * Every `<language>.json` in the locales directory, written as `values/strings.xml`,
 * `values-pt/strings.xml` and so on under the output. With `--compose` that is every string, in
 * [ResourceDialect.COMPOSE], for `:ui`'s `composeResources`. Without it, it is Android's output (`:app`'s
 * `res`): the few strings the platform reads from XML ([PLATFORM_KEYS]), and the languages as
 * `xml/locales_config.xml`. The output is cleared first, so a dropped language can't linger from an
 * earlier build.
 */
fun main(args: Array<String>) {
    val compose = args.firstOrNull() == COMPOSE_FLAG
    val paths = if (compose) args.drop(1) else args.toList()
    require(paths.size == USAGE.size - 1) { "usage: ${USAGE.joinToString(" ")}" }
    val (locales, output) = paths
    val bundles =
        File(locales)
            .listFiles { file -> file.extension == "json" }
            .orEmpty()
            .sortedBy { it.name }
            .associate { it.nameWithoutExtension to it.readText() }

    val dialect = if (compose) ResourceDialect.COMPOSE else ResourceDialect.ANDROID
    val only = if (compose) null else PLATFORM_KEYS
    val out = File(output)
    out.deleteRecursively()
    for ((dir, xml) in generateResources(bundles, dialect, only)) {
        File(out, dir).apply { mkdirs() }.resolve("strings.xml").writeText(xml)
    }
    if (!compose) {
        File(out, "xml").apply { mkdirs() }.resolve("locales_config.xml").writeText(localeConfig(bundles.keys))
    }
}
