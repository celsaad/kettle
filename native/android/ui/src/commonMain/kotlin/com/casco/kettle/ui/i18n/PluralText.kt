// The one caller of CMP's plural lookups the ForbiddenImport rule allows: this is the zero branch it
// points everyone else to.
@file:Suppress("ForbiddenImport")

package com.casco.kettle.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.allStringResources
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.ResourceEnvironment
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.rememberResourceEnvironment
import org.jetbrains.compose.resources.stringResource

/**
 * A plural from the generated `Res`, with i18next's zero step: for a count of 0 it reads the plural's
 * `_zero` string first, and only falls back to the plural rule where that string is empty. CMP, like
 * Android, never selects `zero` for Portuguese, which CLDR files under `one`, so "0 sessão" rendered
 * without it, and an explicit `quantity="zero"` item is never read either (#401). Every generated plural
 * `x` has its `x_zero`, so call this rather than `pluralStringResource`. `count` is always the first
 * argument; `args` follow it in the order the comment above the resource gives.
 */
@Composable
fun pluralText(
    id: PluralStringResource,
    zeroId: StringResource,
    count: Int,
    vararg args: Any,
): String {
    if (count == 0) {
        val zero = stringResource(zeroId, count, *args)
        if (zero.isNotEmpty()) return zero
    }
    // Read whether or not it's needed: it hands CMP the context the check below reads with in a preview.
    val other = stringResource(id.other, count, *args)
    val environment = rememberResourceEnvironment()
    val ruled = remember(environment, id) { runBlocking { hasPluralRules(environment, id) } }
    return if (ruled) pluralStringResource(id, count, count, *args) else other
}

/** [pluralText] outside composition, for a notification or a share sheet, in [environment]'s locale. */
suspend fun pluralText(
    environment: ResourceEnvironment,
    id: PluralStringResource,
    zeroId: StringResource,
    count: Int,
    vararg args: Any,
): String {
    if (count == 0) {
        val zero = getString(environment, zeroId, count, *args)
        if (zero.isNotEmpty()) return zero
    }
    return if (hasPluralRules(environment, id)) {
        getPluralString(environment, id, count, count, *args)
    } else {
        getString(environment, id.other, count, *args)
    }
}

/**
 * Whether CMP has plural rules for [environment]'s language, asked by trying [id]: it lacks some a phone
 * can be set to (Kinyarwanda, Māori, Tatar), throws there, and has no way to ask. Android reads `other`.
 */
private suspend fun hasPluralRules(
    environment: ResourceEnvironment,
    id: PluralStringResource,
): Boolean =
    try {
        getPluralString(environment, id, 1)
        true
    } catch (_: NoSuchElementException) {
        false
    }

/** The plural's `other` form as a string of its own, which `:strings` writes for this. */
private val PluralStringResource.other: StringResource
    get() = Res.allStringResources.getValue("${key}_other")
