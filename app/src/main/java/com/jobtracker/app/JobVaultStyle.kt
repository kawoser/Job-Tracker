package com.jobtracker.app

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import android.graphics.Color as AColor
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// =====================================================================
// Job Vault style — every value below was read from the decompiled Job Vault.apk
// =====================================================================

// ---- Colour schemes (light + dark) ----
private val jvLightBg = Color(0xFFF6F8F9)
private val jvDarkBg = Color(0xFF0A1316)

val JvLightColors = lightColorScheme(
    primary = Color(0xFF0F766E), onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEFEA), onPrimaryContainer = Color(0xFF00302C),
    secondary = Color(0xFF4B5E66), onSecondary = Color.White,
    secondaryContainer = Color(0xFFEAF0F1), onSecondaryContainer = Color(0xFF1F2E34),
    tertiary = Color(0xFF2F6FED), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCE7FD), onTertiaryContainer = Color(0xFF0B2A66),
    background = jvLightBg, onBackground = Color(0xFF0E1A1F),
    surface = Color.White, onSurface = Color(0xFF0E1A1F),
    surfaceVariant = Color(0xFFEAF0F1), onSurfaceVariant = Color(0xFF4B5E66),
    error = Color(0xFFDC2626), errorContainer = Color(0xFFFDE4E1), onErrorContainer = Color(0xFF7A1B14),
    outline = Color(0xFFC3D0D4), outlineVariant = Color(0xFFE0E8EA),
    // Not defined in Job Vault: derived so dialogs, menus and pickers match the palette
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = lerp(jvLightBg, Color.White, 0.5f),
    surfaceContainer = lerp(jvLightBg, Color(0xFF0F766E), 0.03f),
    surfaceContainerHigh = lerp(jvLightBg, Color(0xFF0F766E), 0.06f),
    surfaceContainerHighest = lerp(jvLightBg, Color(0xFF0F766E), 0.09f),
)

val JvDarkColors = darkColorScheme(
    primary = Color(0xFF5EEAD4), onPrimary = Color(0xFF00332E),
    primaryContainer = Color(0xFF0F4A45), onPrimaryContainer = Color(0xFFBDF5EC),
    secondary = Color(0xFF9FB4BA), onSecondary = Color(0xFF14232A),
    secondaryContainer = Color(0xFF18272C), onSecondaryContainer = Color(0xFFD3E0E4),
    tertiary = Color(0xFF8AB4FF), onTertiary = Color(0xFF0B1E3F),
    tertiaryContainer = Color(0xFF1B3566), onTertiaryContainer = Color(0xFFD6E4FF),
    background = jvDarkBg, onBackground = Color(0xFFE6F0F2),
    surface = Color(0xFF101C20), onSurface = Color(0xFFE6F0F2),
    surfaceVariant = Color(0xFF18272C), onSurfaceVariant = Color(0xFF9FB4BA),
    error = Color(0xFFF87171), errorContainer = Color(0xFF5C1A15), onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF4F666D), outlineVariant = Color(0xFF22343A),
    surfaceContainerLowest = lerp(jvDarkBg, Color.Black, 0.3f),
    surfaceContainerLow = Color(0xFF0D181C),
    surfaceContainer = Color(0xFF101C20),
    surfaceContainerHigh = Color(0xFF15232A),
    surfaceContainerHighest = Color(0xFF18272C),
)

/** Accent colours used for tinted cards, status chips and tags. */
object JvStatus {
    val Green = Color(0xFF16A34A)
    val Amber = Color(0xFFD97706)
    val Orange = Color(0xFFF59E0B)
    val Red = Color(0xFFDC2626)
    val Blue = Color(0xFF2F6FED)
    val Gray = Color(0xFF6B7280)
    val Violet = Color(0xFF7C3AED)
    val Pink = Color(0xFFE0457B)
    val Indigo = Color(0xFF4F46E5)
}

// ---- Shapes: 8 / 8 / 12 / 16 ----
val JvShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
)

// ---- Typography: Hind Siliguri (Bangla + Latin) ----
val HindSiliguri = FontFamily(
    Font(R.font.hindsiliguri_regular, FontWeight.Normal),
    Font(R.font.hindsiliguri_medium, FontWeight.Medium),
    Font(R.font.hindsiliguri_semibold, FontWeight.SemiBold),
    Font(R.font.hindsiliguri_bold, FontWeight.Bold),
)

private fun ts(size: Int, line: Int, w: FontWeight, ls: Double = 0.0) =
    TextStyle(fontFamily = HindSiliguri, fontWeight = w, fontSize = size.sp, lineHeight = line.sp, letterSpacing = ls.sp)

val JvTypography = Typography(
    displayLarge = ts(57, 64, FontWeight.Normal, -0.25),
    displayMedium = ts(45, 52, FontWeight.Normal),
    displaySmall = ts(36, 44, FontWeight.Normal),
    headlineLarge = ts(24, 32, FontWeight.Bold),
    headlineMedium = ts(22, 30, FontWeight.Bold),
    headlineSmall = ts(20, 28, FontWeight.Bold),
    titleLarge = ts(18, 26, FontWeight.Bold),
    titleMedium = ts(16, 22, FontWeight.SemiBold, 0.15),
    titleSmall = ts(14, 20, FontWeight.SemiBold, 0.1),
    bodyLarge = ts(14, 21, FontWeight.Normal, 0.1),
    bodyMedium = ts(14, 20, FontWeight.Normal, 0.1),
    bodySmall = ts(12, 16, FontWeight.Normal, 0.4),
    labelLarge = ts(14, 20, FontWeight.Medium, 0.1),
    labelMedium = ts(12, 16, FontWeight.Medium, 0.5),
    labelSmall = ts(11, 16, FontWeight.Medium, 0.5),
)

// ---- Motion: durations, delays and easing copied from Job Vault ----
object JvMotion {
    val Easing = FastOutSlowInEasing
    val LinearOutSlowIn = CubicBezierEasing(0f, 0f, 0.2f, 1f)

    /** Bottom-dock tab switch: slide by 1/3 of the width + crossfade. direction = +1 right, -1 left. */
    fun tabSwitch(direction: Int): ContentTransform =
        ContentTransform(
            targetContentEnter = slideInHorizontally(tween(420, easing = LinearOutSlowIn)) { it * direction / 8 } +
                fadeIn(tween(300, delayMillis = 40, easing = LinearOutSlowIn)),
            initialContentExit = slideOutHorizontally(tween(360, easing = Easing)) { -direction * it / 10 } +
                fadeOut(tween(200, easing = Easing)),
            targetContentZIndex = 1f,
            sizeTransform = null
        )

    // Opening a sub-page: the new page slides over, the old one drifts back 1/3 and fades
    val pushEnter: EnterTransition = slideInHorizontally(tween(340, easing = Easing)) { it }
    val pushExit: ExitTransition = slideOutHorizontally(tween(340, easing = Easing)) { -it / 3 } + fadeOut(tween(150))
    // Going back
    val popEnter: EnterTransition = slideInHorizontally(tween(340, easing = Easing)) { -it / 3 } + fadeIn(tween(220, delayMillis = 60))
    val popExit: ExitTransition = slideOutHorizontally(tween(340, easing = Easing)) { it }

    val overlayEnter: EnterTransition = fadeIn(tween(260, delayMillis = 80)) + slideInVertically(tween(300, easing = Easing)) { it / 6 }
    val overlayExit: ExitTransition = fadeOut(tween(120))
    val popInEnter: EnterTransition = fadeIn(tween(380, delayMillis = 80)) + scaleIn(tween(380, easing = Easing), initialScale = 0.6f)
    val popInExit: ExitTransition = fadeOut(tween(200)) + scaleOut(tween(200), targetScale = 1.3f)

    /** Sections that open and close. */
    val expandEnter: EnterTransition = expandVertically(tween(420, easing = Easing)) + fadeIn(tween(360, delayMillis = 60))
    val collapseExit: ExitTransition = shrinkVertically(tween(320, easing = Easing)) + fadeOut(tween(180))

    const val PressFeedback = 150
    const val DockSlide = 520
}

// ---- Buttons: 46dp tall, 14dp corners, 8dp side padding, 14sp SemiBold label ----
private val JvButtonShape = RoundedCornerShape(14.dp)
private val JvButtonPadding = PaddingValues(horizontal = 8.dp)

@Composable
fun JvButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        modifier = modifier.height(46.dp),
        enabled = enabled,
        shape = JvButtonShape,
        colors = colors ?: ButtonDefaults.buttonColors(
            containerColor = cs.primary,
            contentColor = cs.onPrimary,
            disabledContainerColor = cs.primary.copy(alpha = 0.7f),   // disabled = 70% alpha, as in Job Vault
            disabledContentColor = cs.onPrimary,
        ),
        contentPadding = JvButtonPadding,
    ) {
        ProvideTextStyle(LocalTextStyle.current.merge(TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold))) {
            content()
        }
    }
}

@Composable
fun JvOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(46.dp),
        enabled = enabled,
        shape = JvButtonShape,
        colors = colors ?: ButtonDefaults.outlinedButtonColors(contentColor = cs.onSurface),
        border = BorderStroke(1.dp, cs.outline),
        contentPadding = JvButtonPadding,
    ) {
        ProvideTextStyle(LocalTextStyle.current.merge(TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold))) {
            content()
        }
    }
}

// ---- Tinted cards: tint at 10% over the surface, 1dp tint border at 28%, 14dp corners ----
@Composable
fun jvTint(index: Int): Color {
    val c = MaterialTheme.colorScheme
    return when (Math.floorMod(index, 4)) {
        0 -> c.primary
        1 -> c.tertiary
        2 -> JvStatus.Amber.intensify()
        else -> JvStatus.Violet.intensify()
    }
}

// ---- Colour intensity: +30% saturation on every colour used in the app (2.2) ----
const val JvColorBoost = 1.3f

fun Color.intensify(factor: Float = JvColorBoost): Color {
    val hsv = FloatArray(3)
    AColor.colorToHSV(toArgb(), hsv)
    hsv[1] = (hsv[1] * factor).coerceIn(0f, 1f)
    return Color(AColor.HSVToColor((alpha * 255f).toInt().coerceIn(0, 255), hsv))
}

fun ColorScheme.intensify(factor: Float = JvColorBoost): ColorScheme = copy(
    primary = primary.intensify(factor), onPrimary = onPrimary.intensify(factor),
    primaryContainer = primaryContainer.intensify(factor), onPrimaryContainer = onPrimaryContainer.intensify(factor),
    inversePrimary = inversePrimary.intensify(factor),
    secondary = secondary.intensify(factor), onSecondary = onSecondary.intensify(factor),
    secondaryContainer = secondaryContainer.intensify(factor), onSecondaryContainer = onSecondaryContainer.intensify(factor),
    tertiary = tertiary.intensify(factor), onTertiary = onTertiary.intensify(factor),
    tertiaryContainer = tertiaryContainer.intensify(factor), onTertiaryContainer = onTertiaryContainer.intensify(factor),
    background = background.intensify(factor), onBackground = onBackground.intensify(factor),
    surface = surface.intensify(factor), onSurface = onSurface.intensify(factor),
    surfaceVariant = surfaceVariant.intensify(factor), onSurfaceVariant = onSurfaceVariant.intensify(factor),
    surfaceTint = surfaceTint.intensify(factor),
    inverseSurface = inverseSurface.intensify(factor), inverseOnSurface = inverseOnSurface.intensify(factor),
    error = error.intensify(factor), onError = onError.intensify(factor),
    errorContainer = errorContainer.intensify(factor), onErrorContainer = onErrorContainer.intensify(factor),
    outline = outline.intensify(factor), outlineVariant = outlineVariant.intensify(factor),
    surfaceBright = surfaceBright.intensify(factor), surfaceDim = surfaceDim.intensify(factor),
    surfaceContainer = surfaceContainer.intensify(factor), surfaceContainerHigh = surfaceContainerHigh.intensify(factor),
    surfaceContainerHighest = surfaceContainerHighest.intensify(factor), surfaceContainerLow = surfaceContainerLow.intensify(factor),
    surfaceContainerLowest = surfaceContainerLowest.intensify(factor),
)
