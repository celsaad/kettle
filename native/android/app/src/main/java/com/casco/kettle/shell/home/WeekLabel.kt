package com.casco.kettle.shell.home

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import com.casco.kettle.shell.R

/**
 * "Week 2 · Tuesday": the number translated, the day the user's own. An empty `day` is none, as RN
 * tested it for truth: the schema takes `day: ""`.
 */
@Composable
internal fun weekLabel(
    number: Long,
    day: String?,
): String = LocalResources.current.weekLabel(number, day)

/** [weekLabel] outside a Compose UI: the home-screen widget's, which Glance draws. */
internal fun Resources.weekLabel(
    number: Long,
    day: String?,
): String {
    val week = getString(R.string.programs_week, number.toString())
    return if (day.isNullOrEmpty()) week else "$week · $day"
}
