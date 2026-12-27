package com.casco.kettle.shell.form

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.casco.kettle.shell.theme.Chevron
import com.casco.kettle.shell.theme.KettleTheme
import com.casco.kettle.shell.theme.KettleType
import com.casco.kettle.shell.theme.Spacing

/**
 * The closed face of a pick-one list that opens in place below it: [value] and a chevron, the
 * exercise editor's "Next exercise" and the program editor's workout. Named by [name], since the
 * label above it isn't tied to it, as [FormField] is: TalkBack heard "None, button, collapsed" with
 * no word of which choice it was (#724). [value] goes in as its state, so it's still read.
 */
@Composable
internal fun PickerButton(
    name: String,
    value: String,
    open: Boolean,
    onToggle: () -> Unit,
    minHeight: Dp = 48.dp,
) {
    val colors = KettleTheme.colors
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .clip(shape)
            .border(1.dp, colors.lineStrong, shape)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics {
                contentDescription = name
                stateDescription = value
                if (open) collapse { true.also { onToggle() } } else expand { true.also { onToggle() } }
            }.padding(horizontal = Spacing.two),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(value, Modifier.weight(1f), style = KettleType.smallMedium, color = colors.text)
        Chevron(expanded = open)
    }
}
