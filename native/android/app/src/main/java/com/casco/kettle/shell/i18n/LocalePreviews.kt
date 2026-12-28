// The catalogue reads a plural's raw `other` form, which `pluralText` has no way to ask for.
@file:Suppress("ForbiddenImport")

package com.casco.kettle.shell.i18n

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.casco.kettle.ui.i18n.pluralText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.allPluralStringResources
import com.casco.kettle.ui.res.allStringResources
import com.casco.kettle.ui.res.common_deleteConfirmBody
import com.casco.kettle.ui.res.common_save
import com.casco.kettle.ui.res.format_session
import com.casco.kettle.ui.res.format_session_zero
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.Resource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** One preview per shipped language. A new language needs a line here as well as its bundle. */
@Preview(name = "en", locale = "en")
@Preview(name = "pt", locale = "pt")
@Preview(name = "ja", locale = "ja")
annotation class LocalePreviews

/**
 * A plain string, one carrying user data, and a plural at 0, 1 and 2, read from the generated
 * resources: the three shapes a call site uses. The exercise name is the user's own text and stays
 * untranslated.
 */
@Composable
internal fun GeneratedStringsSample(exerciseName: String = "Turkish get-up") {
    Column {
        Text(stringResource(Res.string.common_save))
        Text(stringResource(Res.string.common_deleteConfirmBody, exerciseName))
        for (count in 0..2) {
            Text(pluralText(Res.plurals.format_session, Res.string.format_session_zero, count))
        }
    }
}

/**
 * Every generated string and plural by resource name, read off `Res` itself, so a key added to the
 * bundles shows up here with no edit. That is M1's landmark for resources. `Res` holds `:ui`'s
 * resources alone, which are the generated ones. Arguments show as their `%N$s`, and a plural as its
 * `other` form.
 */
internal fun generatedResources(): List<Pair<String, Resource>> =
    (Res.allStringResources + Res.allPluralStringResources).toList().sortedBy { it.first }

@Composable
internal fun GeneratedStringsCatalogue() {
    LazyColumn {
        items(generatedResources()) { (name, resource) ->
            val text =
                when (resource) {
                    // Unformatted, as the raw `other` form: a catalogue, not a count.
                    is PluralStringResource -> pluralStringResource(resource, Int.MAX_VALUE)

                    is StringResource -> stringResource(resource)

                    else -> error("$name: Res holds strings and plurals only")
                }
            Text("$name: $text")
        }
    }
}

@LocalePreviews
@Composable
private fun GeneratedStringsPreview() {
    Surface { GeneratedStringsSample() }
}

@LocalePreviews
@Composable
private fun GeneratedStringsCataloguePreview() {
    Surface { GeneratedStringsCatalogue() }
}
