package com.casco.kettle.shell.timeline

import androidx.compose.runtime.Composable
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.session_circuit_word
import org.jetbrains.compose.resources.stringResource

/** A circuit's own name, verbatim (#699), or the word "Circuit" where it has none: what its labels open with. */
@Composable
internal fun circuitWord(name: String?): String = name ?: stringResource(Res.string.session_circuit_word)
