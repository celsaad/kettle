package com.casco.kettle.strings

/**
 * The bundles' languages as Android's `locale-config`, which the manifest's `android:localeConfig`
 * names (#698): the list Android 13+ offers in system Settings → Apps → Kettle → Language. Kettle has
 * no in-app language switch, so this is the only way to see a language the phone isn't set to.
 * Generated from the same bundles as the strings, so a new bundle reaches the picker with no second
 * edit. English first, as the default resources' language, then the rest by name.
 */
fun localeConfig(languages: Collection<String>): String =
    buildString {
        appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
        appendLine("<!-- Generated from locales/ by :strings. Add a bundle, not a line here. -->")
        appendLine("""<locale-config xmlns:android="http://schemas.android.com/apk/res/android">""")
        for (language in languages.sortedWith(compareBy({ it != ENGLISH }, { it }))) {
            appendLine("""    <locale android:name="$language" />""")
        }
        appendLine("</locale-config>")
    }
