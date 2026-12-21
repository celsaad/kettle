package com.casco.kettle.shell.nav

// PROTOTYPE (#660, "Two panes or one wide column"): throwaway, lives only on the
// prototype/adaptive-list-detail branch and is never merged. Three variants of the shell in medium and
// wide windows, switched by the pill at the bottom (debug builds only):
//   A: one wide column (MaxContentWidth 480 -> 680dp), no panes
//   B: list + detail: the tab is a 400dp list pane, Exercise detail / Program detail / workout preview
//      open in a detail pane beside it instead of being pushed
//   C: sections side by side: Library's and Progress' sections as columns instead of underline tabs
// Every variant has the rail from "Navigation in medium and wide windows" (#659).

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.pm.ApplicationInfo
import androidx.compose.ui.platform.LocalContext

object ProtoLayout {
    val variants = listOf("A" to "One wide column", "B" to "List + detail", "C" to "Sections side by side")
    var variant by mutableStateOf("B")
    var wide by mutableStateOf(false)
    var widthDp by mutableStateOf(0)

    /** In variant B, what the detail pane shows; null for its empty state. */
    var detail by mutableStateOf<Route?>(null)

    fun cycle(step: Int) {
        val i = variants.indexOfFirst { it.first == variant }
        variant = variants[(i + step + variants.size) % variants.size].first
        detail = null
    }

    val listDetail get() = wide && variant == "B"
    val sectionsSideBySide get() = wide && variant == "C"

    /** Variant B sends these to the detail pane instead of pushing them. */
    fun paneTakes(route: Route) =
        listDetail &&
            route.destination in
            setOf(Destination.ExerciseDetail, Destination.ProgramDetail, Destination.WorkoutPreview)
}

/** Stands in for the generated theme's constant: variant A widens the column in medium and wide windows. */
val MaxContentWidth: Dp
    get() = if (ProtoLayout.wide && ProtoLayout.variant == "A") 680.dp else 480.dp

val ListPaneWidth = 400.dp

@Composable
internal fun ProtoSwitcher(modifier: Modifier = Modifier) {
    val debuggable = LocalContext.current.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    if (!debuggable) return
    val name = ProtoLayout.variants.first { it.first == ProtoLayout.variant }.second
    val group =
        when {
            ProtoLayout.widthDp < 600 -> "compact"
            ProtoLayout.widthDp < 840 -> "medium"
            else -> "wide"
        }
    Row(
        modifier
            .navigationBarsPadding()
            .padding(bottom = 12.dp)
            .background(Color(0xE6202020), RoundedCornerShape(50))
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Arrow("‹", "Previous variant") { ProtoLayout.cycle(-1) }
        Text(
            "${ProtoLayout.variant} · $name · ${ProtoLayout.widthDp}dp $group",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
        Arrow("›", "Next variant") { ProtoLayout.cycle(1) }
    }
}

@Composable
private fun Arrow(
    glyph: String,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Text(glyph, color = Color.White, fontSize = 22.sp) }
}

/** Variant B's detail pane with nothing chosen. */
@Composable
internal fun EmptyDetail(color: Color) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Pick something on the left", color = color, fontSize = 15.sp)
    }
}
