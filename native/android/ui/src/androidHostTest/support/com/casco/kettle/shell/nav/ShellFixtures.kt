package com.casco.kettle.shell.nav

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.casco.kettle.shell.files.FakeStoredFiles
import com.casco.kettle.shell.files.LatestFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** The rule every shell test drives the app's one view in. */
internal fun shellRule() = createAndroidComposeRule<ComponentActivity>()

/** Files read at once, from a fake that holds nothing. */
internal fun readFiles() =
    LatestFiles(FakeStoredFiles(), CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined)

/** The name a stand-in screen draws for [route]: its destination and its params. */
internal fun standInName(route: Route) = "Screen ${route.destination.name} ${route.params.values.joinToString()}".trim()
