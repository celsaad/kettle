package com.casco.kettle.shell.files

import android.content.Context
import android.util.Log
import kotlinx.coroutines.runBlocking
import java.io.File

/** [StoragePaths] under [filesDir], spelled with `/`, which only a test on Windows has otherwise. */
fun storagePaths(filesDir: File) = StoragePaths(filesDir.invariantSeparatorsPath)

/** The process's one [LibraryGate], on Android's files, assets, language and log. */
object AndroidLibraryGate {
    private var gate: LibraryGate? = null

    /** Starts the job, if this process hasn't, as early as the activity can. */
    fun start(context: Context) = gate(context).start()

    /** Suspends until the job has run: what native's own reads wait on. */
    suspend fun prepared(context: Context) = gate(context).prepared()

    /**
     * Blocks until the job has run, on the main thread: `recoverRunner` in `MainActivity` reads the
     * library before any screen can start a session. A read and parse of one small file on every
     * launch, and a write on the launches that seed or repair it. Making this async is a change of its
     * own, and the first lever if a cold-start benchmark regresses.
     */
    fun awaitPrepared(context: Context) = runBlocking { prepared(context) }

    @Synchronized
    private fun gate(context: Context): LibraryGate =
        gate ?: context.applicationContext.let { app ->
            LibraryGate(
                storagePaths(app.filesDir),
                AssetContent(app.assets),
                language = {
                    app.resources.configuration.locales[0]
                        .toLanguageTag()
                },
                log = Logcat,
            ).also { gate = it }
        }

    private object Logcat : LibraryGateLog {
        override fun info(message: String) {
            Log.i(TAG, message)
        }

        override fun warn(message: String) {
            Log.w(TAG, message)
        }

        override fun failed(
            message: String,
            error: Exception,
        ) {
            Log.e(TAG, message, error)
        }
    }

    private const val TAG = "LibraryGate"
}
