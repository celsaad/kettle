package com.casco.kettle.shell.files

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.casco.kettle.domain.Library
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The runner's adopt (#220): a load the session ran becomes the exercise's target in the library. For
 * the life of the process, since a write may outlive the activity that asked for it.
 */
object LibraryAdopt {
    /**
     * The write itself, a change under the library's one lock ([changeLibrary]): the library it wrote
     * and its stamp, or null for none. Set once, on the application's context rather than an activity's.
     */
    @Volatile var adoptTargetWeight: (suspend (exerciseId: String, weightKg: Double) -> Stamped<Library>?)? = null

    /**
     * Native wrote the library, on the main thread, handed over as written so the screens show it: an
     * editor opened after the runner builds on it, not on the library from before the adopt. The current
     * activity's, which clears it as it goes.
     */
    var onLibraryWritten: ((Stamped<Library>) -> Unit)? = null

    private val main = Handler(Looper.getMainLooper())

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
    ) {
        val write = adoptTargetWeight
        if (write == null) {
            // MainActivity sets it before any screen shows, so this is a shell wired wrong.
            Log.w(TAG, "A load was adopted with no library to write it to; nothing was written")
            return
        }
        background.launch {
            val written = write(exerciseId, weightKg) ?: return@launch
            main.post { onLibraryWritten?.invoke(written) }
        }
    }

    private const val TAG = "LibraryAdopt"
}

/** [adoptTargetWeight] on the real files. */
suspend fun Context.adoptTargetWeight(
    exerciseId: String,
    weightKg: Double,
): Stamped<Library>? = DiskFiles(storagePaths(filesDir)).adoptTargetWeight(exerciseId, weightKg)
