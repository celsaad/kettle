package com.casco.kettle.shell.system

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.casco.kettle.shell.importer.FilePick
import com.casco.kettle.shell.settings.BackupActions

/**
 * The system's own screens that Kettle opens and hears back from. Each is remembered by the screen that
 * opens it, since that's where its answer lands.
 */
interface SystemPickers {
    /** The document picker and the read after it, as one call. */
    @Composable
    fun rememberFilePicker(): suspend () -> FilePick

    /** The backup folder's two, or null on a device with no folder picker. */
    @Composable
    fun rememberBackup(): BackupActions?

    /** Asks to post notifications, where the system needs asking and hasn't said yes. */
    @Composable
    fun rememberNotificationAsk(): () -> Unit
}

/** The app's [SystemPickers]. A screen that reads it can't be shown without them. */
val LocalSystemPickers = staticCompositionLocalOf<SystemPickers> { error("No SystemPickers: the shell provides them") }
