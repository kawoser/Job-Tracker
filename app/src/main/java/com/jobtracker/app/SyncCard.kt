package com.jobtracker.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

/**
 * Circular sync glyph. Waiting for Drive: two arcs spin with a soft sonar pulse. Transferring: the ring fills with
 * the real progress and a bright dot leads it. Done: the full ring with a tick. Failed: a red ring with a warning.
 */
@Composable
fun SyncRingGlyph(
    s: SyncUi, diameter: Dp, color: Color, track: Color, fail: Color,
    showCenter: Boolean, modifier: Modifier = Modifier
) {
    val done = s.phase == Phase.Done
    val failed = s.phase == Phase.Failed
    val running = s.phase == Phase.Running
    val inf = rememberInfiniteTransition(label = "ringInf")
    val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "spin")
    val pulse by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing)), label = "pulse")
    val frac by animateFloatAsState(if (done) 1f else s.fraction, tween(500, easing = FastOutSlowInEasing), label = "frac")
    val pop by animateFloatAsState(
        if (done || failed) 1f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "pop"
    )
    val c = if (failed) fail else color
    Box(modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = (diameter.toPx() * 0.09f).coerceAtLeast(2.5f)
            val arcSize = Size(size.width - stroke * 2, size.height - stroke * 2)
            val tl = Offset(stroke, stroke)
            val ctr = Offset(size.width / 2, size.height / 2)
            val r = arcSize.width / 2
            drawArc(track, 0f, 360f, false, tl, arcSize, style = Stroke(stroke))
            if (failed) {
                drawArc(c, 0f, 360f, false, tl, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            } else if (running || done) {
                val sweep = (360f * frac).coerceAtLeast(2f)
                rotate(-90f, ctr) {
                    drawArc(c, 0f, sweep, false, tl, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                if (!done) {
                    val a = Math.toRadians((-90f + sweep).toDouble())
                    drawCircle(c, stroke * 0.85f, Offset(ctr.x + r * cos(a).toFloat(), ctr.y + r * sin(a).toFloat()))
                }
            } else {
                rotate(spin, ctr) { drawArc(c, 0f, 100f, false, tl, arcSize, style = Stroke(stroke, cap = StrokeCap.Round)) }
                rotate(-spin * 1.6f + 180f, ctr) {
                    drawArc(c.copy(alpha = 0.45f), 0f, 40f, false, tl, arcSize, style = Stroke(stroke * 0.7f, cap = StrokeCap.Round))
                }
            }
            if (!done && !failed) {
                drawCircle(c.copy(alpha = (1f - pulse) * 0.28f), r + stroke * 1.6f * pulse, ctr, style = Stroke(stroke * 0.5f))
            }
        }
        if (showCenter) {
            when {
                done -> Icon(
                    Icons.Default.Check, null, tint = c,
                    modifier = Modifier.size(diameter * 0.5f).graphicsLayer { scaleX = pop; scaleY = pop }
                )
                failed -> Icon(
                    Icons.Default.Warning, null, tint = c,
                    modifier = Modifier.size(diameter * 0.46f).graphicsLayer { scaleX = pop; scaleY = pop }
                )
                running -> Text("${(frac * 100).toInt()}%", fontSize = (diameter.value * 0.25f).sp, fontWeight = FontWeight.Bold, color = c)
                else -> {}
            }
        }
    }
}

/** Sync ring drawn around the Browser button in the top bar: visible while syncing, lingers briefly when it ends. */
@Composable
fun SyncTopRing(s: SyncUi, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    var linger by remember { mutableStateOf(false) }
    LaunchedEffect(s.phase, s.token) {
        if (s.phase == Phase.Done || s.phase == Phase.Failed) {
            linger = true
            delay(1800)
            linger = false
        }
    }
    val show = s.active || linger
    val alpha by animateFloatAsState(if (show) 1f else 0f, tween(260), label = "ringAlpha")
    if (alpha > 0.01f) {
        val finished = s.phase == Phase.Done || s.phase == Phase.Failed
        val pop by animateFloatAsState(
            if (finished) 1f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "badgePop"
        )
        Box(modifier.graphicsLayer { this.alpha = alpha }) {
            SyncRingGlyph(s, 46.dp, cs.onPrimary, cs.onPrimary.copy(alpha = 0.25f), Color(0xFFFFB4AB), false)
            if (finished) {
                Box(
                    Modifier.align(Alignment.BottomEnd).size(16.dp)
                        .graphicsLayer { scaleX = pop; scaleY = pop }
                        .clip(CircleShape).background(cs.onPrimary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (s.phase == Phase.Failed) Icons.Default.Warning else Icons.Default.Check, null,
                        tint = if (s.phase == Phase.Failed) Color(0xFFB3261E) else cs.primary, modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
    }
}

/**
 * The box above "Backup & Restore" on the Profile page: a circular progress ring with the file comparison
 * (how many files were compared, uploaded and left unchanged). It hides itself again after the run.
 */
@Composable
fun SyncDoneToast(s: SyncUi, visible: Boolean, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    AnimatedVisibility(visible = visible, enter = JvMotion.expandEnter, exit = ExitTransition.None, modifier = modifier) {
        val failed = s.phase == Phase.Failed
        val done = s.phase == Phase.Done
        val backup = s.mode == "backup"
        val accent = if (failed) cs.error else cs.primary
        val shape = RoundedCornerShape(14.dp)
        val compared = s.total + s.skipped
        val title = when {
            failed -> if (backup) "Backup failed" else "Restore failed"
            done -> if (backup) "Backup complete" else "Restore complete"
            s.phase == Phase.Running -> if (s.auto) "Synchronizing…" else if (backup) "Backing up…" else "Restoring…"
            else -> "Comparing files…"
        }
        val line2 = when {
            failed || done -> s.message
            s.phase == Phase.Running -> "${s.done} of ${s.total} files · ${s.skipped} unchanged"
            else -> "Checking what changed on Drive"
        }
        val line3 = when {
            failed -> ""
            done -> if (compared > 0) "Compared $compared files" + (if (s.note.isNotEmpty()) " · ${s.note}" else "") else s.note
            s.phase == Phase.Running && s.current.isNotEmpty() -> s.current
            else -> s.note
        }
        Row(
            Modifier.fillMaxWidth()
                .clip(shape)
                .background(accent.copy(alpha = 0.10f).compositeOver(cs.surface), shape)
                .border(1.dp, accent.copy(alpha = 0.28f), shape)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SyncRingGlyph(s, 54.dp, accent, accent.copy(alpha = 0.16f), cs.error, true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = cs.onSurface)
                if (line2.isNotEmpty()) Text(line2, fontSize = 12.sp, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (line3.isNotEmpty()) Text(line3, fontSize = 11.sp, color = cs.onSurfaceVariant.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
