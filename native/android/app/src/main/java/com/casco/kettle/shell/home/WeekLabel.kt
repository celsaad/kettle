package com.casco.kettle.shell.home

import android.content.res.Resources
import androidx.compose.runtime.Composable
import com.casco.kettle.shell.R
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.programs_week
import org.jetbrains.compose.resources.stringResource

/**
 * "Week 2 · Tuesday": the number translated, the day the user's own. An empty `day` is none, as RN
 * tested it for truth: the schema takes `day: ""`.
 */
@Composable
internal fun weekLabel(
    number: Long,
    day: String?,
): String = weekLabel(stringResource(Res.string.programs_week, number.toString()), day)

/** [weekLabel] outside a Compose UI: the home-screen widget's, which Glance draws and which still reads `R` (#593). */
internal fun Resources.weekLabel(
    number: Long,
    day: String?,
): String = weekLabel(getString(R.string.programs_week, number.toString()), day)

private fun weekLabel(
    week: String,
    day: String?,
): String = if (day.isNullOrEmpty()) week else "$week · $day"
