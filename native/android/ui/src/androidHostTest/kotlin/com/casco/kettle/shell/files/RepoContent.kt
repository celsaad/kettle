package com.casco.kettle.shell.files

import java.io.File

/** What the app ships, read in place from the repo's `content/`. */
internal val shippedContent = ShippedContent(RepoContent(File(checkNotNull(System.getProperty("kettle.contentDir")))))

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
