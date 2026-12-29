package com.casco.kettle.storage

/** Why a backup didn't happen. Only [WriteFailed] carries a platform string, the reason the OS gave. */
sealed interface BackupFailure {
    data object NoFolder : BackupFailure

    data object Unreachable : BackupFailure

    data class WriteFailed(
        val detail: String,
    ) : BackupFailure
}
