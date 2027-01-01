package ovh.battistella.sillon.ui.kit

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    val track by animateColorAsState(if (checked) colors.primary else colors.surfaceContainerHighest, label = "track")
    val thumb by animateColorAsState(if (checked) colors.onPrimary else colors.onSurfaceVariant, label = "thumb")
    val at by animateDpAsState(if (checked) 22.dp else 2.dp, label = "thumb position")
    Box(
        modifier
            .then(
                if (onCheckedChange != null) {
                    Modifier.minimumInteractiveComponentSize().clip(CircleShape)
                        .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
                } else {
                    Modifier
                },
            )
            .size(width = 44.dp, height = 24.dp)
            .alpha(if (enabled) 1f else DISABLED)
            .background(track, CircleShape)
            .border(1.dp, if (checked) Color.Transparent else colors.outline.copy(alpha = 0.5f), CircleShape)
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.offset(x = at).size(16.dp).background(thumb, CircleShape))
    }
}

@Composable
fun Checkbox(checked: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier.size(18.dp).alpha(if (enabled) 1f else DISABLED)
            .background(if (checked) colors.primary else Color.Transparent, shape)
            .border(1.dp, if (checked) colors.primary else colors.outline, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Lucide.Check, null, Modifier.size(14.dp), tint = colors.onPrimary)
    }
}

@Composable
fun RadioItem(selected: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.size(18.dp).alpha(if (enabled) 1f else DISABLED)
            .border(1.dp, if (selected) colors.primary else colors.outline, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(9.dp).background(colors.primary, CircleShape))
    }
}

@Composable
fun Toggle(pressed: Boolean, onPressedChange: (Boolean) -> Unit, text: String, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    Row(
        modifier.minimumInteractiveComponentSize().defaultMinSize(minHeight = 34.dp).clip(shape)
            .background(if (pressed) colors.surfaceContainerHigh else Color.Transparent)
            .border(1.dp, if (pressed) colors.outline else colors.outlineVariant, shape)
            .toggleable(pressed, role = Role.Checkbox, onValueChange = onPressedChange)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val shown = if (pressed) Lucide.Check else icon
        if (shown != null) Icon(shown, null, Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun Chip(selected: Boolean, text: String, onClick: () -> Unit, modifier: Modifier = Modifier, count: Int? = null) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val ink = if (selected) colors.background else colors.onSurface
    Row(
        modifier.minimumInteractiveComponentSize()
            .defaultMinSize(minWidth = if (LocalCompact.current) 40.dp else 48.dp, minHeight = if (LocalCompact.current) 30.dp else 34.dp).clip(shape)
            .background(if (selected) colors.onSurface else Color.Transparent)
            .border(1.dp, if (selected) colors.onSurface else colors.outlineVariant, shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = ink)
        if (count != null) Text(count.toString(), style = MaterialTheme.typography.labelMedium, color = if (selected) ink.copy(alpha = 0.7f) else colors.onSurfaceVariant)
    }
}

@Composable
fun <T> Tabs(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(colors.surfaceContainerHigh).padding(4.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option ->
            val on = option == selected
            val shape = MaterialTheme.shapes.extraSmall
            Box(
                Modifier.weight(1f).height(if (LocalCompact.current) 30.dp else 40.dp).clip(shape)
                    .then(
                        if (on) Modifier.background(colors.background).border(1.dp, colors.outlineVariant, shape) else Modifier,
                    )
                    .selectable(on, role = Role.RadioButton) { onSelect(option) }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(option),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) colors.onSurface else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Slider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    val active = if (enabled) colors.primary else colors.onSurface.copy(alpha = 0.38f)
    val rest = colors.onSurface.copy(alpha = 0.16f)
    androidx.compose.material3.Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        interactionSource = interaction,
        valueRange = valueRange,
        thumb = {
            Box(Modifier.size(if (LocalCompact.current) 14.dp else 18.dp).background(colors.background, CircleShape).border(2.dp, active, CircleShape))
        },
        track = { state ->
            SliderDefaults.Track(
                sliderState = state,
                modifier = Modifier.height(4.dp),
                enabled = enabled,
                colors = SliderDefaults.colors(
                    activeTrackColor = active,
                    inactiveTrackColor = rest,
                    disabledActiveTrackColor = active,
                    disabledInactiveTrackColor = rest,
                ),
                drawStopIndicator = null,
                thumbTrackGapSize = 0.dp,
                trackInsideCornerSize = 0.dp,
            )
        },
    )
}
