package com.casco.kettle.shell.files

import java.io.File

/** The repo's `content/`, read in place. */
internal val repoContent: ContentFiles = RepoContent(File(checkNotNull(System.getProperty("kettle.contentDir"))))

/** What the app ships. */
internal val shippedContent = ShippedContent(repoContent)

private class RepoContent(
    private val root: File,
) : ContentFiles {
    override fun read(path: String): String = root.resolve(path).readText()

    override fun list(dir: String): List<String> =
        root
            .resolve(dir)
            .list()
            .orEmpty()
            .toList()
}
