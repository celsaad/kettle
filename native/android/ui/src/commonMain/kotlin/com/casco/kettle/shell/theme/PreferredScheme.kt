package com.casco.kettle.shell.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.casco.kettle.domain.Preferences
import com.casco.kettle.domain.ThemePreference
import com.casco.kettle.storage.readPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/**
 * Whether the chrome draws dark, from Settings → Appearance in the file at [preferences], read again each time
 * [reread] turns true: the shell passes the bar coming back, since Settings is a modal and the bar is
 * hidden under it. Native Settings, the file's only writer (#238), writes it through `LatestFiles`
 * (#237), whose [latest] the chrome follows the moment it changes,
 * with the sheet still up; null there is a read that found none, or none landed yet, and the file's
 * own read stands.
 */
@Composable
fun rememberPreferredDarkTheme(
    preferences: String,
    latest: Preferences?,
    reread: Boolean,
): Boolean {
    // Read once on the main thread, so the first frame is already the right scheme.
    var preference by remember { mutableStateOf(readThemePreference(preferences)) }
    LaunchedEffect(reread) {
        if (reread) preference = withContext(Dispatchers.IO) { readThemePreference(preferences) }
    }
    LaunchedEffect(latest?.themePreference) { latest?.let { preference = it.themePreference } }
    return isDark(preference, systemDark = isSystemInDarkTheme())
}

/** Whether [preference] means dark, on a device that is dark when [systemDark]. */
private fun isDark(
    preference: ThemePreference,
    systemDark: Boolean,
) = when (preference) {
    ThemePreference.LIGHT -> false
    ThemePreference.DARK -> true
    ThemePreference.SYSTEM -> systemDark
}

/**
 * The scheme the file at [path] pins. No file, and one RN would refuse, both follow the device, as they do in RN:
 * the bar must never pin a scheme the app around it ignores.
 */
internal fun readThemePreference(path: String): ThemePreference =
    readPreferences(path)?.themePreference ?: ThemePreference.SYSTEM
