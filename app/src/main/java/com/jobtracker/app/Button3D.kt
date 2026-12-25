package com.jobtracker.app

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Floating 3D button (2.3): a glossy gradient face sitting on a darker "slab" with a soft
 * drop shadow. On press the face sinks into the slab, the shadow shrinks and the whole
 * button gives a small springy squash; releasing it bounces back. Ripple stays on the face.
 *
 * filled = true  -> primary coloured (Add Job, Add, Save)
 * filled = false -> neutral outlined look (Cancel)
 */
@Composable
fun Jv3DButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val down = pressed && enabled

    val depth = 4.dp
    val faceOffset by animateDpAsState(
        if (down) depth else 0.dp,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "face3d"
    )
    val shadowElevation by animateDpAsState(
        if (down) 2.dp else 9.dp,
        spring(stiffness = Spring.StiffnessMedium),
        label = "shadow3d"
    )
    val squash by animateFloatAsState(
        if (down) 0.96f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "squash3d"
    )

    val base = if (filled) cs.primary else cs.surfaceContainerHigh
    val faceTop = lerp(base, Color.White, if (filled) 0.24f else 0.55f)
    val slab = if (filled) lerp(cs.primary, Color.Black, 0.40f) else lerp(cs.outline, Color.Black, 0.12f)
    val contentColor = if (filled) cs.onPrimary else cs.onSurface
    val faceBorder = if (filled)
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.05f)))
    else
        Brush.verticalGradient(listOf(cs.outline, cs.outline))

    Box(
        modifier = modifier.graphicsLayer {
            scaleX = squash
            scaleY = squash
            alpha = if (enabled) 1f else 0.7f
        },
        propagateMinConstraints = true
    ) {
        // Slab + floating shadow
        Box(
            Modifier
                .matchParentSize()
                .padding(top = depth)
                .shadow(shadowElevation, shape, ambientColor = base, spotColor = base)
                .background(slab, shape)
        )
        // Face
        Box(
            Modifier
                .padding(bottom = depth)
                .offset(y = faceOffset)
                .heightIn(min = 46.dp)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(faceTop, base)), shape)
                .border(1.dp, faceBorder, shape)
                .clickable(interactionSource = source, indication = LocalIndication.current, enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                ProvideTextStyle(LocalTextStyle.current.merge(TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold))) {
                    Row(
                        Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        content = content
                    )
                }
            }
        }
    }
}

/**
 * Round 3D "+" button (2.5): a glossy primary-coloured face on a darker slab with a floating shadow, a white
 * rim light and a soft highlight. It sinks into the slab when pressed and springs back. Colours follow the theme.
 */
@Composable
fun Jv3DFab(onClick: () -> Unit, modifier: Modifier = Modifier, contentDescription: String = "Add") {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val depth = 6.dp
    val faceOffset by animateDpAsState(
        if (pressed) depth else 0.dp,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "fab3d"
    )
    val shadowElevation by animateDpAsState(if (pressed) 3.dp else 12.dp, spring(stiffness = Spring.StiffnessMedium), label = "fabShadow")
    val squash by animateFloatAsState(
        if (pressed) 0.94f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "fabSquash"
    )
    val base = cs.primary
    val faceTop = lerp(base, Color.White, 0.30f)
    val faceBottom = lerp(base, Color.Black, 0.06f)
    val slab = lerp(base, Color.Black, 0.45f)

    Box(modifier.size(60.dp, 60.dp + depth).graphicsLayer { scaleX = squash; scaleY = squash }) {
        // slab + floating shadow
        Box(
            Modifier
                .size(60.dp)
                .align(Alignment.BottomCenter)
                .shadow(shadowElevation, CircleShape, ambientColor = base, spotColor = base)
                .background(slab, CircleShape)
        )
        // face
        Box(
            Modifier
                .size(60.dp)
                .align(Alignment.TopCenter)
                .offset(y = faceOffset)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(faceTop, base, faceBottom)), CircleShape)
                .border(1.5.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.65f), Color.White.copy(alpha = 0.05f))), CircleShape)
                .clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            // soft glossy highlight on the upper half
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 3.dp)
                    .size(width = 38.dp, height = 20.dp)
                    .background(
                        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.32f), Color.Transparent)),
                        RoundedCornerShape(percent = 50)
                    )
            )
            // minimal "+": two thin rounded strokes in the theme's on-primary colour
            val plus = cs.onPrimary
            Canvas(Modifier.size(22.dp)) {
                val w = 2.4.dp.toPx()
                drawLine(plus, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = w, cap = StrokeCap.Round)
                drawLine(plus, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), strokeWidth = w, cap = StrokeCap.Round)
            }
        }
    }
}
