package ovh.battistella.sillon.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun Dialog(
    title: String,
    onDismiss: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        val colors = MaterialTheme.colorScheme
        val shape = MaterialTheme.shapes.extraLarge
        CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
            Column(
                Modifier.widthIn(min = 280.dp, max = 560.dp).clip(shape).background(colors.surfaceContainer)
                    .border(1.dp, colors.outlineVariant, shape)
                    .semantics { paneTitle = title }
                    .padding(24.dp),
            ) {
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                Column(Modifier.weight(1f, fill = false).padding(top = 8.dp, bottom = 20.dp)) {
                    CompositionLocalProvider(LocalContentColor provides colors.onSurfaceVariant) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium) { content() }
                    }
                }
                Row(
                    Modifier.align(Alignment.End),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
            }
        }
    }
}

@Composable
fun DropdownMenu(expanded: Boolean, onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    androidx.compose.material3.DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = MaterialTheme.shapes.medium,
        containerColor = colors.surfaceContainer,
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurface) { content() }
    }
}

@Composable
fun DropdownMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    media: (@Composable () -> Unit)? = null,
    trailing: ImageVector? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val ink = if (destructive) colors.error else colors.onSurface
    CompositionLocalProvider(LocalContentColor provides ink) {
        Row(
            modifier.padding(horizontal = 4.dp).clip(MaterialTheme.shapes.extraSmall)
                .clickable(enabled = enabled, onClick = onClick)
                .fillMaxWidth()
                .defaultMinSize(minWidth = 160.dp, minHeight = if (LocalCompact.current) 34.dp else 48.dp)
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .alpha(if (enabled) 1f else DISABLED),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = if (destructive) ink else colors.onSurfaceVariant)
            media?.invoke()
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            if (trailing != null) Icon(trailing, null, Modifier.size(16.dp))
        }
    }
}

@Composable
fun <T> Select(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Button(
            onClick = { open = true },
            variant = ButtonVariant.OUTLINE,
            contentPadding = PaddingValues(start = 12.dp, end = 10.dp),
        ) {
            Text(label(selected), Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Lucide.ChevronsUpDown, null, Modifier.padding(start = 8.dp).size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                val chosen = option == selected
                DropdownMenuItem(
                    text = label(option),
                    trailing = Lucide.Check.takeIf { chosen },
                    onClick = {
                        open = false
                        onSelect(option)
                    },
                    modifier = Modifier.semantics { this.selected = chosen },
                )
            }
        }
    }
}
