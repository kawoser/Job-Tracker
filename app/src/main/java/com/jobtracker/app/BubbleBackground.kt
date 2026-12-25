package com.jobtracker.app

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.material3.MaterialTheme
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private class Bubble(
    val x: Float,        // 0..1 horizontal anchor
    val r: Float,        // radius as fraction of width
    val speed: Float,    // screens per second
    val phase: Float,    // drift phase
    val sway: Float,     // drift amplitude (fraction of width)
    val start: Float,    // initial progress 0..1
    val tone: Int
)

/** Soft theme-coloured bubbles that float slowly upward. Drawn only (no recomposition per frame). */
@Composable
fun BubbleBackground(modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val tones = listOf(cs.primary, cs.tertiary, cs.secondary)
    val bubbles = remember {
        val rnd = Random(7)
        List(16) {
            Bubble(
                x = rnd.nextFloat(), r = 0.03f + rnd.nextFloat() * 0.07f,
                speed = 0.018f + rnd.nextFloat() * 0.03f, phase = rnd.nextFloat() * 6.28f,
                sway = 0.02f + rnd.nextFloat() * 0.04f, start = rnd.nextFloat(), tone = it % 3
            )
        }
    }
    var timeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) timeSec += ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
                last = now
            }
        }
    }
    Canvas(modifier) {
        val t = timeSec // read in draw phase only
        val w = size.width
        val h = size.height
        bubbles.forEach { b ->
            val r = b.r * w
            val span = 1f + 2f * r / h
            val prog = (b.start + t * b.speed) % 1f
            val cy = h + r - prog * span * h
            val cx = b.x * w + sin(prog * 2f * PI.toFloat() * 2f + b.phase) * b.sway * w
            val fade = (minOf(prog, 1f - prog) * 6f).coerceIn(0f, 1f)
            val c = tones[b.tone]
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(c.copy(alpha = 0.04f * fade), c.copy(alpha = 0.16f * fade)),
                    center = Offset(cx, cy), radius = r
                ),
                radius = r, center = Offset(cx, cy)
            )
            drawCircle(c.copy(alpha = 0.22f * fade), r, Offset(cx, cy), style = Stroke(1.2f))
            drawCircle(c.copy(alpha = 0.25f * fade), r * 0.18f, Offset(cx - r * 0.38f, cy - r * 0.38f))
        }
    }
}
