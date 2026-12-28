package com.casco.kettle.shell.describe

import androidx.compose.runtime.Composable
import com.casco.kettle.domain.OverrideNote
import com.casco.kettle.domain.OverrideTarget
import com.casco.kettle.domain.OverrideValue
import com.casco.kettle.domain.jsNumber
import com.casco.kettle.shell.timeline.circuitWord
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.overrideEditor_circuitTitle
import com.casco.kettle.ui.res.programs_overrideIgnoredInvalid
import com.casco.kettle.ui.res.programs_overrideIgnoredMissing
import com.casco.kettle.ui.res.programs_overrideIgnoredUnknownKey
import org.jetbrains.compose.resources.stringResource

// An override's lines, as Program detail lists them and the program editor's rows do (#243).

/**
 * One line per patched key, plus a trailing line when the patch doesn't reach the runner at all. An
 * unknown key is noted on its own line instead: it is dropped alone while the rest still runs. Keys
 * and values are the user's YAML, verbatim; numbers as JS writes them, since that is how RN drew them.
 */
@Composable
internal fun overrideLines(note: OverrideNote): List<String> {
    val name =
        when (val target = note.target) {
            is OverrideTarget.Exercise -> {
                target.name
            }

            is OverrideTarget.Circuit -> {
                stringResource(
                    Res.string.overrideEditor_circuitTitle,
                    circuitWord(target.name),
                    target.id,
                )
            }

            is OverrideTarget.Missing -> {
                target.id
            }
        }
    val unknown = stringResource(Res.string.programs_overrideIgnoredUnknownKey)
    val lines =
        note.keys.map { key ->
            val line = "$name: ${key.key} → ${key.value.shown}"
            if (key.unknown) "$line · $unknown" else line
        }
    return when {
        note.target is OverrideTarget.Missing -> lines + stringResource(Res.string.programs_overrideIgnoredMissing)
        note.refused -> lines + stringResource(Res.string.programs_overrideIgnoredInvalid)
        else -> lines
    }
}

private val OverrideValue.shown: String
    get() =
        when (this) {
            is OverrideValue.Numeric -> jsNumber(value)
            is OverrideValue.Text -> value
        }
