package com.casco.kettle.shell.theme

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.DialogProperties
import com.casco.kettle.shell.nav.LocalReachable

/** One of a dialog's buttons: its words and what it does, or, not [enabled], that it does nothing now. */
internal data class DialogAction(
    val label: String,
    val enabled: Boolean,
    val onClick: () -> Unit,
) {
    // Enabled, the usual case, keeping `DialogAction(label) { … }` and `DialogAction(label, onClick)`.
    constructor(label: String, onClick: () -> Unit) : this(label, true, onClick)
}

/**
 * An alert in Kettle's surfaces rather than Material's defaults, which aren't Kettle's palette and
 * were never contrast-checked against it: `accentText` on `backgroundElement` is RN's checked pairing.
 * [dismiss] null for a notice with one button, as RN's buttonless `Alert` is. [onDismissRequest] null
 * for a question that has to be answered: back and a tap outside then do nothing.
 *
 * Shown only while its screen can be reached ([LocalReachable], #569): a stacked screen stays composed
 * under what covers it, and its dialog's window would float over that, live, so a delete confirmed over
 * a share would close the share. Hidden, not dismissed: what opened it holds, and it shows again on back.
 * What it remembers inside itself is not held: a duration half-picked in [DurationDialog]'s steppers
 * comes back at the value it opened with, since that state lives in the window that went.
 */
@Composable
internal fun KettleAlertDialog(
    title: String,
    body: String,
    onDismissRequest: (() -> Unit)?,
    confirm: DialogAction,
    dismiss: DialogAction? = null,
) = KettleAlertDialog(title, onDismissRequest, confirm, dismiss) { Text(body) }

/** The same alert with [content] where its body would be: a control rather than a question (#440). */
@Composable
internal fun KettleAlertDialog(
    title: String,
    onDismissRequest: (() -> Unit)?,
    confirm: DialogAction,
    dismiss: DialogAction?,
    content: @Composable () -> Unit,
) {
    if (!LocalReachable.current) return
    val colors = KettleTheme.colors
    val buttons = ButtonDefaults.textButtonColors(contentColor = colors.accentText)
    AlertDialog(
        onDismissRequest = onDismissRequest ?: {},
        title = { Text(title) },
        text = content,
        confirmButton = {
            TextButton(
                confirm.onClick,
                enabled = confirm.enabled,
                colors = buttons,
            ) { Text(confirm.label) }
        },
        dismissButton =
            dismiss?.let {
                {
                    TextButton(
                        it.onClick,
                        enabled = it.enabled,
                        colors = buttons,
                    ) { Text(it.label) }
                }
            },
        containerColor = colors.backgroundElement,
        titleContentColor = colors.text,
        textContentColor = colors.textSecondary,
        properties =
            DialogProperties(
                dismissOnBackPress = onDismissRequest != null,
                dismissOnClickOutside =
                    onDismissRequest != null,
            ),
    )
}

/**
 * A menu in Kettle's way: Material's, shown only while its screen can be reached ([LocalReachable],
 * #569). A popup window of its own, so a covered screen's open menu would float over what covers it,
 * live. Hidden, not dismissed, as [KettleAlertDialog] is: it shows again on back.
 */
@Composable
internal fun KettleDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    containerColor: Color = MenuDefaults.containerColor,
    content: @Composable ColumnScope.() -> Unit,
) = DropdownMenu(
    expanded = expanded && LocalReachable.current,
    onDismissRequest = onDismissRequest,
    containerColor = containerColor,
    content = content,
)
