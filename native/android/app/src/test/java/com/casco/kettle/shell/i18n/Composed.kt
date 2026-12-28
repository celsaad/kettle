package com.casco.kettle.shell.i18n

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import org.robolectric.RuntimeEnvironment
import kotlin.coroutines.EmptyCoroutineContext

/**
 * What composable [words] returns, for a test of the words alone: composed once with no UI under it, in the
 * test's configuration, so in its `@Config` language.
 */
internal fun <T> composed(words: @Composable () -> T): T {
    val context = RuntimeEnvironment.getApplication()
    val recomposer = Recomposer(EmptyCoroutineContext)
    val composition = Composition(NoUi, recomposer)
    var said: Result<T>? = null
    try {
        composition.setContent {
            CompositionLocalProvider(
                LocalContext provides context,
                LocalConfiguration provides context.resources.configuration,
                LocalDensity provides Density(context),
            ) { said = Result.success(words()) }
        }
    } finally {
        composition.dispose()
        recomposer.cancel()
    }
    return checkNotNull(said) { "Nothing was composed" }.getOrThrow()
}

private object NoUi : AbstractApplier<Unit>(Unit) {
    override fun insertTopDown(
        index: Int,
        instance: Unit,
    ) = Unit

    override fun insertBottomUp(
        index: Int,
        instance: Unit,
    ) = Unit

    override fun remove(
        index: Int,
        count: Int,
    ) = Unit

    override fun move(
        from: Int,
        to: Int,
        count: Int,
    ) = Unit

    override fun onClear() = Unit
}
