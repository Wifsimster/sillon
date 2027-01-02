package ovh.battistella.sillon.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun Card(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    shape: Shape = MaterialTheme.shapes.large,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable ColumnScope.() -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(
            modifier.clip(shape).background(color).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape).then(
                if (onClick != null) {
                    Modifier.clickable(enabled = enabled, onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                },
            ),
            content = content,
        )
    }
}

@Composable
fun Separator(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
}

@Composable
fun Item(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    overline: (@Composable () -> Unit)? = null,
    description: (@Composable () -> Unit)? = null,
    media: (@Composable () -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
    /** Smaller when [actions] ends with an icon button, which brings its own margin. */
    endPadding: Dp = 16.dp,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Row(
        modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).padding(start = 16.dp, end = endPadding, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (media != null) Tinted(colors.onSurfaceVariant) { media() }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (overline != null) Tinted(colors.onSurfaceVariant) { ProvideTextStyle(type.labelSmall, overline) }
            ProvideTextStyle(type.titleMedium.copy(lineHeight = type.titleSmall.lineHeight), title)
            if (description != null) Tinted(colors.onSurfaceVariant) { ProvideTextStyle(type.bodySmall, description) }
        }
        if (actions != null) Tinted(colors.onSurfaceVariant) { ProvideTextStyle(type.bodySmall, actions) }
    }
}

@Composable
private fun Tinted(color: Color, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalContentColor provides color, content = content)

@Composable
fun Alert(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Lucide.Info,
    destructive: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val ink = if (destructive) colors.onErrorContainer else colors.onSurface
    val shape = MaterialTheme.shapes.medium
    CompositionLocalProvider(LocalContentColor provides ink) {
        Row(
            modifier.fillMaxWidth().clip(shape)
                .background(if (destructive) colors.errorContainer else colors.surfaceContainer)
                .border(1.dp, if (destructive) colors.error.copy(alpha = 0.3f) else colors.outlineVariant, shape)
                .defaultMinSize(minHeight = 44.dp)
                .padding(start = 14.dp, end = if (actions != null) 4.dp else 14.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, null, Modifier.padding(end = 6.dp))
            Text(
                text,
                Modifier.weight(1f).padding(vertical = 6.dp),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
            actions?.invoke(this)
        }
    }
}

@Composable
fun GroupLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.semantics { heading() },
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
