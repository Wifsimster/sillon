package ovh.battistella.sillon.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ovh.battistella.sillon.ui.theme.Brand
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun Startup(play: Boolean, name: FontFamily, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var done by rememberSaveable { mutableStateOf(!play) }
    Box(modifier.fillMaxSize()) {
        content()
        if (!done) {
            val time = remember { Animatable(0f) }
            val veil = remember { Animatable(1f) }
            val scope = rememberCoroutineScope()
            suspend fun leave() {
                veil.animateTo(0f, tween(LEAVE_MS, easing = LinearEasing))
                done = true
            }
            LaunchedEffect(Unit) {
                time.animateTo(1f, tween(DRAW_MS, easing = LinearEasing))
                leave()
            }
            StartupFrame(
                time = { time.value },
                name = name,
                modifier = Modifier
                    .graphicsLayer { alpha = veil.value }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown().consume()
                            scope.launch { leave() }
                        }
                    },
            )
        }
    }
}

@Composable
fun StartupFrame(time: () -> Float, name: FontFamily, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.fillMaxSize().background(colors.background).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        CutGroove({ Cut.transform(part(time(), 0f, 0.72f)) }, Modifier.size(StartupMarkSize), groove = colors.onBackground)
        Text(
            "Sillon",
            Modifier.offset(y = StartupMarkSize / 2 + 36.dp).graphicsLayer {
                val shown = Arrive.transform(part(time(), 0.5f, 0.85f))
                alpha = shown
                translationY = (1 - shown) * 10.dp.toPx()
            },
            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = name),
            color = colors.onBackground,
        )
    }
}

@Composable
fun CutGroove(cut: () -> Float, modifier: Modifier = Modifier, groove: Color = MaterialTheme.colorScheme.onSurface, turn: () -> Float = { 0f }) {
    val hole = MaterialTheme.colorScheme.background
    Canvas(modifier) {
        val scale = size.minDimension / VIEWPORT
        val done = cut().coerceIn(0f, 1f)
        if (done > 0f) {
            val path = Path()
            val last = done * STEPS
            var i = 0f
            while (true) {
                val t = i / STEPS
                val angle = -PI / 3 + t * 2.75 * 2 * PI
                val radius = (31.0 - 15.5 * t) * scale
                val x = center.x + (radius * cos(angle)).toFloat()
                val y = center.y + (radius * sin(angle)).toFloat()
                if (i == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                if (i >= last) break
                i = (i + 1).coerceAtMost(last)
            }
            rotate((done - 1) * 110f + turn()) {
                drawPath(path, groove, style = Stroke(2.6f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        drawCircle(Brand.Label, 11f * scale)
        drawCircle(hole, 2.4f * scale)
    }
}

private fun part(time: Float, from: Float, to: Float) = ((time - from) / (to - from)).coerceIn(0f, 1f)

private val StartupMarkSize: Dp = 176.dp
private const val VIEWPORT = 66f
private const val STEPS = 220
private const val DRAW_MS = 900
private const val LEAVE_MS = 220
private val Cut = CubicBezierEasing(0.5f, 0f, 0.15f, 1f)
private val Arrive = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
