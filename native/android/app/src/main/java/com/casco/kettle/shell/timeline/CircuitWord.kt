package com.casco.kettle.shell.timeline

import androidx.compose.runtime.Composable
import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.session_circuit_word
import org.jetbrains.compose.resources.stringResource

/**
 * A circuit's own name, verbatim (#699), or the word "Circuit" where it has none or only spaces: what its
 * labels open with.
 */
@Composable
internal fun circuitWord(name: String?): String =
    name?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.session_circuit_word)

/** [circuitWord] for the words the runner's screen and its notification share. */
internal fun Strings.circuitWord(name: String?): String =
    name?.takeIf { it.isNotBlank() } ?: getString(Res.string.session_circuit_word)
