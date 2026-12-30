package com.casco.kettle.shell.files

import com.casco.kettle.domain.Library
import com.casco.kettle.shell.system.ShellLog
import com.casco.kettle.shell.system.warn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile

/**
 * The runner's adopt (#220): a load the session ran becomes the exercise's target in the library. For
 * the life of the process, since a write may outlive the activity that asked for it.
 */
object LibraryAdopt {
    /**
     * The write itself, a change under the library's one lock ([changeLibrary]): the library it wrote
     * and its stamp, or null for none. Set once, on the app rather than a screen of it.
     */
    @Volatile var adoptTargetWeight: (suspend (exerciseId: String, weightKg: Double) -> Stamped<Library>?)? = null

    /**
     * Native wrote the library, on the main thread, handed over as written so the screens show it: an
     * editor opened after the runner builds on it, not on the library from before the adopt. The current
     * activity's, which clears it as it goes.
     */
    var onLibraryWritten: ((Stamped<Library>) -> Unit)? = null

    /** Where an adopt runs: off the main thread, for the life of the process. */
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * [weightKg] becomes [exerciseId]'s target load in the library, off the main thread, and every screen
     * shows it. The runner calls it directly (#297), and it is a change under the library's one lock, as
     * a screen's is. Only an adopt that wrote is posted: one with nothing to set (a Keep) takes a stamp
     * that only counts it as landed, and one the disk refused, or whose read it refused, takes none.
     */
    fun adoptLoad(
        exerciseId: String,
        weightKg: Double,
        log: ShellLog,
    ) {
        val write = adoptTargetWeight
        if (write == null) {
            // The app sets it before any screen shows, so this is a shell wired wrong.
            log.warn(TAG, "A load was adopted with no library to write it to; nothing was written")
            return
        }
        background.launch {
            val written = write(exerciseId, weightKg) ?: return@launch
            withContext(Dispatchers.Main) { onLibraryWritten?.invoke(written) }
        }
    }

    private const val TAG = "LibraryAdopt"
}
