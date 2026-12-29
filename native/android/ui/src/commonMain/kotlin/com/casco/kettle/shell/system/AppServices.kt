package com.casco.kettle.shell.system

import androidx.compose.runtime.staticCompositionLocalOf
import com.casco.kettle.domain.Preferences
import com.casco.kettle.domain.SessionLog
import com.casco.kettle.shell.files.ShippedContent
import com.casco.kettle.shell.importer.FilePick
import com.casco.kettle.shell.support.SupporterFile
import com.casco.kettle.shell.support.TipBilling

/** What the app holds that a screen asks for, beside the user's own files ([LocalAppServices]). */
interface AppServices {
    /** The app's version, as Settings prints it; null where the system won't say. */
    val version: String?

    val content: ShippedContent

    val supporter: SupporterFile

    /** A store connection of its own, which whoever asks for it closes. */
    fun tipBilling(): TipBilling

    /** Sets, moves or clears the rest-day reminder's alarm, by [log]'s newest session and the setting. */
    fun reconcileReminder(
        log: SessionLog,
        preferences: Preferences,
    )

    /** The file another app shared, at the platform's own [uri] for it, read off the main thread. */
    suspend fun readShared(uri: String): FilePick
}

/** The app's [AppServices]. A screen that reads it can't be shown without them. */
val LocalAppServices = staticCompositionLocalOf<AppServices> { error("No AppServices: the shell provides them") }
