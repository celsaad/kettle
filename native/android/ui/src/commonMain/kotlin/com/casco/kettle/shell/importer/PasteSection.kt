package com.casco.kettle.shell.importer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.casco.kettle.shell.form.FieldKind
import com.casco.kettle.shell.form.FieldOptions
import com.casco.kettle.shell.form.FormField
import com.casco.kettle.shell.form.SmallButton
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.import_clipboardEmpty
import com.casco.kettle.ui.res.import_clipboardFailed
import com.casco.kettle.ui.res.import_pasteFromClipboard
import com.casco.kettle.ui.res.import_pastePlaceholder
import com.casco.kettle.ui.res.import_pasteToggle
import com.casco.kettle.ui.res.import_pasteToggleDetail
import com.casco.kettle.ui.res.import_reviewPaste
import org.jetbrains.compose.resources.stringResource

/**
 * Pasted YAML: the toggle, the box, filling it from the clipboard, and Review. An assistant's YAML is
 * text in a chat window, and saving it to a file on a phone to hand back to the picker buys nothing.
 */
@Composable
internal fun PasteSection(importer: Importer) {
    val colors = KettleTheme.colors
    val pasting = importer.pasting
    PickBox(
        stringResource(Res.string.import_pasteToggle),
        stringResource(Res.string.import_pasteToggleDetail),
        onClick = { importer.pasting = !pasting },
        modifier =
            Modifier.semantics {
                if (pasting) {
                    collapse { true.also { importer.pasting = false } }
                } else {
                    expand { true.also { importer.pasting = true } }
                }
            },
    )
    if (!pasting) return
    Box(Modifier.padding(top = Spacing.two)) {
        FormField(
            importer.pasted,
            importer::edit,
            name = stringResource(Res.string.import_pastePlaceholder),
            placeholder = stringResource(Res.string.import_pastePlaceholder),
            FieldOptions(kind = FieldKind.Code, minHeight = 132.dp, fill = colors.backgroundElement),
        )
    }
    ClipboardRow(importer)
    // Off while a file is being read, as the pack rows are, so a second source can't race the first.
    val canReview = !importer.busy && importer.pasted.isNotBlank()
    Box(
        Modifier
            .padding(top = Spacing.two)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(ButtonShape)
            .background(colors.accentSoft.dimmedUnless(canReview))
            .clickable(enabled = canReview, role = Role.Button, onClick = { importer.reviewPaste() }),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(Res.string.import_reviewPaste),
            style = KettleType.heading,
            color = colors.accentText.dimmedUnless(canReview),
        )
    }
    RefusalAt(RefusalSite.Paste, importer)
}

/**
 * Paste from clipboard and its note. The return leg of the trip the brief starts: on a phone the
 * alternative is a long-press, a Paste bubble and a caret, for text that arrived from another app
 * seconds ago.
 */
@Composable
private fun ClipboardRow(importer: Importer) {
    Column(
        Modifier.padding(top = Spacing.three - 2.dp),
        verticalArrangement = Arrangement.spacedBy(Spacing.one + 2.dp),
    ) {
        SmallButton(
            stringResource(Res.string.import_pasteFromClipboard),
            KettleTheme.colors.accentText,
            onClick = importer::pasteFromClipboard,
        )
        importer.pasteNote?.let {
            // "Empty, or access was denied": Android can't tell the reader which, so neither is claimed.
            Note(
                stringResource(
                    if (it == PasteNote.Empty) Res.string.import_clipboardEmpty else Res.string.import_clipboardFailed,
                ),
            )
        }
    }
}
