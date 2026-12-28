package com.casco.kettle.shell.settings

import com.casco.kettle.domain.Session
import com.casco.kettle.shell.i18n.Strings
import com.casco.kettle.storage.BackupFailure
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.settings_backupDone
import com.casco.kettle.ui.res.settings_backupFolderNotSaved
import com.casco.kettle.ui.res.settings_backupNowNoFolder
import com.casco.kettle.ui.res.settings_backupUnreachable
import com.casco.kettle.ui.res.settings_backupUnsupported
import com.casco.kettle.ui.res.settings_backupWriteFailed

/**
 * Asks for a folder and keeps it, answering what to say about it. Backing out leaves the folder already
 * chosen alone. The grant or the URI, either one lost at a restart, leaves a row that looks set and
 * stops working, so either one says so.
 */
internal suspend fun choose(
    backup: BackupActions,
    save: PreferencesSaver,
    strings: Strings,
): BackupMessage? =
    when (val pick = backup.pickFolder()) {
        FolderPick.Cancelled -> {
            null
        }

        FolderPick.Unavailable -> {
            BackupMessage(false, strings.getString(Res.string.settings_backupUnsupported))
        }

        is FolderPick.Picked -> {
            val written = save.write { it.copy(backupFolderUri = pick.uri) }
            if (written.landed &&
                pick.kept
            ) {
                null
            } else {
                BackupMessage(false, strings.getString(Res.string.settings_backupFolderNotSaved))
            }
        }
    }

/** The file sheet's Back up now: the folder written, and what to say about it. */
internal suspend fun backUpNow(
    backup: BackupActions,
    folderUri: String,
    sessions: List<Session>,
    strings: Strings,
): BackupMessage =
    backup.backUp(folderUri, sessions)?.let { BackupMessage(false, strings.describe(it)) }
        ?: BackupMessage(true, strings.getString(Res.string.settings_backupDone))

/** Only a refused write carries the platform's own reason, inside a translated sentence. */
private fun Strings.describe(failure: BackupFailure) =
    when (failure) {
        BackupFailure.NoFolder -> getString(Res.string.settings_backupNowNoFolder)
        BackupFailure.Unreachable -> getString(Res.string.settings_backupUnreachable)
        is BackupFailure.WriteFailed -> getString(Res.string.settings_backupWriteFailed, failure.detail)
    }
