package io.github.xavierchevalier.qc35tuner.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import io.github.xavierchevalier.qc35tuner.protocol.NoiseLevel
import kotlin.math.PI
import kotlin.math.sin

/** The outside noise that still reaches the ear: a flat line when it is cancelled. Decorative. */
@Composable
fun NoiseWave(level: NoiseLevel?, color: Color, modifier: Modifier = Modifier) {
    val loudness by animateFloatAsState(
        targetValue = level.loudness(),
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessVeryLow),
        label = "loudness"
    )
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 9_000, easing = LinearEasing)),
        label = "phase"
    )
    val path = remember { Path() }
    Canvas(modifier) {
        path.rewind()
        val step = 1.dp.toPx()
        var x = 0f
        while (x <= size.width) {
            val y = size.height / 2 * (1 + loudness * noise(x / size.width, phase))
            if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
            x += step
        }
        drawPath(path, color, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private fun NoiseLevel?.loudness(): Float = when (this) {
    NoiseLevel.HIGH -> 0.02f
    NoiseLevel.LOW -> 0.3f
    NoiseLevel.OFF -> 0.95f
    null -> 0.12f
}

/** Three waves out of step, faded at both ends. Whole turns only, so that the animation loops without a jump. */
private fun noise(position: Float, phase: Float): Float {
    fun wave(count: Int, turns: Int) = sin(2 * PI * (count * position - turns * phase)).toFloat()
    return sin(PI * position).toFloat() * (wave(4, 3) * 0.5f + wave(9, -4) * 0.3f + wave(17, 7) * 0.2f)
}
