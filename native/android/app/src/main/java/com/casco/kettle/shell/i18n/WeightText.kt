package com.casco.kettle.shell.i18n

import androidx.compose.runtime.Composable
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.domain.jsNumber
import com.casco.kettle.domain.toDisplayWeight
import org.jetbrains.compose.resources.stringResource

/** A stored weight in the reader's own unit with its unit, "60 kg". The runner has its own until #593. */
@Composable
fun weightText(
    kg: Double,
    units: UnitSystem,
): String = "${jsNumber(toDisplayWeight(kg, units))} ${stringResource(weightUnitName(units))}"
