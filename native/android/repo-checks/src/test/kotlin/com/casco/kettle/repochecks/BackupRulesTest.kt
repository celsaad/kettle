package com.casco.kettle.repochecks

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The library and the log carried by both of Android's copies (#640): the user's Google backup, and
 * a phone-to-phone transfer. A rule file that excludes them, or an `<include>` that makes either copy
 * an allowlist naming something else, leaves a new phone without the training log, with nothing on
 * screen to say so. So does a backup agent, or a rule file shadowing the two checked here. All of
 * those fail the build rather than shipping.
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

    private fun Element.descendants(tag: String): List<Element> =
        getElementsByTagName(tag).let { nodes -> (0 until nodes.length).map { nodes.item(it) as Element } }

    /**
     * What [rules] would keep off a new phone: any include, since one turns its section into an
     * allowlist; any exclude of the library, the log, a folder holding either or a file inside the
     * log; and a cloud copy that switches itself off on a phone with no screen lock.
     */
    private fun losses(rules: Element): List<String> =
        rules.descendants("include").map { "includes ${it.getAttribute("domain")}/${it.getAttribute("path")}" } +
            rules
                .descendants("exclude")
                .filter { reachesKept(it.getAttribute("domain"), it.getAttribute("path")) }
                .map { "excludes ${it.getAttribute("domain")}/${it.getAttribute("path")}" } +
            rules
                .descendants("cloud-backup")
                .filter { it.getAttribute("disableIfNoEncryptionCapabilities").trim() == "true" }
                .map { "turns the cloud copy off without encryption" }

    /**
     * Whether excluding [path] in [domain] takes away any of a [KEPT] path: the path itself, a folder
     * above it, or anything inside it. Android resolves a leading `/` and a `./` segment the way a
     * file path does, so they are dropped here too.
     */
    private fun reachesKept(
        domain: String,
        path: String,
    ): Boolean {
        val base = DOMAIN_BASES[domain] ?: return false
        val excluded = "$base/${path.trim()}".split('/').filter { it.isNotEmpty() && it != "." }.joinToString("/")
        return KEPT.any { kept ->
            excluded.isEmpty() || kept == excluded || kept.startsWith("$excluded/") || excluded.startsWith("$kept/")
        }
    }

    @Test
    fun `Android 12 and later's rules keep the library and log in the Google backup and a transfer`() {
        assertEquals(emptyList<String>(), losses(xml("$app/res/xml/data_extraction_rules.xml")))
    }

    /** Android 11 and below have one set of rules for the Google backup and a transfer both. */
    @Test
    fun `Android 11 and below's rules keep the library and log`() {
        assertEquals(emptyList<String>(), losses(xml("$app/res/xml/backup_rules.xml")))
    }

    /**
     * The check itself, against the shapes that would lose the log: without this, a [reachesKept]
     * that matched nothing would pass every rule file above.
     */
    @Test
    fun `an exclude reaching the library or log counts as a loss, and one beside them doesn't`() {
        val lost =
            listOf(
                "file" to ".",
                "file" to "./",
                "file" to "exercise-tracker",
                "file" to "exercise-tracker/",
                "file" to "exercise-tracker/sessions",
                "file" to "exercise-tracker/exercises.yaml",
                "root" to "files/exercise-tracker",
                "root" to ".",
                "file" to "exercise-tracker/sessions/2026-01-01T10-00-00.yaml",
                "file" to "/exercise-tracker",
                "file" to "./exercise-tracker/./sessions",
            )
        val kept =
            listOf(
                "file" to "exercise-tracker/supporter.json",
                "file" to "exercise-tracker/sessions-old",
                "database" to ".",
                "sharedpref" to ".",
            )

        assertEquals(emptyList<Pair<String, String>>(), lost.filterNot { (d, p) -> reachesKept(d, p) })
        assertEquals(emptyList<Pair<String, String>>(), kept.filter { (d, p) -> reachesKept(d, p) })
    }

    /**
     * Unwired, a rule file is read by nothing. Today that backs up the same as the files do, but it
     * leaves this test checking files Android never reads, so the next exclude added to them would
     * pass here and do nothing, or the other way round.
     */
    @Test
    fun `the manifest turns backup on and points it at both rule files`() {
        val application = xml("$app/AndroidManifest.xml").children("application").single()

        assertEquals("true", application.getAttributeNS(ANDROID, "allowBackup"))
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
     * A backup agent backs up whatever its code does, whatever the rule files say; and a manifest
     * other than main's could set backup over it in its own variant (`allowBackup="false"` in
     * release would take the restore away from every Play install), or swap main's rule attributes
     * with the merger's `tools:` instructions. A library's manifest could still merge an agent in,
     * which no source file here shows: the merged manifest had none when this was written.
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

        /** What has to reach a new phone, by path from the app's data directory: the library and the log. */
        val KEPT = listOf("files/exercise-tracker/exercises.yaml", "files/exercise-tracker/sessions")

        /**
         * Where each domain that can hold [KEPT] starts, from the app's data directory. `device_*` is
         * device-protected storage, which holds none of it.
         */
        val DOMAIN_BASES = mapOf("root" to "", "file" to "files")

        /** The root elements of Android's two rule formats. */
        val RULE_ROOTS = setOf("data-extraction-rules", "full-backup-content")

        val BACKUP_ATTRIBUTES =
            setOf("allowBackup", "dataExtractionRules", "fullBackupContent", "fullBackupOnly", "backupAgent")
    }
}
