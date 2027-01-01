package ovh.battistella.sillon.ui.kit

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

@Composable
fun Spinner(modifier: Modifier = Modifier, color: Color = LocalContentColor.current) {
    val turn by rememberInfiniteTransition(label = "spinner")
        .animateFloat(0f, 360f, infiniteRepeatable(tween(1_000, easing = LinearEasing)), label = "turn")
    Canvas(modifier.progressSemantics().size(24.dp).graphicsLayer { rotationZ = turn }) {
        arc(color, 270f)
    }
}

@Composable
fun ProgressRing(progress: Float, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Canvas(modifier.progressSemantics(progress).size(24.dp)) {
        arc(colors.surfaceContainerHighest, 360f)
        arc(colors.primary, 360f * progress.coerceIn(0f, 1f))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.arc(color: Color, sweep: Float) {
    val stroke = size.minDimension / 12
    drawArc(
        color,
        startAngle = -90f,
        sweepAngle = sweep,
        useCenter = false,
        topLeft = Offset(stroke, stroke),
        size = Size(size.width - 2 * stroke, size.height - 2 * stroke),
        style = Stroke(stroke, cap = StrokeCap.Round),
    )
}

@Composable
fun Progress(progress: () -> Float, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val done = MaterialTheme.colorScheme.primary
    Canvas(modifier.progressSemantics(progress().coerceIn(0f, 1f)).defaultMinSize(minWidth = 48.dp).fillMaxWidth().height(4.dp).clip(CircleShape)) {
        drawRect(track)
        drawRoundRect(done, size = size.copy(width = size.width * progress().coerceIn(0f, 1f)), cornerRadius = CornerRadius(size.height / 2))
    }
}
