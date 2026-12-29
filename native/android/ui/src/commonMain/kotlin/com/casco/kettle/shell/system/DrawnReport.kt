package com.casco.kettle.shell.system

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * How a screen says whether it is drawn with what it was waiting for, called in its composition each time
 * that changes. The app reports it to the activity (`reportFullyDrawn`); outside one, nothing listens.
 */
val LocalDrawnReport = staticCompositionLocalOf<@Composable (ready: Boolean) -> Unit> { {} }
