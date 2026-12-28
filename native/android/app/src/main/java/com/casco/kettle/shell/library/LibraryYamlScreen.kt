package com.casco.kettle.shell.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.serializeLibraryYaml
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.files.unitsOrDevice
import com.casco.kettle.shell.form.SheetColumn
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.exerciseDetail_missing
import com.casco.kettle.ui.res.yamlView_asYaml
import com.casco.kettle.ui.res.yamlView_fresh
import com.casco.kettle.ui.res.yamlView_unitsImperial
import com.casco.kettle.ui.res.yamlView_unitsMetric
import org.jetbrains.compose.resources.stringResource

/** What the route table draws at `Destination.LibraryYaml`: one exercise of the library, as YAML. */
@Composable
fun LibraryYamlRoute(params: Map<String, String> = emptyMap()) =
    LibraryYamlScreen(LocalLatestFiles.current, params[EXERCISE_PARAM])

/**
 * Exercise detail's YAML, read-only (#444): that one exercise as a complete file, `version`, the
 * exercise, and empty workouts and programs, so Copy and Share hand over something that imports on its
 * own. The app's own serialisation, so it reads as an export would rather than as the file was last
 * hand-written, numbered and coloured. Weights are the file's kilograms whatever the reader's units,
 * and it says so above them. An id the library doesn't have, or none, says so, as Exercise detail does.
 *
 * One exercise only: the whole library was a view of its own once (#413), and a big one, laid out as a
 * single block, held the main thread for seconds before the sheet drew.
 */
@Composable
fun LibraryYamlScreen(
    files: LatestFiles,
    exerciseId: String?,
) {
    val colors = KettleTheme.colors
    val library = files.library
    val exercise = exerciseId?.let { id -> library?.exercises?.firstOrNull { it.id == id } }
    val yaml =
        remember(exercise) {
            exercise?.let { serializeLibraryYaml(Library(1, listOf(it), emptyList(), emptyList())) }
        }
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(
            SheetColumn
                .padding(horizontal = Spacing.three)
                .padding(bottom = Spacing.four)
                .navigationBarsPadding(),
        ) {
            ExerciseHeader(exercise?.name, files)
            if (yaml == null && library != null) {
                Text(
                    stringResource(Res.string.exerciseDetail_missing),
                    Modifier.padding(top = Spacing.three),
                    style = KettleType.default,
                    color = colors.textSecondary,
                )
            }
            yaml?.let {
                YamlCode(it, Modifier.padding(top = Spacing.three))
                SendActions(it)
            }
        }
    }
}

/**
 * The exercise's name, the user's, over "As YAML", then what the document is: kilograms, as the file
 * keeps them, said against the pounds the app shows where it does, and written out fresh.
 */
@Composable
private fun ExerciseHeader(
    name: String?,
    files: LatestFiles,
) {
    val colors = KettleTheme.colors
    val units = files.unitsOrDevice()
    name?.let { Text(it, style = KettleType.smallMedium, color = colors.textSecondary) }
    Text(
        stringResource(Res.string.yamlView_asYaml),
        Modifier.padding(top = Spacing.half).semantics { heading() },
        style = KettleType.subtitle,
        color = colors.text,
    )
    val weights =
        if (units == UnitSystem.IMPERIAL) {
            Res.string.yamlView_unitsImperial
        } else {
            Res.string.yamlView_unitsMetric
        }
    // Two texts, not one joined with a space: ja ends a sentence with 。 and wants no space after it.
    Text(
        stringResource(weights),
        Modifier.padding(top = Spacing.two),
        style = KettleType.small,
        color = colors.textSecondary,
    )
    Text(stringResource(Res.string.yamlView_fresh), style = KettleType.small, color = colors.textSecondary)
}
