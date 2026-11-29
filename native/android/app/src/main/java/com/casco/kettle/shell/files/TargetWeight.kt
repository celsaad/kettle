package com.casco.kettle.shell.files

import android.content.Context
import com.casco.kettle.domain.Library
import com.casco.kettle.domain.withTargetWeight
import java.io.IOException

/**
 * The runner's one-tap adopt (#220): kilograms straight off a logged set, set as that `reps` exercise's
 * target load in the library on disk. The library it wrote and its stamp, which the screens then show,
 * or null for none. Nothing to set (no library, an unknown id, another type) is a [LibraryChange.Keep],
 * as the RN store's `setTargetWeightKg` wrote nothing, and a disk that refuses writes nothing either:
 * the adopt stays silent, as it always was, and the set on screen keeps the load either way.
 *
 * A [changeLibrary] like any screen's, so it builds on the file as it is under the lock, not on a
 * library some screen read earlier. There is no screen's library to fall back on: an unreadable file
 * is left for the next launch to heal.
 */
suspend fun StoredFiles.adoptTargetWeight(
    exerciseId: String,
    weightKg: Double,
): Stamped<Library>? =
    try {
        val written =
            changeLibrary(shown = null) { library ->
                library.withTargetWeight(exerciseId, weightKg)?.let { LibraryChange.Write(it, Unit) }
                    ?: LibraryChange.Keep(Unit)
            }
        (written.value.change as? LibraryChange.Write)?.let { Stamped(it.library, written.stamp) }
    } catch (_: IOException) {
        null
    }

/** [adoptTargetWeight] on the real files. */
suspend fun Context.adoptTargetWeight(
    exerciseId: String,
    weightKg: Double,
): Stamped<Library>? = DiskFiles(StoragePaths(filesDir)).adoptTargetWeight(exerciseId, weightKg)
