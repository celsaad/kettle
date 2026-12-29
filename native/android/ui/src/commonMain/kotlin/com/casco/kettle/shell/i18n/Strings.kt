package com.casco.kettle.shell.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.casco.kettle.ui.i18n.pluralText
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.ResourceEnvironment
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.getSystemResourceEnvironment
import org.jetbrains.compose.resources.rememberResourceEnvironment

/**
 * `Res`'s strings as plain functions in [environment]'s language, for words that aren't a composable's
 * alone: the runner's, which its screen and its notification both say, and what a callback, a share sheet
 * or a receiver says. A composable with words of its own uses `stringResource`.
 *
 * It blocks, as `stringResource` does on Android: a string is one short read from the APK the first time,
 * and from memory after. Outside composition, make one as the words are needed and don't keep it, or it
 * goes on in the language it was made in.
 */
class Strings(
    private val environment: ResourceEnvironment = getSystemResourceEnvironment(),
) {
    fun getString(
        id: StringResource,
        vararg args: Any,
    ): String = runBlocking { getString(environment, id, *args) }

    /** `pluralText`, for a count: `count` is the first argument, and `args` follow it. */
    fun pluralText(
        id: PluralStringResource,
        zeroId: StringResource,
        count: Int,
        vararg args: Any,
    ): String = runBlocking { pluralText(environment, id, zeroId, count, *args) }
}

/** [Strings] in the composition's language, made anew when it changes. */
@Composable
fun strings(): Strings {
    val environment = rememberResourceEnvironment()
    return remember(environment) { Strings(environment) }
}
