package com.casco.kettle.shell.nav

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.casco.kettle.shell.list.UnderlineTabs
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.MaxContentWidth
import com.casco.kettle.shell.theme.Spacing
import org.jetbrains.compose.resources.stringResource

/**
 * A tab with sections, Library (#413) and Progress (#414): its [header], then the sections of
 * [section]'s tab as underline tabs, then [content], the section's screen. The section rides in the
 * route (#411), so a link or a saved back stack lands on it, and a tab is a navigate like any other.
 *
 * With [sideBySide], in a window 600dp wide or more (#685) the sections can sit in a row instead, each
 * under its own heading and at most [MaxContentWidth] wide, and the underline tabs go: they were there only
 * for want of room. Only when each section gets [MIN_SECTION_WIDTH] times the text scale, though: beside the
 * rail at 600dp each had about 250dp, and at 200% text a week's dates wrapped a letter to a line. The
 * route still names a section, so a link lands and the tabs come back on it when the window narrows. Each
 * section's screen is movable, so the one on screen keeps its scroll across the change, and keeps what it
 * saves under its own key while it's off screen, so the other one, scrolled or searched side by side, is as
 * it was when the window widens again or its tab is chosen.
 *
 * The status bar's inset is taken here, once: the screens each take it too, and a parent's padding
 * leaves none for them, so they sit right under the tabs rather than a bar's height below them.
 */
@Composable
internal fun SectionedTabFrame(
    section: Section,
    header: @Composable () -> Unit,
    sideBySide: Boolean = false,
    content: @Composable (Section) -> Unit,
) {
    val sections = Section.of(section.tab)
    val contentNow by rememberUpdatedState(content)
    val keep by rememberUpdatedState(sideBySide)
    val saved = rememberSaveableStateHolder()
    val screens =
        remember(sections) {
            sections.associateWith {
                movableContentOf {
                    // With sideBySide at any width, so a section that went off screen comes back as it was,
                    // and Progress's tabs on a phone remember each section too. Library's open one afresh.
                    if (keep) saved.SaveableStateProvider(it.name) { contentNow(it) } else contentNow(it)
                }
            }
        }
    val medium = sideBySide && LocalWindowGroup.current.width != WidthGroup.Compact
    val navigator = LocalNavigator.current
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding()) {
        val room =
            (minOf(maxWidth, MaxContentWidth * sections.size) - Spacing.four * (sections.size - 1)) / sections.size
        val wide = medium && room >= MIN_SECTION_WIDTH * LocalDensity.current.fontScale
        Frame(section, wide, header, screens, onTab = { navigator.navigate(Route.of(it)) })
    }
}

@Composable
private fun Frame(
    section: Section,
    wide: Boolean,
    header: @Composable () -> Unit,
    screens: Map<Section, @Composable () -> Unit>,
    onTab: (Section) -> Unit,
) {
    val sections = Section.of(section.tab)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        val columns = if (wide) sections.size else 1
        val width = Modifier.widthIn(max = MaxContentWidth * columns + Spacing.four * (columns - 1)).fillMaxWidth()
        Column(width.padding(start = Spacing.three, end = Spacing.three, top = Spacing.two)) {
            header()
            if (!wide) {
                UnderlineTabs(sections.map { it to stringResource(it.label) }, section, onTab)
            }
        }
        if (wide) {
            Row(width.weight(1f), horizontalArrangement = Arrangement.spacedBy(Spacing.four)) {
                sections.forEach {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(it.label),
                            Modifier
                                .padding(start = Spacing.three, end = Spacing.three, top = Spacing.three)
                                .semantics { heading() },
                            style = KettleType.heading,
                            color = KettleTheme.colors.text,
                        )
                        Box(Modifier.weight(1f)) { screens.getValue(it)() }
                    }
                }
            }
        } else {
            Box(Modifier.weight(1f)) { screens.getValue(section)() }
        }
    }
}

/** The least a section gets beside another, at 1x text: the narrowest phone's width, which every screen holds. */
private val MIN_SECTION_WIDTH = 320.dp
