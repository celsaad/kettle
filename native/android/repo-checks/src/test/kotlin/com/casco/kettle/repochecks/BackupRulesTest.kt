package com.casco.kettle.repochecks

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The cloud copy kept empty by the rule files alone (#640). The manifest's `allowBackup="true"` lets a
 * phone-to-phone transfer carry the library and log on Android 12+, which left these files
 * the only thing between the user's data and a copy on Google's servers, against the privacy page and
 * the zero-data Play listing. This test is the second guard that `allowBackup="false"` used to be: an
 * `<include>`, a dropped `<exclude>`, an unwired or shadowed file, or a backup agent fails the build
 * rather than shipping.
 */
class BackupRulesTest {
    private val app = "native/android/app/src/main"

    private val sources = File(repoRoot, "native/android/app/src")

    private fun xml(path: String): Element = xml(File(repoRoot, path))

    private fun xml(file: File): Element =
        DocumentBuilderFactory
            .newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(file)
            .documentElement

    private fun Element.children(tag: String): List<Element> =
        (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<Element>().filter {
            it.tagName == tag
        }

    /** What [rules] would let through: an include, or a domain not excluded whole (`path="."`, or `"./"`). */
    private fun leaks(rules: Element): List<String> =
        rules.children("include").map { "includes ${it.getAttribute("domain")}/${it.getAttribute("path")}" } +
            (
                DOMAINS -
                    rules
                        .children(
                            "exclude",
                        ).filter { it.getAttribute("path") in WHOLE }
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

    /**
     * A rule file in a qualified folder (`res/xml-v31`) or another source set (`src/release`) wins over
     * the two above wherever it applies, so the files checked here would no longer be the ones read.
     */
    @Test
    fun `no other backup rule file anywhere in the app's sources`() {
        val checked =
            setOf("main/res/xml/data_extraction_rules.xml", "main/res/xml/backup_rules.xml")
        val others =
            sources
                .walk()
                .filter { it.isFile && it.extension == "xml" && it.parentFile.name.startsWith("xml") }
                .filter { xml(it).tagName in RULE_ROOTS }
                .map { it.relativeTo(sources).invariantSeparatorsPath }
                .filterNot { it in checked }
                .toList()

        assertEquals(emptyList<String>(), others)
    }

    /**
     * A backup agent writes whatever its code does to the cloud copy, whatever the rule files say; and
     * a manifest other than main's could set backup over it in its own variant, or take main's rule
     * attributes away with the merger's `tools:` instructions, leaving `allowBackup="true"` with no
     * rules, which backs up everything. A library's manifest could still merge an agent in, which no
     * source file here shows: the merged manifest had none when this was written.
     */
    @Test
    fun `no manifest declares a backup agent, and only main's touches backup at all`() {
        val found =
            sources
                .walk()
                .filter { it.name == "AndroidManifest.xml" }
                .flatMap { manifest ->
                    val sourceSet = manifest.relativeTo(sources).invariantSeparatorsPath.substringBefore('/')
                    val application = xml(manifest).children("application").singleOrNull()
                    if (application == null) emptyList() else touches(sourceSet, application)
                }.toList()

        assertEquals(emptyList<String>(), found)
    }

    /** What [application] in [sourceSet]'s manifest does to backup that only main's may. */
    private fun touches(
        sourceSet: String,
        application: Element,
    ): List<String> {
        val set = if (sourceSet == "main") setOf("backupAgent") else BACKUP_ATTRIBUTES
        val sets = set.filter { application.hasAttributeNS(ANDROID, it) }.map { "$sourceSet sets android:$it" }
        if (sourceSet == "main") return sets
        val merged =
            listOf("remove", "replace").flatMap { instruction ->
                application
                    .getAttributeNS(TOOLS, instruction)
                    .split(',')
                    .map { it.trim().removePrefix("android:") }
                    .filter { it in BACKUP_ATTRIBUTES }
                    .map { "$sourceSet's tools:$instruction names android:$it" }
            }
        val node =
            application
                .getAttributeNS(TOOLS, "node")
                .ifEmpty {
                    null
                }?.let { listOf("$sourceSet sets tools:node=\"$it\"") }
        return sets + merged + node.orEmpty()
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
        const val TOOLS = "http://schemas.android.com/tools"

        /** The two ways a rule names a whole domain: Android reads `./` as the current directory too. */
        val WHOLE = setOf(".", "./")

        /** The root elements of Android's two rule formats. */
        val RULE_ROOTS = setOf("data-extraction-rules", "full-backup-content")

        val BACKUP_ATTRIBUTES =
            setOf("allowBackup", "dataExtractionRules", "fullBackupContent", "fullBackupOnly", "backupAgent")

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
