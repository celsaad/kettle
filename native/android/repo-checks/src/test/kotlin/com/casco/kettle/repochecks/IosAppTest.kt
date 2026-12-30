package com.casco.kettle.repochecks

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File

/** What `native/ios` has to state by hand and nothing on a phone would complain of (#769). */
class IosAppTest {
    /**
     * iOS offers an app only the languages its `Info.plist` declares, so a bundle left out is complete, tested
     * and never reached.
     */
    @Test
    fun `the iOS app declares a language for every bundle`() {
        val declared =
            Regex("""<key>CFBundleLocalizations</key>\s*<array>(.*?)</array>""", RegexOption.DOT_MATCHES_ALL)
                .find(repoText("native/ios/Info.plist"))
                ?.groupValues
                ?.get(1)
                .orEmpty()
        val languages = Regex("<string>(.*?)</string>").findAll(declared).map { it.groupValues[1] }.toSet()

        val bundles = File(repoRoot, "locales").listFiles { file -> file.extension == "json" }.orEmpty()
        assertEquals(bundles.map { it.nameWithoutExtension }.toSet(), languages)
    }

    /** YAML alone, offered and never the default (#764): more would put Kettle among every text file's apps. */
    @Test
    fun `the iOS app offers to open YAML files alone, and never by default`() {
        val plist = repoText("native/ios/Info.plist")
        val types = plist.substringAfter("<key>CFBundleDocumentTypes</key>").substringBefore("<key>LSSupports")

        assertEquals(
            listOf("public.yaml"),
            Regex("<string>([a-z]+\\.[a-z.-]+)</string>")
                .findAll(types)
                .map {
                    it.groupValues[1]
                }.toList(),
        )
        assertEquals(1, Regex("<key>LSHandlerRank</key>\\s*<string>Alternate</string>").findAll(types).count())
        assertEquals(1, Regex("<key>LSHandlerRank</key>").findAll(types).count())
    }

    /** The launch screen is Apple's to draw, before any Kotlin: a color changed in `theme.json` would flash. */
    @Test
    fun `the iOS launch screen is the theme's background in both schemes`() {
        val asset = "native/ios/Kettle/Assets.xcassets/LaunchBackground.colorset/Contents.json"
        val launch = json(asset).getValue("colors").jsonArray.associate { hex(it.jsonObject) }

        val theme = json("theme.json").getValue("Colors").jsonObject
        val backgrounds =
            listOf("light", "dark").associateWith { scheme ->
                theme
                    .getValue(scheme)
                    .jsonObject
                    .getValue("background")
                    .jsonPrimitive.content
                    .lowercase()
            }
        assertEquals(backgrounds, launch)
    }

    /** One color of the set as its scheme and `#rrggbb`; the one with no appearance is the light one. */
    private fun hex(entry: JsonObject): Pair<String, String> {
        val dark = "\"dark\"" in entry["appearances"].toString()
        val parts =
            entry
                .getValue("color")
                .jsonObject
                .getValue("components")
                .jsonObject
        val channels = listOf("red", "green", "blue").map { parts.getValue(it).jsonPrimitive.content }
        return (if (dark) "dark" else "light") to channels.joinToString("", "#") { it.removePrefix("0x").lowercase() }
    }

    private fun json(path: String) = Json.parseToJsonElement(repoText(path)).jsonObject
}
