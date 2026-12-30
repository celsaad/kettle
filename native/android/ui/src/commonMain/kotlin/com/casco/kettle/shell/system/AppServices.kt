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

    /** The tip jar, or null where the platform has no store for it, and Settings then has no Support row. */
    val tips: TipServices?

    /** The rest-day reminder, or null where the platform doesn't post one, and Settings then has no switch. */
    val reminder: ReminderService?

    /** The file another app shared, at the platform's own [uri] for it, read off the main thread. */
    suspend fun readShared(uri: String): FilePick
}

/** What Support stands on ([AppServices.tips]). */
interface TipServices {
    val supporter: SupporterFile

    /** A store connection of its own, which whoever asks for it closes. */
    fun billing(): TipBilling
}

/** The rest-day reminder's alarm ([AppServices.reminder]). */
fun interface ReminderService {
    /** Sets, moves or clears it, by [log]'s newest session and the setting. */
    fun reconcile(
        log: SessionLog,
        preferences: Preferences,
    )
}

/** The app's [AppServices]. A screen that reads it can't be shown without them. */
val LocalAppServices = staticCompositionLocalOf<AppServices> { error("No AppServices: the shell provides them") }
