package com.casco.kettle.shell.i18n

import androidx.compose.runtime.Composable

/** A locale as the platform's own formatters take it: `java.util.Locale` on Android. */
expect class PlatformLocale

/** The locale the composition is in, which on Android the app's language in the system's settings decides. */
@Composable
expect fun readerLocale(): PlatformLocale
