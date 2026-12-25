package com.jobtracker.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch

/** Crisp standalone vector icons so onboarding needs zero extra icon dependencies. */
private object ObIcons {
    private fun vec(name: String, path: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black))
            .build()

    val ArrowRight: ImageVector by lazy {
        vec("ObArrowRight", "M12,4l-1.41,1.41L16.17,11H4v2h12.17l-5.58,5.59L12,20l8,-8z")
    }
    val ArrowUp: ImageVector by lazy {
        vec("ObArrowUp", "M4,12l1.41,1.41L11,7.83V20h2V7.83l5.58,5.59L20,12l-8,-8 -8,8z")
    }
    val Check: ImageVector by lazy {
        vec("ObCheck", "M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z")
    }
    val Cloud: ImageVector by lazy {
        vec(
            "ObCloud",
            "M19.35,10.04C18.67,6.59 15.64,4 12,4 9.11,4 6.6,5.64 5.35,8.04 2.34,8.36 0,10.91 0,14c0,3.31 2.69,6 6,6h13c2.76,0 5,-2.24 5,-5 0,-2.64 -2.05,-4.78 -4.65,-4.96zM19,18H6c-2.21,0 -4,-1.79 -4,-4s1.79,-4 4,-4h0.71C7.37,7.69 9.48,6 12,6c3.04,0 5.5,2.46 5.5,5.5v0.5H19c1.66,0 3,1.34 3,3s-1.34,3 -3,3z"
        )
    }
    val Lock: ImageVector by lazy {
        vec(
            "ObLock",
            "M18,8h-1V6c0,-2.76 -2.24,-5 -5,-5S7,3.24 7,6v2H6c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V10c0,-1.1 -0.9,-2 -2,-2zM9,6c0,-1.66 1.34,-3 3,-3s3,1.34 3,3v2H9V6zm9,14H6V10h12v10zm-6,-3c1.1,0 2,-0.9 2,-2s-0.9,-2 -2,-2 -2,0.9 -2,2 0.9,2 2,2z"
        )
    }
    val Shield: ImageVector by lazy {
        vec(
            "ObShield",
            "M12,1L3,5v6c0,5.55 3.84,10.74 9,12 5.16,-1.26 9,-6.45 9,-12V5l-9,-4zm0,10.99h7c-0.53,4.12 -3.28,7.79 -7,8.94V12H5V6.3l7,-3.11v8.8z"
        )
    }
    val Bell: ImageVector by lazy {
        vec(
            "ObBell",
            "M12,22c1.1,0 2,-0.9 2,-2h-4c0,1.1 0.9,2 2,2zm6,-6v-5c0,-3.07 -1.63,-5.64 -4.5,-6.32V4c0,-0.83 -0.67,-1.5 -1.5,-1.5s-1.5,0.67 -1.5,1.5v0.68C7.64,5.36 6,7.92 6,11v5l-2,2v1h16v-1l-2,-2zm-2,1H8v-6c0,-2.48 1.51,-4.5 4,-4.5s4,2.02 4,4.5v6z"
        )
    }
    val Download: ImageVector by lazy {
        vec(
            "ObDownload",
            "M19,9h-4V3H9v6H5l7,7 7,-7zM5,18v2h14v-2H5z"
        )
    }
    val FileText: ImageVector by lazy {
        vec(
            "ObFileText",
            "M14,2H6c-1.1,0 -1.99,0.9 -1.99,2L4,20c0,1.1 0.89,2 1.99,2H18c1.1,0 2,-0.9 2,-2V8l-6,-6zm2,16H8v-2h8v2zm0,-4H8v-2h8v2zm-3,-5V3.5L18.5,9H13z"
        )
    }
    val Layers: ImageVector by lazy {
        vec(
            "ObLayers",
            "M11.99,18.54l-7.37,-5.73L3,14.07l9,7 9,-7 -1.63,-1.27 -7.38,5.74zM12,16l7.36,-5.73L21,9l-9,-7 -9,7 1.63,1.27L12,16z"
        )
    }
    val Person: ImageVector by lazy {
        vec(
            "ObPerson",
            "M12,12c2.21,0 4,-1.79 4,-4s-1.79,-4 -4,-4 -4,1.79 -4,4 1.79,4 4,4zm0,2c-2.67,0 -8,1.34 -8,4v2h16v-2c0,-2.66 -5.33,-4 -8,-4z"
        )
    }
    val Refresh: ImageVector by lazy {
        vec(
            "ObRefresh",
            "M17.65,6.35C16.2,4.9 14.21,4 12,4c-4.42,0 -7.99,3.58 -7.99,8s3.57,8 7.99,8c3.73,0 6.84,-2.55 7.73,-6h-2.08c-0.82,2.33 -3.04,4 -5.65,4 -3.31,0 -6,-2.69 -6,-6s2.69,-6 6,-6c1.66,0 3.14,0.69 4.22,1.78L13,11h7V4l-2.35,2.35z"
        )
    }
    val Wifi: ImageVector by lazy {
        vec(
            "ObWifi",
            "M1,9l2,2c4.97,-4.97 13.03,-4.97 18,0l2,-2C16.93,2.93 7.08,2.93 1,9zm8,8l3,3 3,-3c-1.65,-1.66 -4.34,-1.66 -6,0zm-4,-4l2,2c2.76,-2.76 7.24,-2.76 10,0l2,-2C15.14,9.14 8.87,9.14 5,13z"
        )
    }
    val Sync: ImageVector by lazy {
        vec(
            "ObSync",
            "M12,4V1L8,5l4,4V6c3.31,0 6,2.69 6,6 0,1.01 -0.25,1.97 -0.7,2.8l1.46,1.46C19.54,15.03 20,13.57 20,12c0,-4.42 -3.58,-8 -8,-8zm0,14c-3.31,0 -6,-2.69 -6,-6 0,-1.01 0.25,-1.97 0.7,-2.8L5.24,7.74C4.46,8.97 4,10.43 4,12c0,4.42 3.58,8 8,8v3l4,-4 -4,-4v3z"
        )
    }
    val Moon: ImageVector by lazy {
        vec(
            "ObMoon",
            "M12,3c-4.97,0 -9,4.03 -9,9s4.03,9 9,9 9,-4.03 9,-9c0,-0.46 -0.04,-0.92 -0.1,-1.36 -0.98,1.37 -2.58,2.26 -4.4,2.26 -2.98,0 -5.4,-2.42 -5.4,-5.4 0,-1.81 0.89,-3.42 2.26,-4.4 -0.44,-0.06 -0.9,-0.1 -1.36,-0.1z"
        )
    }
    val ChevronDown: ImageVector by lazy {
        vec("ObChevronDown", "M16.59,8.59L12,13.17 7.41,8.59 6,10l6,6 6,-6z")
    }
    val ChevronUp: ImageVector by lazy {
        vec("ObChevronUp", "M12,8l-6,6 1.41,1.41L12,10.83l4.59,4.58L18,14z")
    }
    val Message: ImageVector by lazy {
        vec(
            "ObMessage",
            "M20,2H4c-1.1,0 -2,0.9 -2,2v18l4,-4h14c1.1,0 2,-0.9 2,-2V4c0,-1.1 -0.9,-2 -2,-2zm0,14H5.17L4,17.17V4h16v12z"
        )
    }
}

private data class ObPalette(
    val bg: Color,
    val phoneSurface: Color,
    val cardSurface: Color,
    val cardBorder: Color,
    val pillSurface: Color,
    val ink: Color,
    val muted: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentGradientEnd: Color,
    val neutralChip: Color,
    val cameraDot: Color,
    val handleBar: Color,
    val shadowAlpha: Float,
    val isDark: Boolean
)

@Composable
private fun rememberObPalette(): ObPalette {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    return remember(dark, cs.primary, cs.tertiary) {
        if (!dark) {
            ObPalette(
                bg = Color(0xFFF3F7FE),
                phoneSurface = Color(0xFFFCFDFF),
                cardSurface = Color(0xFFFFFFFF),
                cardBorder = Color(0xFFE3EAF5),
                pillSurface = Color(0xFFFFFFFF),
                ink = Color(0xFF0A0F1A),
                muted = Color(0xFF5D6B82),
                accent = Color(0xFF2563EB),
                accentSoft = Color(0xFFE6EEFE),
                accentGradientEnd = Color(0xFF60A5FA),
                neutralChip = Color(0xFFEBF0F7),
                cameraDot = Color(0xFF0B0E14),
                handleBar = Color(0xFFC6CFD9),
                shadowAlpha = 0.10f,
                isDark = false
            )
        } else {
            ObPalette(
                bg = Color(0xFF0B111B),
                phoneSurface = Color(0xFF141D2B),
                cardSurface = Color(0xFF1A2536),
                cardBorder = Color(0xFF2A3950),
                pillSurface = Color(0xFF1E2B3E),
                ink = Color(0xFFF1F5FB),
                muted = Color(0xFF97A6BD),
                accent = Color(0xFF60A5FA),
                accentSoft = Color(0xFF1E3252),
                accentGradientEnd = Color(0xFF93C5FD),
                neutralChip = Color(0xFF243247),
                cameraDot = Color(0xFF06090F),
                handleBar = Color(0xFF3E4E66),
                shadowAlpha = 0.35f,
                isDark = true
            )
        }
    }
}

private data class AppPermissionInfo(
    val title: String,
    val detail: String,
    val manifestKey: String,
    val icon: ImageVector,
    val runtime: Boolean = false
)

private val DeclaredPermissions = listOf(
    AppPermissionInfo(
        title = "Notifications",
        detail = "Deadline reminders, downloads & Drive backup status",
        manifestKey = "POST_NOTIFICATIONS",
        icon = ObIcons.Bell,
        runtime = true
    ),
    AppPermissionInfo(
        title = "Internet & Network",
        detail = "Job Browser, Teletalk portals & cloud sync",
        manifestKey = "INTERNET · ACCESS_NETWORK_STATE",
        icon = ObIcons.Wifi
    ),
    AppPermissionInfo(
        title = "Google Account",
        detail = "Optional sign-in for private Drive backup & restore",
        manifestKey = "GET_ACCOUNTS",
        icon = ObIcons.Person
    ),
    AppPermissionInfo(
        title = "Run after Restart",
        detail = "Re-schedules saved job deadline alerts on reboot",
        manifestKey = "RECEIVE_BOOT_COMPLETED",
        icon = ObIcons.Refresh
    ),
    AppPermissionInfo(
        title = "Background Data Sync",
        detail = "Keeps file downloads & Drive backups running reliably",
        manifestKey = "FOREGROUND_SERVICE · DATA_SYNC",
        icon = ObIcons.Sync
    )
)

/**
 * First-launch preview & permissions onboarding modeled after a clean floating-card showcase:
 * 1) Built-in Job Browser
 * 2) Teletalk Auto-fill Info
 * 3) Tracker, Vault & Google Drive Sync
 * 4) Permission Notification Window ("You stay in charge")
 */
@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val ctx = LocalContext.current
    val p = rememberObPalette()
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 4 })

    var notifAlreadyGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var allowNotif by remember { mutableStateOf(true) }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifAlreadyGranted = granted
        onFinish()
    }

    val isLastPage = pagerState.currentPage == 3

    fun finishWithPermissions() {
        if (Build.VERSION.SDK_INT >= 33 && allowNotif && !notifAlreadyGranted) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onFinish()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = if (p.isDark) listOf(Color(0xFF0C1320), Color(0xFF0A0F18))
                    else listOf(Color(0xFFEEF4FD), Color(0xFFFAFCFF))
                )
            )
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
    ) {
        Column(Modifier.fillMaxSize()) {
            // ---- Top Bar: Skip / Maybe later pill ----
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = { onFinish() },
                    shape = CircleShape,
                    color = p.pillSurface,
                    shadowElevation = 4.dp,
                    border = androidx.compose.foundation.BorderStroke(0.5.dp, p.cardBorder.copy(alpha = 0.7f))
                ) {
                    Text(
                        text = if (isLastPage) "Maybe later" else "Skip",
                        color = p.ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp)
                    )
                }
            }

            // ---- Pager Pages ----
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) { page ->
                when (page) {
                    0 -> BrowserPreviewPage(p)
                    1 -> TeletalkAutofillPage(p)
                    2 -> TrackerVaultSyncPage(p)
                    else -> PermissionsWindowPage(
                        p = p,
                        allowNotif = allowNotif,
                        notifGranted = notifAlreadyGranted,
                        onToggleNotif = { allowNotif = it }
                    )
                }
            }

            // ---- Bottom Navigation Row: Pill dots + Next circle / Turn on notifications pill ----
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 22.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Page Indicator
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(4) { idx ->
                        val active = pagerState.currentPage == idx
                        val w by animateDpAsState(
                            targetValue = if (active) 28.dp else 8.dp,
                            animationSpec = tween(280, easing = FastOutSlowInEasing),
                            label = "dotWidth"
                        )
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(w)
                                .clip(CircleShape)
                                .background(
                                    if (active) Brush.horizontalGradient(listOf(p.accent, p.accentGradientEnd))
                                    else SolidColor(p.muted.copy(alpha = 0.4f))
                                )
                        )
                    }
                }

                // Right CTA Button
                if (isLastPage) {
                    val label = when {
                        Build.VERSION.SDK_INT >= 33 && allowNotif && !notifAlreadyGranted -> "Turn on notifications"
                        else -> "Get started"
                    }
                    Surface(
                        onClick = { finishWithPermissions() },
                        shape = CircleShape,
                        color = p.pillSurface,
                        shadowElevation = 8.dp,
                        border = androidx.compose.foundation.BorderStroke(0.5.dp, p.cardBorder)
                    ) {
                        Text(
                            text = label,
                            color = p.ink,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp)
                        )
                    }
                } else {
                    Surface(
                        onClick = {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        },
                        shape = CircleShape,
                        color = p.pillSurface,
                        shadowElevation = 8.dp,
                        border = androidx.compose.foundation.BorderStroke(0.5.dp, p.cardBorder),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = ObIcons.ArrowRight,
                                contentDescription = "Next",
                                tint = p.ink,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Reusable Phone Frame & Floating Card Helpers (matches the airy staggered screenshot language)
// ---------------------------------------------------------------------------------------------

@Composable
private fun rememberFloatOffset(phaseMillis: Int = 0, amplitude: Float = 4f): Float {
    val inf = rememberInfiniteTransition(label = "float")
    val value by inf.animateFloat(
        initialValue = -amplitude,
        targetValue = amplitude,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800 + phaseMillis, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "floatY"
    )
    return value
}

@Composable
private fun PhoneMockup(
    p: ObPalette,
    modifier: Modifier = Modifier,
    height: Dp = 350.dp,
    header: @Composable BoxScope.() -> Unit = {},
    footer: @Composable BoxScope.() -> Unit = {},
    cards: @Composable BoxScope.() -> Unit
) {
    val phoneW = (height * 0.62f).coerceIn(185.dp, 248.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height + 16.dp),
        contentAlignment = Alignment.Center
    ) {
        // Phone silhouette body
        Box(
            modifier = Modifier
                .width(phoneW)
                .height(height)
                .shadow(
                    elevation = 24.dp,
                    shape = RoundedCornerShape(36.dp),
                    ambientColor = Color.Black.copy(alpha = p.shadowAlpha),
                    spotColor = Color.Black.copy(alpha = p.shadowAlpha * 1.4f)
                )
                .clip(RoundedCornerShape(36.dp))
                .background(p.phoneSurface)
                .border(1.dp, p.cardBorder.copy(alpha = 0.65f), RoundedCornerShape(36.dp))
        ) {
            // Top punch-hole camera
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(p.cameraDot)
            )
            header()
            footer()
            // Bottom home indicator bar
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
                    .width(72.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(p.handleBar)
            )
        }

        // Overlapping floating cards sit above the phone silhouette so they spill past its edges
        Box(
            modifier = Modifier
                .width(phoneW + 84.dp)
                .height(height),
            contentAlignment = Alignment.Center
        ) {
            cards()
        }
    }
}

@Composable
private fun FloatingCard(
    p: ObPalette,
    modifier: Modifier = Modifier,
    rotation: Float = 0f,
    radius: Dp = 20.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .graphicsLayer { rotationZ = rotation }
            .shadow(
                elevation = 14.dp,
                shape = RoundedCornerShape(radius),
                ambientColor = Color.Black.copy(alpha = p.shadowAlpha),
                spotColor = Color.Black.copy(alpha = p.shadowAlpha * 1.3f)
            )
            .clip(RoundedCornerShape(radius))
            .background(p.cardSurface)
            .border(0.8.dp, p.cardBorder.copy(alpha = 0.8f), RoundedCornerShape(radius))
            .padding(contentPadding),
        content = content
    )
}

@Composable
private fun MiniBadge(
    p: ObPalette,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .shadow(8.dp, CircleShape, spotColor = Color.Black.copy(alpha = p.shadowAlpha * 1.2f))
            .clip(CircleShape)
            .background(p.cardSurface)
            .border(0.6.dp, p.cardBorder, CircleShape),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/** Mini brand icon matching ic_launcher_foreground.xml / ic_launcher_background.xml. */
@Composable
private fun JobTrackerBadge(modifier: Modifier = Modifier, size: Dp = 36.dp) {
    Box(
        modifier = modifier
            .size(size)
            .shadow(6.dp, RoundedCornerShape(10.dp), spotColor = Color(0xFF4527A0).copy(alpha = 0.35f))
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF0D1457), Color(0xFF4527A0), Color(0xFF00796B))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.72f)) {
            val w = this.size.width
            val h = this.size.height
            // Handle
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(w * 0.34f, h * 0.14f),
                size = Size(w * 0.32f, h * 0.24f),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                style = Stroke(width = w * 0.09f)
            )
            // Body
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(w * 0.10f, h * 0.32f),
                size = Size(w * 0.80f, h * 0.54f),
                cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
            )
            // Divider
            drawLine(
                color = Color(0xFF4527A0),
                start = Offset(w * 0.10f, h * 0.57f),
                end = Offset(w * 0.90f, h * 0.57f),
                strokeWidth = w * 0.055f
            )
            // Clasp
            drawRect(
                color = Color(0xFFFFB300),
                topLeft = Offset(w * 0.41f, h * 0.49f),
                size = Size(w * 0.18f, h * 0.16f)
            )
            // Check badge
            val cx = w * 0.80f
            val cy = h * 0.76f
            val r = w * 0.18f
            drawCircle(color = Color.White, radius = r + w * 0.03f, center = Offset(cx, cy))
            drawCircle(color = Color(0xFF00C853), radius = r, center = Offset(cx, cy))
            val check = Path().apply {
                moveTo(cx - r * 0.45f, cy + r * 0.02f)
                lineTo(cx - r * 0.10f, cy + r * 0.38f)
                lineTo(cx + r * 0.48f, cy - r * 0.32f)
            }
            drawPath(
                path = check,
                color = Color.White,
                style = Stroke(width = w * 0.055f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
private fun FeatureCaption(p: ObPalette, title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            color = p.ink,
            fontSize = 31.sp,
            lineHeight = 36.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.5).sp
        )
        Text(
            text = subtitle,
            color = p.muted,
            fontSize = 15.sp,
            lineHeight = 22.sp
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Page 1 — Highlight: In-App Job Browser
// ---------------------------------------------------------------------------------------------

@Composable
private fun BrowserPreviewPage(p: ObPalette) {
    val float1 = rememberFloatOffset(0, 3.5f)
    val float2 = rememberFloatOffset(450, 4f)
    val float3 = rememberFloatOffset(900, 3f)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val phoneH = (maxHeight * 0.68f).coerceIn(270.dp, 385.dp)
        Column(
            modifier = Modifier.fillMaxSize().padding(bottom = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(Modifier.height(4.dp))
            PhoneMockup(
                p = p,
                height = phoneH,
                footer = {
                    // Mini address bar at bottom of phone mockup
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp, vertical = 26.dp)
                            .fillMaxWidth()
                            .height(40.dp)
                            .clip(CircleShape)
                            .background(p.cardSurface)
                            .border(0.8.dp, p.cardBorder, CircleShape)
                            .padding(start = 14.dp, end = 6.dp)
                    ) {
                        Text(
                            "Search or enter URL",
                            color = p.muted.copy(alpha = 0.75f),
                            fontSize = 11.sp,
                            modifier = Modifier.align(Alignment.CenterStart)
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(p.neutralChip),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(ObIcons.ArrowUp, null, tint = p.muted, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            ) {
                // Card 1: Teletalk URL bar card + floating app badge
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 48.dp)
                        .offset(x = 8.dp, y = float1.dp)
                ) {
                    FloatingCard(p, rotation = 2f, radius = 24.dp, contentPadding = PaddingValues(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "alljobs.teletalk.com.bd",
                                color = p.ink,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(p.accent),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(ObIcons.ArrowUp, null, tint = Color.White, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                    JobTrackerBadge(
                        size = 34.dp,
                        modifier = Modifier.align(Alignment.BottomStart).offset(x = (-18).dp, y = 12.dp)
                    )
                }

                // Card 2: Multi-tab & Desktop mode card + bolt badge
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset(x = (-16).dp, y = (-12 + float2).dp)
                ) {
                    FloatingCard(p, rotation = -1.8f, radius = 22.dp) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(34.dp).clip(CircleShape).background(p.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(ObIcons.Layers, null, tint = p.accent, modifier = Modifier.size(18.dp))
                            }
                            Column {
                                Text(
                                    "Built-in Job Browser",
                                    color = p.ink,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Up to 10 tabs · Desktop mode",
                                    color = p.muted,
                                    fontSize = 10.5.sp
                                )
                            }
                        }
                    }
                    MiniBadge(
                        p = p,
                        modifier = Modifier.size(34.dp).align(Alignment.BottomEnd).offset(x = 12.dp, y = 10.dp)
                    ) {
                        Icon(JvIcons.Bolt, null, tint = p.accent, modifier = Modifier.size(18.dp))
                    }
                }

                // Card 3: PDF download card + pill badge
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 84.dp)
                        .offset(x = 12.dp, y = float3.dp)
                ) {
                    FloatingCard(p, rotation = 1.2f, radius = 18.dp) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(34.dp).clip(CircleShape).background(p.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(ObIcons.Download, null, tint = p.accent, modifier = Modifier.size(17.dp))
                            }
                            Column {
                                Text(
                                    "AdmitCard_2026.pdf",
                                    color = p.ink,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Saved to Downloads · One-tap open",
                                    color = p.muted,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 10.dp, y = (-10).dp)
                            .shadow(6.dp, CircleShape, spotColor = Color.Black.copy(alpha = p.shadowAlpha))
                            .clip(CircleShape)
                            .background(p.cardSurface)
                            .border(0.6.dp, p.cardBorder, CircleShape)
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("PDF", color = p.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("10", color = p.muted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            FeatureCaption(
                p = p,
                title = "Browse & save jobs",
                subtitle = "Built-in Chromium browser with 10 tabs, Desktop site mode, bookmarks, PDF downloads, and one-tap job saving."
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Page 2 — Highlight: Teletalk Auto-fill Info
// ---------------------------------------------------------------------------------------------

@Composable
private fun TeletalkAutofillPage(p: ObPalette) {
    val float1 = rememberFloatOffset(200, 3.5f)
    val float2 = rememberFloatOffset(650, 4f)
    val float3 = rememberFloatOffset(1100, 3f)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val phoneH = (maxHeight * 0.68f).coerceIn(270.dp, 385.dp)
        Column(
            modifier = Modifier.fillMaxSize().padding(bottom = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(Modifier.height(4.dp))
            PhoneMockup(
                p = p,
                height = phoneH,
                footer = {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 20.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            "> Teletalk form detected",
                            color = p.muted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            "$ auto-fill --active",
                            color = p.accent,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            ) {
                // Card 1: Teletalk Auto-fill engine card
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 44.dp)
                        .offset(x = 8.dp, y = float1.dp)
                ) {
                    FloatingCard(p, rotation = 1.6f, radius = 20.dp) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(p.accent, Color(0xFF0F766E)))),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(JvIcons.Bolt, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                            Column {
                                Text(
                                    "Teletalk Auto-fill",
                                    color = p.ink,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Instant form & photo mapping",
                                    color = p.muted,
                                    fontSize = 10.5.sp
                                )
                            }
                        }
                    }
                    MiniBadge(
                        p = p,
                        modifier = Modifier.size(32.dp).align(Alignment.BottomEnd).offset(x = 12.dp, y = 12.dp)
                    ) {
                        Icon(ObIcons.Check, null, tint = Color(0xFF16A34A), modifier = Modifier.size(16.dp))
                    }
                }

                // Card 2: Applicant Profiles card with thin progress bar + lock badge
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset(x = (-16).dp, y = (-12 + float2).dp)
                ) {
                    FloatingCard(p, rotation = -1.6f, radius = 20.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier.size(34.dp).clip(CircleShape).background(p.accentSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(ObIcons.Person, null, tint = p.accent, modifier = Modifier.size(18.dp))
                                }
                                Column {
                                    Text(
                                        "Applicant Profiles",
                                        color = p.ink,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "Multiple profiles · JSON backup",
                                        color = p.muted,
                                        fontSize = 10.5.sp
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .width(178.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(p.neutralChip)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.72f)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(p.accent)
                                )
                            }
                        }
                    }
                    MiniBadge(
                        p = p,
                        modifier = Modifier.size(34.dp).align(Alignment.BottomEnd).offset(x = 12.dp, y = 10.dp)
                    ) {
                        Icon(ObIcons.Lock, null, tint = p.accent, modifier = Modifier.size(16.dp))
                    }
                }

                // Card 3: Fields filled & fee status card + Ready pill
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 86.dp)
                        .offset(x = 14.dp, y = float3.dp)
                ) {
                    FloatingCard(p, rotation = 0.8f, radius = 18.dp) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(34.dp).clip(CircleShape).background(p.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(ObIcons.Check, null, tint = p.accent, modifier = Modifier.size(18.dp))
                            }
                            Column {
                                Text(
                                    "24 fields filled",
                                    color = p.ink,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Track User ID & fee SMS status",
                                    color = p.muted,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 10.dp, y = (-10).dp)
                            .shadow(6.dp, CircleShape, spotColor = Color.Black.copy(alpha = p.shadowAlpha))
                            .clip(CircleShape)
                            .background(p.cardSurface)
                            .border(0.6.dp, p.cardBorder, CircleShape)
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(ObIcons.Check, null, tint = p.accent, modifier = Modifier.size(11.dp))
                            Text("Ready", color = p.ink, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            FeatureCaption(
                p = p,
                title = "Teletalk Auto-fill\nmade effortless",
                subtitle = "One-tap smart fill with saved profiles, photo & signature, JSON import/export, and fee status tracking."
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Page 3 — Highlight: Vault, Deadlines & Cloud Sync
// ---------------------------------------------------------------------------------------------

@Composable
private fun TrackerVaultSyncPage(p: ObPalette) {
    val float1 = rememberFloatOffset(150, 3.5f)
    val float2 = rememberFloatOffset(550, 4f)
    val float3 = rememberFloatOffset(950, 3f)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val phoneH = (maxHeight * 0.68f).coerceIn(270.dp, 385.dp)
        Column(
            modifier = Modifier.fillMaxSize().padding(bottom = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(Modifier.height(4.dp))
            PhoneMockup(
                p = p,
                height = phoneH,
                footer = {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 20.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            "> Syncing to Drive",
                            color = p.muted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            "✓ Reminders armed",
                            color = p.accent,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            ) {
                // Card 1: Google Drive Sync
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 46.dp)
                        .offset(x = 8.dp, y = float1.dp)
                ) {
                    FloatingCard(p, rotation = 1.8f, radius = 20.dp) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(34.dp).clip(CircleShape).background(p.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(ObIcons.Cloud, null, tint = p.accent, modifier = Modifier.size(18.dp))
                            }
                            Column {
                                Text(
                                    "Google Drive Sync",
                                    color = p.ink,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Private automatic cloud backup",
                                    color = p.muted,
                                    fontSize = 10.5.sp
                                )
                            }
                        }
                    }
                    MiniBadge(
                        p = p,
                        modifier = Modifier.size(32.dp).align(Alignment.BottomEnd).offset(x = 12.dp, y = 12.dp)
                    ) {
                        Icon(ObIcons.Moon, null, tint = p.accent, modifier = Modifier.size(15.dp))
                    }
                }

                // Card 2: Personal Vault
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset(x = (-14).dp, y = (-12 + float2).dp)
                ) {
                    FloatingCard(p, rotation = -1.6f, radius = 20.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier.size(34.dp).clip(CircleShape).background(p.accentSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(ObIcons.FileText, null, tint = p.accent, modifier = Modifier.size(17.dp))
                                }
                                Column {
                                    Text(
                                        "Personal Vault",
                                        color = p.ink,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "Certificates, admit & drag-sort",
                                        color = p.muted,
                                        fontSize = 10.5.sp
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .width(178.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(p.neutralChip)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.62f)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(p.accent)
                                )
                            }
                        }
                    }
                    MiniBadge(
                        p = p,
                        modifier = Modifier.size(34.dp).align(Alignment.BottomEnd).offset(x = 12.dp, y = 10.dp)
                    ) {
                        Icon(ObIcons.Lock, null, tint = p.accent, modifier = Modifier.size(16.dp))
                    }
                }

                // Card 3: Deadline alert countdown
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 86.dp)
                        .offset(x = 12.dp, y = float3.dp)
                ) {
                    FloatingCard(p, rotation = 0.8f, radius = 18.dp) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(34.dp).clip(CircleShape).background(p.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(ObIcons.Bell, null, tint = p.accent, modifier = Modifier.size(17.dp))
                            }
                            Column {
                                Text(
                                    "3 days left · Alert set",
                                    color = p.ink,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Exam marks & Monet themes",
                                    color = p.muted,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 10.dp, y = (-10).dp)
                            .shadow(6.dp, CircleShape, spotColor = Color.Black.copy(alpha = p.shadowAlpha))
                            .clip(CircleShape)
                            .background(p.cardSurface)
                            .border(0.6.dp, p.cardBorder, CircleShape)
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(ObIcons.Check, null, tint = p.accent, modifier = Modifier.size(11.dp))
                            Text("Synced", color = p.ink, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            FeatureCaption(
                p = p,
                title = "Vault, alerts & cloud",
                subtitle = "Organize job documents, exam marks, deadline countdowns, and private Google Drive backups with custom themes."
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Page 4 — Permissions Window ("You stay in charge", modeled directly on Screenshot 3)
// ---------------------------------------------------------------------------------------------

@Composable
private fun PermissionsWindowPage(
    p: ObPalette,
    allowNotif: Boolean,
    notifGranted: Boolean,
    onToggleNotif: (Boolean) -> Unit
) {
    val float1 = rememberFloatOffset(100, 2.8f)
    val float2 = rememberFloatOffset(500, 3.2f)
    val float3 = rememberFloatOffset(850, 2.6f)
    var showDetails by remember { mutableStateOf(true) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < 650.dp
        val phoneH = if (compact) 235.dp else (maxHeight * 0.44f).coerceIn(250.dp, 318.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // ---- Lock-screen Phone Mockup matching Screenshot 3 ----
            PhoneMockup(
                p = p,
                height = phoneH,
                header = {
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(ObIcons.Lock, null, tint = p.muted, modifier = Modifier.size(12.dp))
                        Text(
                            "9:41",
                            color = p.ink,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp
                        )
                    }
                }
            ) {
                // Notification Card 1
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = (phoneH * 0.27f))
                        .offset(x = 12.dp, y = float1.dp)
                ) {
                    FloatingCard(p, rotation = 1.6f, radius = 16.dp, contentPadding = PaddingValues(horizontal = 11.dp, vertical = 8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            JobTrackerBadge(size = 26.dp)
                            Column {
                                Text("Job Tracker · 2m", color = p.ink, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                Text("Deadline reminder: 3 days left", color = p.muted, fontSize = 9.5.sp)
                            }
                        }
                    }
                    MiniBadge(
                        p = p,
                        modifier = Modifier.size(26.dp).align(Alignment.BottomEnd).offset(x = 10.dp, y = 8.dp)
                    ) {
                        Icon(ObIcons.Sync, null, tint = p.accent, modifier = Modifier.size(13.dp))
                    }
                }

                // Notification Card 2
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset(x = (-14).dp, y = (12 + float2).dp)
                ) {
                    FloatingCard(p, rotation = -1.4f, radius = 16.dp, contentPadding = PaddingValues(horizontal = 11.dp, vertical = 8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            JobTrackerBadge(size = 26.dp)
                            Column {
                                Text("Job Tracker · now", color = p.ink, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                Text("AdmitCard.pdf download done", color = p.muted, fontSize = 9.5.sp)
                            }
                        }
                    }
                    MiniBadge(
                        p = p,
                        modifier = Modifier.size(26.dp).align(Alignment.BottomEnd).offset(x = 10.dp, y = 8.dp)
                    ) {
                        Icon(ObIcons.Message, null, tint = p.accent, modifier = Modifier.size(13.dp))
                    }
                }

                // Permission Prompt Card 3 ("Deny" / "Allow", exact echo of Screenshot 3!)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 18.dp)
                        .offset(x = 8.dp, y = float3.dp)
                ) {
                    FloatingCard(
                        p = p,
                        rotation = 1f,
                        radius = 16.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Column(
                            modifier = Modifier.width(172.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Column {
                                Text("Allow notifications?", color = p.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "Alerts, downloads & sync",
                                    color = p.muted,
                                    fontSize = 9.5.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(24.dp)
                                        .clip(CircleShape)
                                        .background(p.neutralChip),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Deny", color = p.ink, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(24.dp)
                                        .clip(CircleShape)
                                        .background(p.accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Allow", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    MiniBadge(
                        p = p,
                        modifier = Modifier.size(28.dp).align(Alignment.TopEnd).offset(x = 10.dp, y = (-10).dp)
                    ) {
                        Icon(ObIcons.Shield, null, tint = p.accent, modifier = Modifier.size(14.dp))
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // ---- Headline & Subtitle ----
            FeatureCaption(
                p = p,
                title = "You stay in charge",
                subtitle = "Review every permission Job Tracker uses before you begin."
            )

            Spacer(Modifier.height(12.dp))

            // ---- Bordered Notification Toggle + All Permissions Info Card (exact Screenshot 3 pattern) ----
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(p.cardSurface.copy(alpha = if (p.isDark) 0.9f else 0.72f))
                    .border(1.dp, p.cardBorder, RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Main notification toggle row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = "Allow app notifications",
                                color = p.ink,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Get deadline reminders, download progress, and Drive backup alerts. You can change this anytime in Settings.",
                                color = p.muted,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp
                            )
                        }
                        Switch(
                            checked = allowNotif || notifGranted,
                            enabled = !notifGranted,
                            onCheckedChange = onToggleNotif,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = p.accent,
                                uncheckedThumbColor = p.muted,
                                uncheckedTrackColor = p.neutralChip
                            )
                        )
                    }

                    HorizontalDivider(color = p.cardBorder.copy(alpha = 0.85f))

                    // Header row for all declared permissions
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { showDetails = !showDetails }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(ObIcons.Shield, null, tint = p.accent, modifier = Modifier.size(16.dp))
                            Text(
                                "Necessary permissions (${DeclaredPermissions.size})",
                                color = p.ink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Icon(
                            if (showDetails) ObIcons.ChevronUp else ObIcons.ChevronDown,
                            contentDescription = "Toggle permissions list",
                            tint = p.muted,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = showDetails,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DeclaredPermissions.forEach { perm ->
                                val statusText = when {
                                    perm.runtime && notifGranted -> "Granted"
                                    perm.runtime && Build.VERSION.SDK_INT >= 33 -> "Ask now"
                                    perm.runtime -> "Allowed"
                                    else -> "Auto"
                                }
                                val statusColor by animateColorAsState(
                                    targetValue = when (statusText) {
                                        "Granted", "Allowed" -> Color(0xFF16A34A)
                                        "Ask now" -> p.accent
                                        else -> p.muted
                                    },
                                    label = "permStatus"
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(if (perm.runtime) p.accentSoft else p.neutralChip),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            perm.icon,
                                            contentDescription = null,
                                            tint = if (perm.runtime) p.accent else p.muted,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            perm.title,
                                            color = p.ink,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            perm.detail,
                                            color = p.muted,
                                            fontSize = 10.5.sp,
                                            lineHeight = 13.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(statusColor.copy(alpha = 0.12f))
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            statusText,
                                            color = statusColor,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
