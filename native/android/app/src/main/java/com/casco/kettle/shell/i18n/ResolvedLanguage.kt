package com.casco.kettle.shell.i18n

import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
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
 * Android puts the phone's order back behind the app, so this is done again after a configuration change and
 * after any activity is created, the two times it is known to.
 */
internal fun ComponentActivity.followResolvedLanguage() {
    val app = application
    val configuration = AfterConfiguration(app)
    val created = AfterActivityCreated(app)
    app.defaultToResolvedLanguage()
    app.registerComponentCallbacks(configuration)
    app.registerActivityLifecycleCallbacks(created)
    lifecycle.addObserver(
        object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                app.unregisterComponentCallbacks(configuration)
                app.unregisterActivityLifecycleCallbacks(created)
            }
        },
    )
}

private fun Context.defaultToResolvedLanguage() = LocaleList.setDefault(resources.configuration.locales)

/**
 * The process's configuration changed. Heard from the application, since an activity in the background
 * isn't told of a change undone before it returns, such as dark mode on and off again.
 */
private class AfterConfiguration(
    private val app: Application,
) : ComponentCallbacks {
    override fun onConfigurationChanged(newConfig: Configuration) = app.defaultToResolvedLanguage()

    @Deprecated("Deprecated in the platform, and still abstract")
    override fun onLowMemory() = Unit
}

/** Any activity created in this process, Play's purchase screen included: no configuration callback hears of it. */
private class AfterActivityCreated(
    private val app: Application,
) : Application.ActivityLifecycleCallbacks {
    override fun onActivityCreated(
        activity: Activity,
        savedInstanceState: Bundle?,
    ) = app.defaultToResolvedLanguage()

    override fun onActivityStarted(activity: Activity) = Unit

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivityStopped(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(
        activity: Activity,
        outState: Bundle,
    ) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}
