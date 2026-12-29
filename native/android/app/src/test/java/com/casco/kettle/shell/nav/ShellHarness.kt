package com.casco.kettle.shell.nav

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import com.casco.kettle.shell.files.LatestFiles
import com.casco.kettle.shell.files.LocalLatestFiles
import com.casco.kettle.shell.system.ShellServices
import com.casco.kettle.shell.theme.KettleTheme

/**
 * The shell as `MainActivity` lays it out, its one view ([ShellView]) given [navigator], with each route
 * drawn by [screen]: the activity's locals, a light scheme, and the files [files] reads.
 */
internal fun AndroidComposeTestRule<*, out ComponentActivity>.showShell(
    navigator: Navigator,
    files: LatestFiles = readFiles(),
    onSplash: () -> Unit = {},
    before: (ComponentActivity) -> Unit = {},
    screen: @Composable (Route) -> Unit,
): ShellView {
    lateinit var shell: ShellView
    runOnUiThread {
        before(activity)
        shell =
            ShellView(
                activity,
                navigator,
                theme = {
                    CompositionLocalProvider(
                        LocalLatestFiles provides files,
                        LocalSplashExit provides onSplash,
                        LocalNavigator provides navigator,
                    ) { KettleTheme(darkTheme = false) { ShellServices(it) } }
                },
                content = { screen(it) },
            )
        activity.setContentView(shell)
    }
    waitForIdle()
    return shell
}
