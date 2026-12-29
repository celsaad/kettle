package com.casco.kettle.shell.i18n

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import java.util.Locale

actual typealias PlatformLocale = Locale

@Composable
actual fun readerLocale(): PlatformLocale = LocalConfiguration.current.locales[0]
