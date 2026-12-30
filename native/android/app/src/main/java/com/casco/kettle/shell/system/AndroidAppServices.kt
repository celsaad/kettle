package com.casco.kettle.shell.system

import android.app.Activity
import androidx.core.net.toUri
import com.casco.kettle.domain.Preferences
import com.casco.kettle.domain.SessionLog
import com.casco.kettle.shell.files.AssetContent
import com.casco.kettle.shell.files.ShippedContent
import com.casco.kettle.shell.files.storagePaths
import com.casco.kettle.shell.importer.FilePick
import com.casco.kettle.shell.importer.readPicked
import com.casco.kettle.shell.reminder.reconcileReminder
import com.casco.kettle.shell.support.DiskSupporterFile
import com.casco.kettle.shell.support.PlayTipBilling
import com.casco.kettle.shell.support.SupporterFile
import com.casco.kettle.shell.support.TipBilling
import java.io.File

/** [AppServices] on the APK's own content, `filesDir`, Play and the alarm manager. */
internal class AndroidAppServices(
    private val activity: Activity,
) : AppServices {
    override val version: String? by lazy {
        activity.packageManager.getPackageInfo(activity.packageName, 0).versionName
    }

    override val content = ShippedContent(AssetContent(activity.assets))

    override val supporter: SupporterFile = DiskSupporterFile(File(storagePaths(activity.filesDir).supporter))

    override fun tipBilling(): TipBilling = PlayTipBilling(activity)

    override fun reconcileReminder(
        log: SessionLog,
        preferences: Preferences,
    ) = activity.reconcileReminder(log, preferences)

    override suspend fun readShared(uri: String): FilePick = activity.readPicked(uri.toUri())
}
