package com.casco.kettle.shell.i18n

import androidx.compose.runtime.Composable
import platform.Foundation.NSLocale
import platform.Foundation.currentLocale

actual typealias PlatformLocale = NSLocale

@Composable
actual fun readerLocale(): PlatformLocale = NSLocale.currentLocale
