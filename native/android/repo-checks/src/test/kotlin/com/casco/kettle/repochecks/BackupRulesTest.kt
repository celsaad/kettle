package com.casco.kettle.repochecks

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The cloud copy kept empty by the rule files alone (#640). The manifest's `allowBackup="true"` lets a
 * phone-to-phone transfer carry the library and log on every Android 12+ phone, which left these files
 * the only thing between the user's data and a copy on Google's servers, against the privacy page and
 * the zero-data Play listing. This test is the second guard that `allowBackup="false"` used to be: an
 * `<include>`, a dropped `<exclude>` or an unwired file fails the build rather than shipping.
 */
class BackupRulesTest {
    private val app = "native/android/app/src/main"

    private fun xml(path: String): Element =
        DocumentBuilderFactory
            .newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(File(repoRoot, path))
            .documentElement

    private fun Element.children(tag: String): List<Element> =
        (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<Element>().filter {
            it.tagName == tag
        }

    /** What [rules] would let through: an include, or a domain not excluded whole (`path="."`). */
    private fun leaks(rules: Element): List<String> =
        rules.children("include").map { "includes ${it.getAttribute("domain")}/${it.getAttribute("path")}" } +
            (
                DOMAINS -
                    rules
                        .children(
                            "exclude",
                        ).filter { it.getAttribute("path") == "." }
                        .map { it.getAttribute("domain") }
                        .toSet()
            ).map { "doesn't exclude $it" }

    @Test
    fun `Android 12 and later's cloud copy excludes every domain and includes nothing`() {
        val rules = xml("$app/res/xml/data_extraction_rules.xml")
        val cloud = rules.children("cloud-backup")

        assertEquals(1, cloud.size, "data_extraction_rules.xml needs exactly one <cloud-backup>")
        assertEquals(emptyList<String>(), leaks(cloud.single()))
    }

    /** Android 11 and below have one set of rules for the cloud copy and a transfer both. */
    @Test
    fun `Android 11 and below's backup excludes every domain and includes nothing`() {
        assertEquals(emptyList<String>(), leaks(xml("$app/res/xml/backup_rules.xml")))
    }

    /** Unwired, a rule file is read by nothing, and allowBackup="true" backs everything up. */
    @Test
    fun `the manifest points backup at both rule files`() {
        val application = xml("$app/AndroidManifest.xml").children("application").single()

        assertEquals("@xml/data_extraction_rules", application.getAttributeNS(ANDROID, "dataExtractionRules"))
        assertEquals("@xml/backup_rules", application.getAttributeNS(ANDROID, "fullBackupContent"))
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"

        /** Every domain Android's rule formats name: one left out is backed up whole. */
        val DOMAINS =
            setOf(
                "root",
                "file",
                "database",
                "sharedpref",
                "external",
                "device_root",
                "device_file",
                "device_database",
                "device_sharedpref",
            )
    }
}
