package com.casco.kettle.shell.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.casco.kettle.shell.theme.DialogAction
import com.casco.kettle.shell.theme.KettleAlertDialog
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.unsaved_discard
import com.casco.kettle.ui.res.unsaved_discardBody
import com.casco.kettle.ui.res.unsaved_discardTitle
import com.casco.kettle.ui.res.unsaved_discardTitleUnnamed
import com.casco.kettle.ui.res.unsaved_keepEditing
import com.casco.kettle.ui.res.unsaved_leaveBody
import org.jetbrains.compose.resources.stringResource

/**
 * Lets the navigator ask the stacked screen this is read in what it holds unsaved (#569), so a back or a
 * link that would remove it asks the user first ([Navigator.back], [Navigator.arrive]). [check] answers with
 * the user's own name for what's being edited, shown verbatim in the question, or null while nothing is
 * unsaved; the latest one given is asked. Nothing outside the stack: there is no opening to key it by, and
 * no move over a tab removes one.
 */
@Composable
fun UnsavedChanges(check: () -> Unsaved?) {
    // The entry first: a screen drawn on its own, as its tests draw it, has no navigator to ask for.
    val id = LocalStackEntry.current?.id ?: return
    val navigator = LocalNavigator.current
    val latest by rememberUpdatedState(check)
    DisposableEffect(navigator, id) {
        navigator.watchUnsaved(id) { latest() }
        onDispose { navigator.unwatchUnsaved(id) }
    }
}

/**
 * The question a move held by [Navigator.confirming] asks: discard the changes it would remove, or keep
 * editing, which drops the move. An arrival says what brought it on, which the user may not have connected
 * with the editor it closes; a back is their own, and only says what it costs. In the shell, over every
 * layer, since what an arrival asks about is usually covered or about to be. Back and a tap outside keep
 * editing: the draft is what can't come back.
 */
@Composable
fun UnsavedConfirm(navigator: Navigator) {
    val held = navigator.confirming ?: return
    // The name is the user's, interpolated rather than translated.
    val title =
        held.name?.let { stringResource(Res.string.unsaved_discardTitle, it) }
            ?: stringResource(Res.string.unsaved_discardTitleUnnamed)
    KettleAlertDialog(
        title = title,
        body =
            stringResource(
                when (held) {
                    is HeldArrival -> Res.string.unsaved_discardBody
                    is HeldBack -> Res.string.unsaved_leaveBody
                },
            ),
        onDismissRequest = navigator::keepEditing,
        confirm = DialogAction(stringResource(Res.string.unsaved_discard), navigator::discard),
        dismiss = DialogAction(stringResource(Res.string.unsaved_keepEditing), navigator::keepEditing),
    )
}
