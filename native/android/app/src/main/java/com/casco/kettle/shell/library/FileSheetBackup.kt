package com.casco.kettle.shell.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.casco.kettle.domain.Session
import com.casco.kettle.domain.backupFolderLabel
import com.casco.kettle.shell.list.ListRowMinHeight
import com.casco.kettle.shell.list.ListRowSeparator
import com.casco.kettle.shell.settings.BackupActions
import com.casco.kettle.shell.settings.BackupMessage
import com.casco.kettle.shell.settings.Outcome
import com.casco.kettle.shell.settings.PreferencesSaver
import com.casco.kettle.shell.settings.backUpNow
import com.casco.kettle.shell.settings.choose
import com.casco.kettle.shell.theme.DialogAction
import com.casco.kettle.shell.theme.KettleAlertDialog
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing
import com.casco.kettle.shell.theme.rememberWidestText
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.file_backupChange
import com.casco.kettle.ui.res.settings_backupFolder
import com.casco.kettle.ui.res.settings_backupFolderNone
import com.casco.kettle.ui.res.settings_backupForget
import com.casco.kettle.ui.res.settings_backupForgetDetail
import com.casco.kettle.ui.res.settings_backupInProgress
import com.casco.kettle.ui.res.settings_backupNow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The backup folder as one row (#413): the folder, and Back up now beside it once there is one. With
 * none, the row chooses one; with one, it asks whether to change it or forget it, which Settings spread
 * over two more rows until #416 left them all here. The writing and its messages are `BackupSection.kt`'s
 * (`choose`, `describe`).
 */
@Composable
internal fun BackupRow(
    folderUri: String?,
    /** Null until the log's first read lands, and backing up then would archive nothing over the last. */
    sessions: List<Session>?,
    save: PreferencesSaver,
    scope: CoroutineScope,
    backup: BackupActions,
) {
    val colors = KettleTheme.colors
    val resources = LocalResources.current
    var message by remember { mutableStateOf<BackupMessage?>(null) }
    var backingUp by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    val chooseFolder = {
        message = null
        scope.launch { message = choose(backup, save, resources) }
    }
    val label = folderUri?.let(::backupFolderLabel)
    ListRowSeparator()
    val choose: () -> Unit = {
        if (label == null) chooseFolder() else asking = true
    }
    val backUp = {
        val log = sessions
        val uri = folderUri
        if (log != null && uri != null) {
            message = null
            backingUp = true
            scope.launch {
                message = backUpNow(backup, uri, log, resources)
                backingUp = false
            }
        }
    }
    FolderLine(
        label,
        folder = { Folder(label, it, choose) },
        button =
            folderUri?.let {
                { BackUpNow(enabled = sessions != null && !backingUp, running = backingUp, backUp) }
            },
    )
    message?.let { Outcome(it.text, accent = !it.ok) }
    if (asking && label != null) {
        FolderDialog(
            label,
            onDismiss = { asking = false },
            onChange = {
                asking = false
                chooseFolder()
            },
            onForget = {
                asking = false
                message = null
                save.launch { it.copy(backupFolderUri = null) }
            },
        )
    }
}

/**
 * The folder, and Back up now beside it while the folder keeps room for its longest word; under it once
 * it can't. A fixed row squeezed the path at 200% text until it broke as "Documents/ / Kettle" (#480).
 * Measured on both of the button's labels, so "Writing…" never moves it mid-backup.
 */
@Composable
private fun FolderLine(
    label: String?,
    folder: @Composable (Modifier) -> Unit,
    button: (@Composable () -> Unit)?,
) {
    val pill =
        rememberWidestText(
            listOf(stringResource(Res.string.settings_backupNow), stringResource(Res.string.settings_backupInProgress)),
            KettleType.smallMedium,
        ) + PILL_INSET * 2
    val folderWords =
        maxOf(
            rememberWidestText(words(stringResource(Res.string.settings_backupFolder)), KettleType.rowLabel),
            rememberWidestText(words(label ?: stringResource(Res.string.settings_backupFolderNone)), KettleType.small),
        )
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (button == null || folderWords + Spacing.two + pill <= maxWidth) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = ListRowMinHeight),
                horizontalArrangement = Arrangement.spacedBy(Spacing.two),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                folder(Modifier.weight(1f))
                button?.invoke()
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(bottom = Spacing.two)) {
                folder(Modifier.fillMaxWidth())
                button()
            }
        }
    }
}

/** "Backup folder" and where it is, or that there's none yet: one button, named by its two texts. */
@Composable
private fun Folder(
    label: String?,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = KettleTheme.colors
    Column(
        modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = Spacing.two),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Text(stringResource(Res.string.settings_backupFolder), style = KettleType.rowLabel, color = colors.text)
        Text(
            label ?: stringResource(Res.string.settings_backupFolderNone),
            style = KettleType.small,
            color = colors.textSecondary,
        )
    }
}

/** Back up now, beside the folder: "Writing…" while it runs, and off until the log has been read. */
@Composable
private fun BackUpNow(
    enabled: Boolean,
    running: Boolean,
    onClick: () -> Unit,
) {
    val colors = KettleTheme.colors
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(PillShape)
            // Filled with the surface and outlined in the 3:1 `lineStrong` (#487), as the board draws it
            // (#486): a button on the sheet rather than one more outlined label.
            .background(colors.backgroundElement)
            .border(1.dp, colors.lineStrong, PillShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = PILL_INSET),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(if (running) Res.string.settings_backupInProgress else Res.string.settings_backupNow),
            style = KettleType.smallMedium,
            color = colors.text,
        )
    }
}

/**
 * The chosen folder, titled with its own path: change it, or forget it, which the captions under the row explain.
 * Forget takes the quieter slot rather than a confirmation of its own: it deletes nothing, and the
 * folder is one pick away again, as Settings' rows did, asking nothing either.
 */
@Composable
private fun FolderDialog(
    label: String,
    onDismiss: () -> Unit,
    onChange: () -> Unit,
    onForget: () -> Unit,
) = KettleAlertDialog(
    title = label,
    body = stringResource(Res.string.settings_backupForgetDetail),
    onDismissRequest = onDismiss,
    confirm = DialogAction(stringResource(Res.string.file_backupChange), onChange),
    dismiss = DialogAction(stringResource(Res.string.settings_backupForget), onForget),
)

private val PillShape = RoundedCornerShape(percent = 50)

/** Back up now's side padding, read by the row's fit check as by the pill. */
private val PILL_INSET = Spacing.three

/**
 * A text's words, and a path's segments with their slash, the pieces it can wrap between: a line can
 * break after a "/" but not before it, so "Documents/" is the piece that has to fit.
 */
private fun words(text: String) = text.split(Regex("(?<=/)| ")).filter { it.isNotEmpty() }
