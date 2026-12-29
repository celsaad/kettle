package com.casco.kettle.shell.i18n

import androidx.compose.runtime.Composable
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.jsNumber
import com.casco.kettle.domain.toDisplayWeight

/** A stored weight in the reader's own unit with its unit, "60 kg". */
@Composable
fun weightText(
    kg: Double,
    units: UnitSystem,
): String = strings().weightText(kg, units)

/** [weightText] as a plain function, for words said outside a composition too. */
fun Strings.weightText(
    kg: Double,
    units: UnitSystem,
): String = "${jsNumber(toDisplayWeight(kg, units))} ${getString(weightUnit(units))}"
