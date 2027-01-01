package ovh.battistella.sillon.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

val LocalCompact = staticCompositionLocalOf { false }

internal const val DISABLED = 0.5f

enum class ButtonVariant { DEFAULT, SECONDARY, OUTLINE, GHOST, DESTRUCTIVE }

private fun ButtonVariant.container(colors: ColorScheme): Color = when (this) {
    ButtonVariant.DEFAULT -> colors.primary
    ButtonVariant.SECONDARY -> colors.surfaceContainerHigh
    ButtonVariant.OUTLINE -> colors.surfaceContainer
    ButtonVariant.GHOST -> Color.Transparent
    ButtonVariant.DESTRUCTIVE -> colors.error
}

private fun ButtonVariant.content(colors: ColorScheme, inherited: Color): Color = when (this) {
    ButtonVariant.DEFAULT -> colors.onPrimary
    ButtonVariant.DESTRUCTIVE -> colors.onError
    ButtonVariant.SECONDARY, ButtonVariant.OUTLINE -> colors.onSurface
    ButtonVariant.GHOST -> inherited
}

private fun Modifier.control(variant: ButtonVariant, shape: Shape, enabled: Boolean, colors: ColorScheme): Modifier =
    alpha(if (enabled) 1f else DISABLED)
        .clip(shape)
        .background(variant.container(colors))
        .then(if (variant == ButtonVariant.OUTLINE) Modifier.border(1.dp, colors.outlineVariant, shape) else Modifier)

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    variant: ButtonVariant = ButtonVariant.DEFAULT,
    contentPadding: PaddingValues = PaddingValues(horizontal = if (variant == ButtonVariant.GHOST) 12.dp else 16.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val ink = variant.content(colors, LocalContentColor.current)
    CompositionLocalProvider(LocalContentColor provides ink) {
        Box(
            modifier.minimumInteractiveComponentSize()
                .defaultMinSize(minHeight = if (LocalCompact.current) 36.dp else 44.dp)
                .control(variant, MaterialTheme.shapes.small, enabled, colors)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
            propagateMinConstraints = true,
        ) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) {
                Row(
                    Modifier.padding(contentPadding),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
        }
    }
}

@Composable
fun IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    variant: ButtonVariant = ButtonVariant.GHOST,
    shape: Shape = MaterialTheme.shapes.small,
    pressed: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val look = if (pressed == true) ButtonVariant.SECONDARY else variant
    val ink = if (pressed == true) colors.primary else look.content(colors, LocalContentColor.current)
    CompositionLocalProvider(LocalContentColor provides ink) {
        Box(
            modifier.minimumInteractiveComponentSize()
                .size(if (LocalCompact.current) 36.dp else 40.dp)
                .control(look, shape, enabled, colors)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .then(if (pressed != null) Modifier.semantics { selected = pressed } else Modifier),
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}
