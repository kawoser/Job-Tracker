package com.jobtracker.app

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext

/** A theme preset is just three key colours; the full Material3 scheme is derived from them. */
data class ThemePreset(val id: String, val name: String, val primary: Color, val secondary: Color, val tertiary: Color)

object Themes {
    val presets = listOf(
        ThemePreset("indigreen", "Indigreen", Color(0xFF0F766E), Color(0xFF4B5E66), Color(0xFF2F6FED)),
        ThemePreset("ocean", "Ocean", Color(0xFF1E63C6), Color(0xFF00838F), Color(0xFF5E4DB2)),
        ThemePreset("forest", "Forest", Color(0xFF2E7D32), Color(0xFF00796B), Color(0xFF8D6E00)),
        ThemePreset("sunset", "Sunset", Color(0xFFD84315), Color(0xFFC2185B), Color(0xFFB26A00)),
        ThemePreset("berry", "Berry", Color(0xFF8E24AA), Color(0xFFD81B60), Color(0xFF3949AB)),
        ThemePreset("graphite", "Graphite", Color(0xFF455A64), Color(0xFF6D4C41), Color(0xFF00695C))
    )

    fun byId(id: String): ThemePreset = presets.firstOrNull { it.id == id } ?: presets.first()

    val monetAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
}

private fun schemeFor(p: ThemePreset, dark: Boolean): ColorScheme {
    val white = Color.White
    val black = Color.Black
    return if (!dark) {
        val bg = lerp(p.primary, white, 0.97f)
        lightColorScheme(
            primary = lerp(p.primary, black, 0.08f),
            onPrimary = white,
            primaryContainer = lerp(p.primary, white, 0.82f),
            onPrimaryContainer = lerp(p.primary, black, 0.7f),
            secondary = lerp(p.secondary, black, 0.08f),
            onSecondary = white,
            secondaryContainer = lerp(p.secondary, white, 0.82f),
            onSecondaryContainer = lerp(p.secondary, black, 0.7f),
            tertiary = lerp(p.tertiary, black, 0.08f),
            onTertiary = white,
            tertiaryContainer = lerp(p.tertiary, white, 0.82f),
            onTertiaryContainer = lerp(p.tertiary, black, 0.7f),
            background = bg,
            onBackground = lerp(p.primary, black, 0.88f),
            surface = bg,
            onSurface = lerp(p.primary, black, 0.88f),
            surfaceVariant = lerp(lerp(p.primary, white, 0.9f), Color(0xFFE4E4E8), 0.55f),
            onSurfaceVariant = lerp(p.primary, black, 0.6f),
            surfaceContainerLowest = white,
            surfaceContainerLow = lerp(bg, white, 0.5f),
            surfaceContainer = lerp(bg, p.primary, 0.03f),
            surfaceContainerHigh = lerp(bg, p.primary, 0.06f),
            surfaceContainerHighest = lerp(bg, p.primary, 0.09f)
        )
    } else {
        val bg = lerp(p.primary, black, 0.93f)
        darkColorScheme(
            primary = lerp(p.primary, white, 0.55f),
            onPrimary = lerp(p.primary, black, 0.75f),
            primaryContainer = lerp(p.primary, black, 0.6f),
            onPrimaryContainer = lerp(p.primary, white, 0.8f),
            secondary = lerp(p.secondary, white, 0.55f),
            onSecondary = lerp(p.secondary, black, 0.75f),
            secondaryContainer = lerp(p.secondary, black, 0.6f),
            onSecondaryContainer = lerp(p.secondary, white, 0.8f),
            tertiary = lerp(p.tertiary, white, 0.55f),
            onTertiary = lerp(p.tertiary, black, 0.75f),
            tertiaryContainer = lerp(p.tertiary, black, 0.6f),
            onTertiaryContainer = lerp(p.tertiary, white, 0.8f),
            background = bg,
            onBackground = Color(0xFFE6E6EA),
            surface = bg,
            onSurface = Color(0xFFE6E6EA),
            surfaceVariant = lerp(Color(0xFF3A3A40), p.primary, 0.12f),
            onSurfaceVariant = Color(0xFFCACAD0),
            surfaceContainerLowest = lerp(bg, black, 0.3f),
            surfaceContainerLow = lerp(bg, white, 0.03f),
            surfaceContainer = lerp(bg, white, 0.06f),
            surfaceContainerHigh = lerp(bg, white, 0.1f),
            surfaceContainerHighest = lerp(bg, white, 0.14f)
        )
    }
}

@Composable
fun resolveDark(mode: String): Boolean = when (mode) {
    "dark" -> true
    "light" -> false
    else -> isSystemInDarkTheme()
}

/** Monet (Android 12+ dynamic colour) or one of the presets, in light or dark. */
@Composable
fun AppTheme(themeId: String, mode: String, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val dark = resolveDark(mode)
    val scheme = when {
        themeId == "indigreen" -> if (dark) JvDarkColors else JvLightColors
        themeId == "monet" && Themes.monetAvailable -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        else -> schemeFor(Themes.byId(themeId), dark)
    }
    // Job Vault shapes and Hind Siliguri typography apply to every theme
    MaterialTheme(colorScheme = scheme.intensify(), typography = JvTypography, shapes = JvShapes, content = content)
}

/** Saved theme choices. */
object Prefs {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("jobtracker_prefs", Context.MODE_PRIVATE)

    // 2.1: new key so everyone starts on the Job Vault theme once; the choice is saved as before afterwards
    fun themeId(ctx: Context): String =
        (sp(ctx).getString("theme_v21", null) ?: "indigreen").let { if (it == "jobvault") "indigreen" else it }

    fun setThemeId(ctx: Context, id: String) = sp(ctx).edit().putString("theme_v21", id).apply()

    fun mode(ctx: Context): String = sp(ctx).getString("mode", "system") ?: "system"

    fun setMode(ctx: Context, mode: String) = sp(ctx).edit().putString("mode", mode).apply()

    // 3.1: show the new feature preview & permissions onboarding once on fresh install or upgrade from 3.0
    fun onboardingDone(ctx: Context): Boolean = sp(ctx).getBoolean("onboarding_v31_done", false)

    fun setOnboardingDone(ctx: Context, done: Boolean) = sp(ctx).edit().putBoolean("onboarding_v31_done", done).apply()

    // 3.3: Smart updates (automatic update check at first app opening alongside Drive sync)
    fun smartUpdates(ctx: Context): Boolean = sp(ctx).getBoolean("smart_updates_enabled", true)

    fun setSmartUpdates(ctx: Context, enabled: Boolean) = sp(ctx).edit().putBoolean("smart_updates_enabled", enabled).apply()

    fun lastUpdateCheck(ctx: Context): Long = sp(ctx).getLong("update_last_check", 0L)

    fun setLastUpdateCheck(ctx: Context, millis: Long) = sp(ctx).edit().putLong("update_last_check", millis).apply()

    fun lastLatestTag(ctx: Context): String = sp(ctx).getString("update_latest_tag", "") ?: ""

    fun setLastLatestTag(ctx: Context, tag: String) = sp(ctx).edit().putString("update_latest_tag", tag).apply()
}

/**
 * Tiles rotate through primaryContainer, secondaryContainer, tertiaryContainer and surfaceVariant,
 * so neighbouring tiles always differ. Returns (container, content) colours.
 */
@Composable
fun tileColors(index: Int): Pair<Color, Color> {
    val c = MaterialTheme.colorScheme
    return when (Math.floorMod(index, 4)) {
        0 -> c.primaryContainer to c.onPrimaryContainer
        1 -> c.secondaryContainer to c.onSecondaryContainer
        2 -> c.tertiaryContainer to c.onTertiaryContainer
        else -> c.surfaceVariant to c.onSurfaceVariant
    }
}

/** Main and secondary text colours inside a tile (taken from the tile's own content colour). */
val tileText: Color
    @Composable get() = LocalContentColor.current

val tileSub: Color
    @Composable get() = LocalContentColor.current.copy(alpha = 0.72f)
