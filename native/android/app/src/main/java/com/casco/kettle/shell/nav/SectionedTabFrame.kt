package com.casco.kettle.shell.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.unit.dp
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.casco.kettle.shell.list.UnderlineTabs
import com.casco.kettle.shell.nav.MaxContentWidth
import com.casco.kettle.shell.theme.Spacing

/**
 * A tab with sections, Library (#413) and Progress (#414): its [header], then the sections of
 * [section]'s tab as underline tabs, then [content], the section's screen. The section rides in the
 * route (#411), so a link or a saved back stack lands on it, and a tab is a navigate like any other.
 *
 * The status bar's inset is taken here, once: the screens each take it too, and a parent's padding
 * leaves none for them, so they sit right under the tabs rather than a bar's height below them.
 */
@Composable
internal fun SectionedTabFrame(
    section: Section,
    header: @Composable () -> Unit,
    // PROTOTYPE (#660): every section's screen, for variant C's columns.
    all: (@Composable (Section) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val navigator = LocalNavigator.current
    if (all != null && ProtoLayout.sectionsSideBySide) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Column(Modifier.padding(start = Spacing.three, end = Spacing.three, top = Spacing.two)) { header() }
            Row(Modifier.weight(1f)) {
                for (each in Section.of(section.tab)) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(each.label),
                            Modifier.padding(horizontal = Spacing.three, vertical = Spacing.two),
                            style = KettleType.rowLabel,
                            color = KettleTheme.colors.textSecondary,
                        )
                        Box(Modifier.weight(1f)) { all(each) }
                    }
                    Box(Modifier.width(1.dp).fillMaxHeight().background(KettleTheme.colors.border))
                }
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier
                .widthIn(max = MaxContentWidth)
                .fillMaxWidth()
                .padding(start = Spacing.three, end = Spacing.three, top = Spacing.two),
        ) {
            header()
            UnderlineTabs(Section.of(section.tab).map { it to stringResource(it.label) }, section) {
                navigator.navigate(Route.of(it))
            }
        }
        Box(Modifier.weight(1f)) { content() }
    }
}
