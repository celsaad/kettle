package com.casco.kettle.shell.files

import androidx.compose.runtime.Composable
import com.casco.kettle.domain.UnitSystem
import com.casco.kettle.shell.i18n.deviceUnitSystem
import com.casco.kettle.shell.i18n.readerLocale

/** The reader's units: their setting, or their device's until they've chosen. */
@Composable
fun LatestFiles.unitsOrDevice(): UnitSystem = preferences?.unitSystem ?: deviceUnitSystem(readerLocale())
