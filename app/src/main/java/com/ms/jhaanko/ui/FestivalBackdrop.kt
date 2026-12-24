package com.ms.jhaanko.ui

import android.animation.ValueAnimator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.ms.jhaanko.peek.Festival
import kotlin.math.sin
import kotlin.random.Random

/** Position as a part of the stage, [size] 0..1. */
private class Speck(val x: Float, val y: Float, val size: Float)

private class Burst(val x: Float, val y: Float, val size: Float, val color: Color, val delay: Float)

private val BURSTS = listOf(
    Burst(0.12f, 0.44f, 0.95f, Color(0xFFFF6FA0), 0f),
    Burst(0.90f, 0.41f, 1.05f, Color(0xFFFFC93C), 0.45f),
    Burst(0.10f, 0.79f, 0.70f, Color(0xFF6BE3FF), 0.7f),
    Burst(0.92f, 0.83f, 0.80f, Color(0xFFA98BFF), 0.2f),
)
private const val BURST_MS = 2600f

/** Falling snow or fireworks behind the character. Stands still when the user turned animations off. */
@Composable
internal fun Modifier.festivalBackdrop(festival: Festival?): Modifier {
    if (festival == null) return this
    val specks = remember { Random(77).let { r -> List(46) { Speck(r.nextFloat(), r.nextFloat(), r.nextFloat()) } } }
    val time = remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        if (!ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) withFrameMillis { time.longValue = it - start }
    }
    return drawBehind {
        val ms = time.longValue
        when (festival) {
            Festival.CHRISTMAS -> snow(specks, ms)
            Festival.NEW_YEAR -> fireworks(specks, ms)
        }
    }
}

private fun DrawScope.snow(flakes: List<Speck>, ms: Long) = flakes.forEach { flake ->
    // Bigger flakes are closer, so they fall faster.
    val fallen = (flake.y + ms / 1000f * (0.03f + 0.05f * flake.size)) % 1f
    val x = flake.x * size.width + 8.dp.toPx() * sin(ms / 1400f + flake.x * 20f)
    drawCircle(Color.White, (1.5f + 3f * flake.size).dp.toPx(), Offset(x, fallen * size.height), alpha = 0.45f + 0.45f * flake.size)
}

private fun DrawScope.fireworks(stars: List<Speck>, ms: Long) {
    stars.take(26).forEach { star ->
        val twinkle = 0.45f + 0.3f * sin(ms / 600f + star.x * 30f)
        drawCircle(Color.White, (0.8f + 1.2f * star.size).dp.toPx(), Offset(star.x * size.width, star.y * size.height), alpha = twinkle)
    }
    for (burst in BURSTS) {
        val t = (ms / BURST_MS + burst.delay + 0.35f) % 1f
        // Opens quickly, hangs in the air and fades.
        val open = 1f - (1f - (t / 0.5f).coerceAtMost(1f)).let { it * it * it }
        val alpha = ((1f - t) / 0.4f).coerceIn(0f, 1f)
        val center = Offset(burst.x * size.width, burst.y * size.height)
        val unit = burst.size.dp.toPx() * open
        for (i in 0 until 14) {
            rotate(i * 360f / 14f, center) {
                drawLine(
                    burst.color, center - Offset(0f, 14f * unit), center - Offset(0f, 34f * unit),
                    4.dp.toPx() * burst.size, StrokeCap.Round, alpha = alpha,
                )
                drawCircle(burst.color, 3.4.dp.toPx() * burst.size, center - Offset(0f, 44f * unit), alpha = alpha)
            }
        }
    }
}
