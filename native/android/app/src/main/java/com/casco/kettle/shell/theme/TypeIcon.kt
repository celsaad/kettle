package com.casco.kettle.shell.theme

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import com.casco.kettle.ui.res.Res
import com.casco.kettle.ui.res.icon_chevron
import com.casco.kettle.ui.res.icon_expand
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * A Material Symbols vector where a `Text` used to draw a glyph (#267), drawn one em of [style] across:
 * what the font's own ligature would be at that size, so it sits beside its row's words as the glyph
 * did and grows with them at the reader's text size. Decorative, always: the control around it
 * carries the name and any expanded state.
 */
@Composable
fun TypeIcon(
    icon: DrawableResource,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) = Icon(
    painterResource(icon),
    contentDescription = null,
    modifier.size(with(LocalDensity.current) { style.fontSize.toDp() }).clearAndSetSemantics {},
    tint = color,
)

/**
 * A row's trailing chevron: › for one that opens something, ⌄ ([expanded]) for one that is open, or the ⌄
 * turned by [modifier] where a row that opens in place points down while shut.
 */
@Composable
fun Chevron(
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
) = TypeIcon(
    if (expanded) Res.drawable.icon_expand else Res.drawable.icon_chevron,
    KettleType.default,
    KettleTheme.colors.textSecondary,
    modifier,
)
