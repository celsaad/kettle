// The one caller of CMP's plural lookups the ForbiddenImport rule allows: this is the zero branch it
// points everyone else to.
@file:Suppress("ForbiddenImport")

package com.casco.kettle.ui.i18n

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.ResourceEnvironment
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A plural from the generated `Res`, with i18next's zero step: `:app`'s `pluralText` over Compose
 * Multiplatform's resources. For a count of 0 it reads the plural's `_zero` string first, and only falls
 * back to the plural rule where that string is empty. CMP, like Android, never selects `zero` for
 * Portuguese, which CLDR files under `one`, so "0 sessão" rendered without it, and an explicit
 * `quantity="zero"` item is never read either (#401). Every generated plural `x` has its `x_zero`, so
 * call this rather than `pluralStringResource`. `count` is always the first argument; `args` follow it
 * in the order the comment above the resource gives.
 */
@Composable
fun pluralText(
    id: PluralStringResource,
    zeroId: StringResource,
    count: Int,
    vararg args: Any,
): String {
    // Read whatever the count, so the composition reads the same resources on every recomposition.
    val zero = stringResource(zeroId, count, *args)
    return if (count == 0 && zero.isNotEmpty()) zero else pluralStringResource(id, count, count, *args)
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
    return getPluralString(environment, id, count, count, *args)
}
