package com.casco.kettle.shell.theme

import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.core.view.WindowInsetsControllerCompat
import com.casco.kettle.domain.Preferences
import java.io.File

/**
 * [KettleTheme] in the scheme [preferences] pins ([rememberPreferredDarkTheme], which [latest] and
 * [reread] are passed to), with the system bars' icons drawn to contrast with what's under them (#248). Nothing else
 * sets them: the window's theme leaves them light in either scheme, white on the light background, and
 * a theme attribute couldn't follow Settings → Appearance anyway. While [runnerShown], they're the
 * runner's: whatever its field last asked for ([RunnerBarIcons]), read from [LocalRunnerBars].
 * Each of [splashExits] sets them again: on API 31 and 32
 * the splash's exit resets them from the window's theme, with nothing here recomposing to undo it.
 *
 * The shell's composition is wrapped in one, which recomposes on its own (the preferences reread on
 * Resume, for one) while the runner shows: over the runner it reads the runner's choice from
 * [RunnerBars], or it would set the shell's light icons back over the orange field (#470).
 */
@Suppress("LongParameterList") // Each is an input the bars follow; a holder would serve one call site.
@Composable
fun PreferredKettleTheme(
    preferences: File,
    latest: Preferences?,
    reread: Boolean,
    runnerShown: Boolean,
    splashExits: Int,
    content: @Composable () -> Unit,
) {
    val dark = rememberPreferredDarkTheme(preferences, latest, reread)
    val window = LocalActivity.current?.window
    val runnerBars = LocalRunnerBars.current
    // Light by default over the runner, dark in either scheme but for its orange field.
    val darkIcons = if (runnerShown) runnerBars?.darkIcons ?: false else !dark
    // A new splashExits already recomposes this, and every composition sets the icons; the key is the
    // parameter's one use, and says what an exit is for.
    key(splashExits) {
        SideEffect {
            window?.setBarIcons(darkIcons)
        }
    }
    val setBarIcons: (Boolean) -> Unit = remember(window) { { window?.setBarIcons(it) } }
    KettleTheme(dark) { CompositionLocalProvider(LocalBarIcons provides setBarIcons, content = content) }
}

private fun Window.setBarIcons(dark: Boolean) =
    WindowInsetsControllerCompat(this, decorView).run {
        isAppearanceLightStatusBars = dark
        isAppearanceLightNavigationBars = dark
    }
