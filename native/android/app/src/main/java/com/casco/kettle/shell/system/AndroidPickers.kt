package com.casco.kettle.shell.system

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import com.casco.kettle.shell.files.StoragePaths
import com.casco.kettle.shell.importer.FilePick
import com.casco.kettle.shell.settings.BackupActions
import com.casco.kettle.shell.settings.rememberBackupActions
import com.casco.kettle.shell.settings.rememberCanChooseFolder
import com.casco.kettle.shell.importer.rememberFilePicker as rememberDocumentPicker

/** [SystemPickers] on SAF and the permission prompt, answered to [activity]. */
internal class AndroidPickers(
    private val activity: Activity,
) : SystemPickers {
    @Composable
    override fun rememberFilePicker(): suspend () -> FilePick = rememberDocumentPicker(activity)

    @Composable
    override fun rememberBackup(): BackupActions? {
        val backup = rememberBackupActions(activity, remember { StoragePaths(activity.filesDir) })
        return backup.takeIf { rememberCanChooseFolder(activity) }
    }

    @Composable
    override fun rememberNotificationAsk(): () -> Unit {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
        return remember(launcher) {
            {
                if (activity.needsNotificationPermission()) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

private fun Activity.needsNotificationPermission() =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
