package com.casco.kettle.ios

import platform.Foundation.NSArgumentDomain
import platform.Foundation.NSBundle
import platform.Foundation.NSLocale
import platform.Foundation.NSUserDefaults
import platform.Foundation.preferredLanguages

/**
 * The language iOS runs the app in: the first of the reader's that the bundle declares
 * (`CFBundleLocalizations`), which is what the seed is written in and frozen as.
 */
internal fun appLanguage(): String? = NSBundle.mainBundle.preferredLocalizations.firstOrNull() as? String

/**
 * Has `Res` read the language iOS resolved, as Android's `followResolvedLanguage` does (#742). It takes the
 * first of the reader's languages, declared or not, so with French before Portuguese it read English beside
 * the Portuguese of the dates and the seed.
 *
 * Set for this process alone, in the domain launch arguments go in, so nothing is written that would outlive
 * a change of language in the phone's settings; iOS starts the app again for one. Before anything composes.
 */
internal fun followResolvedLanguage() {
    val resolved = appLanguage() ?: return
    val languages = NSLocale.preferredLanguages.filterIsInstance<String>()
    val first = resolvedFirst(languages, resolved)
    if (first == languages) return
    val defaults = NSUserDefaults.standardUserDefaults
    val arguments = defaults.volatileDomainForName(NSArgumentDomain)
    defaults.setVolatileDomain(arguments + (APPLE_LANGUAGES to first), NSArgumentDomain)
}

/** [languages] with the one [resolved] stands for first: the reader's own tag, `pt-BR` for `pt`, where there is one. */
internal fun resolvedFirst(
    languages: List<String>,
    resolved: String,
): List<String> {
    val tag = languages.firstOrNull { it == resolved || it.startsWith("$resolved-") } ?: resolved
    return listOf(tag) + (languages - tag)
}

private const val APPLE_LANGUAGES = "AppleLanguages"
