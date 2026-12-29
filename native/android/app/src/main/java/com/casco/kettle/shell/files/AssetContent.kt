package com.casco.kettle.shell.files

import android.content.res.AssetManager

/** [ContentFiles] in the APK, whose assets hold `content/` as it is. */
class AssetContent(
    private val assets: AssetManager,
) : ContentFiles {
    override fun read(path: String): String = assets.open(path).bufferedReader().use { it.readText() }

    override fun list(dir: String): List<String> = assets.list(dir).orEmpty().toList()
}
