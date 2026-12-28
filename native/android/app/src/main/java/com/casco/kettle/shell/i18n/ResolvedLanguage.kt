package com.casco.kettle.shell.i18n

import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/**
 * Has `Res` read the language Android resolved for `R` (#742), for as long as this activity lives. In a
 * composition `Res` takes the first of the process's default locales, which keep the phone's order, so
 * with Esperanto before Portuguese it read English beside `R`'s Portuguese. The resources' own list has
 * the resolved language first.
 *
 * Heard from the application, not the activity: Android puts the phone's order back on every change to
 * the process's configuration, and an activity in the background isn't told of one undone before it returns.
 */
internal fun ComponentActivity.followResolvedLanguage() {
    val app = applicationContext
    app.defaultToResolvedLanguage()
    val callbacks =
        object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) = app.defaultToResolvedLanguage()

            @Deprecated("Deprecated in the platform, and still abstract")
            override fun onLowMemory() = Unit
        }
    app.registerComponentCallbacks(callbacks)
    lifecycle.addObserver(
        object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) = app.unregisterComponentCallbacks(callbacks)
        },
    )
}

private fun Context.defaultToResolvedLanguage() = LocaleList.setDefault(resources.configuration.locales)
