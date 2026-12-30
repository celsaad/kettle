package com.casco.kettle.shell.files

import com.casco.kettle.storage.PreparedLibrary
import com.casco.kettle.storage.prepareLibrary
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

/**
 * The launch's seed and repair of `exercises.yaml` (#220, #221), once for each of these, which is once
 * per process: each app holds one. Everything that reads the library waits for it, native's reads through
 * [prepared] and Android's runner recovery by blocking on that.
 */
class LibraryGate(
    private val paths: StoragePaths,
    private val content: ContentFiles,
    /** The device's language as a BCP 47 tag. The seed is in it, frozen from then on as the user's data. */
    private val language: () -> String?,
    private val log: LibraryGateLog,
    io: CoroutineDispatcher = Dispatchers.IO,
) {
    // Lazy, so [start] and a read that beats it start the one job between them.
    private val preparing = CoroutineScope(SupervisorJob() + io).async(start = CoroutineStart.LAZY) { prepare() }

    /** Starts the job, if nothing has, as early as the app can, so it overlaps the app's own start. */
    fun start() {
        preparing.start()
    }

    /**
     * Suspends until the job has run, starting it if nothing has: what native's own reads wait on
     * (`LatestFiles`), so a first launch's screens find the seed.
     */
    suspend fun prepared() = preparing.await()

    @Suppress("TooGenericExceptionCaught") // Why is at the catch.
    private fun prepare() {
        try {
            val seed = { ShippedContent(content).seed(language()) }
            report(prepareLibrary(paths.library, seed, sessions = paths.sessions))
        } catch (error: Exception) {
            // Anything, not just a disk that refuses: this rethrows from [prepared], on Android on the main
            // thread before any screen, so a shipped-content defect or a SecurityException would crash every
            // launch. Degraded, the screens find what's there, which on a first launch is nothing and shows
            // their error, and the next launch tries again.
            log.failed("Could not prepare the library", error)
        }
    }

    // Log lines, not a notice: nobody is looking at a screen yet.
    private fun report(prepared: PreparedLibrary) =
        when (prepared) {
            PreparedLibrary.Found -> {}

            PreparedLibrary.Seeded -> {
                log.info("No library yet; wrote the seed")
            }

            // A failed session write keeps its old pair, so for a lone day relabelled A, Today may offer
            // that A again rather than the slot after it.
            is PreparedLibrary.Repaired -> {
                log.warn(
                    "exercises.yaml was refused (${prepared.why}); repaired in place, the rest kept; " +
                        "${prepared.sessionsMoved} sessions moved with their slot, " +
                        "${prepared.sessionsNotMoved} couldn't be",
                )
            }

            is PreparedLibrary.Reseeded -> {
                val aside = prepared.quarantined?.substringAfterLast('/')
                val kept = aside?.let { "the old file kept as $it" } ?: "the old file lost"
                log.warn("exercises.yaml failed to parse (${prepared.why}); reseeded, $kept")
            }
        }
}

/** Where [LibraryGate] says what it did: the platform's log. */
interface LibraryGateLog {
    fun info(message: String)

    fun warn(message: String)

    fun failed(
        message: String,
        error: Exception,
    )
}
