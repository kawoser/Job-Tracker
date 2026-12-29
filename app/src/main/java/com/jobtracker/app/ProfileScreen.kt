package com.jobtracker.app

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.api.services.drive.DriveScopes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun Avatar(bitmap: Bitmap?, size: Dp, onEdit: () -> Unit) {
    Box(Modifier.size(size)) {
        Box(
            Modifier.fillMaxSize()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f))
                .border(3.dp, MaterialTheme.colorScheme.onPrimary, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Profile photo",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(size / 2))
            }
        }
        Box(
            Modifier.align(Alignment.BottomEnd).size(32.dp)
                .clip(CircleShape).background(MaterialTheme.colorScheme.onPrimary).clickable(onClick = onEdit),
            contentAlignment = Alignment.Center
        ) {
            Icon(PhIcons.Pencil, contentDescription = "Change photo", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
    }
}

private fun profileSubDepth(sub: String?): Int = when (sub) {
    "history" -> 2
    "updates" -> 1
    else -> 0
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfilePage(
    themeId: String,
    mode: String,
    onTheme: (String) -> Unit,
    onMode: (String) -> Unit,
    onShowOnboarding: () -> Unit = {},
    subPage: String? = null,
    onSubPage: (String?) -> Unit = {}
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val versionName = remember { Updater.currentVersionName(ctx) }
    val versionCode = remember { Updater.currentVersionCode(ctx) }
    val updateState by Updater.flow.collectAsState()
    var smartUpdates by remember { mutableStateOf(Prefs.smartUpdates(ctx)) }
    var showThemesSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { Updater.hydrateCache(ctx) }

    var account by remember { mutableStateOf<GoogleSignInAccount?>(GoogleSignIn.getLastSignedInAccount(ctx)) }
    var status by remember { mutableStateOf("") }
    val sync by SyncState.flow.collectAsState()
    val busy = sync.active
    var customPhoto by remember { mutableStateOf(Store.decodeFile(Store.photoFile(ctx))) }
    var googlePhoto by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(account?.photoUrl) {
        val url = account?.photoUrl?.toString()
        googlePhoto = if (url == null) null else withContext(Dispatchers.IO) { Store.fetchGooglePhoto(url) }
    }

    // A finished restore may have replaced the profile photo.
    LaunchedEffect(sync.token) {
        if (sync.phase == Phase.Done && sync.mode == "restore") customPhoto = Store.decodeFile(Store.photoFile(ctx))
    }

    val gso = remember {
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestProfile()
            .requestScopes(Scope(DriveScopes.DRIVE_APPDATA), Scope(DriveScopes.DRIVE_FILE))
            .build()
    }
    val client = remember { GoogleSignIn.getClient(ctx, gso) }

    // Accounts signed in with an older version lack the new private-storage permission: ask to sign in again.
    LaunchedEffect(Unit) {
        val a = account
        if (a != null && !GoogleSignIn.hasPermissions(a, Scope(DriveScopes.DRIVE_APPDATA))) {
            client.signOut()
            account = null
            status = "Please sign in again to enable private Google Drive storage"
        }
    }

    val signInLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        try {
            account = GoogleSignIn.getSignedInAccountFromIntent(res.data).getResult(ApiException::class.java)
            status = "Signed in successfully"
        } catch (e: ApiException) {
            status = if (e.statusCode == 10)
                "Sign-in failed (code 10): the OAuth client / SHA-1 in Google Cloud doesn't match this app."
            else "Sign-in failed (code ${e.statusCode})"
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            if (Store.saveProfilePhoto(ctx, it)) customPhoto = Store.decodeFile(Store.photoFile(ctx))
            else Toast.makeText(ctx, "Could not use this photo", Toast.LENGTH_SHORT).show()
        }
    }

    // Finished-run toast: shows only for a run that ends while this page is open, then hides itself.
    val staleToken = remember { if (sync.phase == Phase.Done || sync.phase == Phase.Failed) sync.token else -1L }
    var toastVisible by remember { mutableStateOf(sync.active) }
    LaunchedEffect(sync.phase, sync.token) {
        val finished = sync.phase == Phase.Done || sync.phase == Phase.Failed
        if (sync.active) {
            toastVisible = true
        } else if (finished && sync.token != staleToken) {
            toastVisible = true
            delay(2800)
            toastVisible = false
        }
    }

    AnimatedContent(
        targetState = subPage,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            if (profileSubDepth(targetState) == profileSubDepth(initialState)) fadeTransition()
            else pageTransition(profileSubDepth(targetState) > profileSubDepth(initialState))
        },
        label = "profileSub"
    ) { sub ->
        when (sub) {
            "updates" -> UpdatesSubPage(
                versionName = versionName,
                versionCode = versionCode,
                state = updateState,
                smartUpdates = smartUpdates,
                onToggleSmart = { enabled ->
                    smartUpdates = enabled
                    Prefs.setSmartUpdates(ctx, enabled)
                },
                onCheckNow = {
                    scope.launch {
                        Updater.checkForUpdates(ctx, fromSmartLaunch = false)
                        val latest = Updater.flow.value
                        if (!latest.error && !latest.hasUpdate && latest.latest != null) {
                            Toast.makeText(ctx, "You're already on the latest version (v$versionName)", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onOpenHistory = { onSubPage("history") }
            )

            "history" -> UpdateHistorySubPage(
                versionName = versionName,
                versionCode = versionCode,
                state = updateState
            )

            else -> {
                val activeThemeName = remember(themeId) {
                    if (themeId == "monet") "Monet" else Themes.byId(themeId).name
                }
                val modeLabel = when (mode) {
                    "light" -> "Light"
                    "dark" -> "Dark"
                    else -> "System"
                }
                val previewColors = if (themeId == "monet" && Themes.monetAvailable) {
                    val dyn = if (resolveDark(mode)) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
                    dyn.primary.intensify() to dyn.tertiary.intensify()
                } else {
                    val p = Themes.byId(themeId)
                    p.primary.intensify() to p.secondary.intensify()
                }

                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val minH = maxHeight
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = minH).padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            // ---- Gradient banner card ----
                            Box(
                                Modifier.fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(listOf(cs.primary, cs.tertiary)),
                                        RoundedCornerShape(24.dp)
                                    )
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Avatar(bitmap = customPhoto ?: googlePhoto, size = 104.dp, onEdit = { photoPicker.launch("image/*") })
                                    Spacer(Modifier.height(14.dp))
                                    Text(
                                        account?.displayName ?: "Guest",
                                        color = cs.onPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                                    )
                                    Text(
                                        account?.email ?: "Sign in to back up your data",
                                        color = cs.onPrimary.copy(alpha = 0.8f), fontSize = 14.sp, textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        Column(Modifier.fillMaxWidth().padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // ---- Tappable "Themes" tile opening the theme choice list ----
                            GBox(0, Modifier.fillMaxWidth(), 18.dp, onClick = { showThemesSheet = true }) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        Modifier.size(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(jvTint(0).copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(PhIcons.Palette, contentDescription = null, tint = jvTint(0), modifier = Modifier.size(22.dp))
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("Themes", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = tileText)
                                        Text("$activeThemeName · $modeLabel", fontSize = 12.sp, color = tileSub)
                                    }
                                    Box(
                                        Modifier.size(26.dp)
                                            .clip(CircleShape)
                                            .background(previewColors.first)
                                            .border(1.5.dp, cs.onSurface.copy(alpha = 0.18f), CircleShape)
                                    ) {
                                        Box(
                                            Modifier.align(Alignment.BottomEnd)
                                                .size(11.dp)
                                                .clip(CircleShape)
                                                .background(previewColors.second)
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Icon(PhIcons.CaretRight, contentDescription = null, tint = tileSub, modifier = Modifier.size(16.dp))
                                }
                            }

                            // ---- Tappable "Updates" tile ----
                            GBox(2, Modifier.fillMaxWidth(), 18.dp, onClick = { onSubPage("updates") }) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        Modifier.size(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(jvTint(2).copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(PhIcons.ArrowsClockwise, contentDescription = null, tint = jvTint(2), modifier = Modifier.size(22.dp))
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("Updates", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = tileText)
                                            if (updateState.hasUpdate && updateState.latest != null) {
                                                Box(
                                                    Modifier.clip(RoundedCornerShape(6.dp))
                                                        .background(cs.primary)
                                                        .padding(horizontal = 6.dp, vertical = 1.dp)
                                                ) {
                                                    Text(
                                                        "NEW",
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = cs.onPrimary,
                                                        letterSpacing = 0.6.sp
                                                    )
                                                }
                                            }
                                        }
                                        val updateSubtitle = when {
                                            updateState.checking -> "Checking for updates…"
                                            updateState.hasUpdate && updateState.latest != null ->
                                                "Update ${updateState.latest!!.tag} available"
                                            else -> "Version v$versionName" + if (smartUpdates) " · Smart updates on" else ""
                                        }
                                        Text(updateSubtitle, fontSize = 12.sp, color = tileSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Icon(PhIcons.CaretRight, contentDescription = null, tint = tileSub, modifier = Modifier.size(16.dp))
                                }
                            }

                            // ---- "Backup complete" toast + done animation, above the card ----
                            SyncDoneToast(sync, toastVisible, Modifier.fillMaxWidth())

                            // ---- Backup & Restore card (bottom) ----
                            GBox(1, Modifier.fillMaxWidth()) {
                                Column(
                                    Modifier.fillMaxWidth().padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text("BACKUP & RESTORE", fontWeight = FontWeight.Bold, fontSize = 14.sp)

                                    if (account == null) {
                                        JvButton(onClick = { signInLauncher.launch(client.signInIntent) }, modifier = Modifier.fillMaxWidth()) {
                                            Text("Sign in with Google")
                                        }
                                    } else {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            JvButton(
                                                enabled = !busy, modifier = Modifier.weight(1f),
                                                onClick = { status = ""; SyncService.start(ctx, "backup") }
                                            ) { Text("Backup Data", maxLines = 1) }

                                            JvOutlinedButton(
                                                enabled = !busy, modifier = Modifier.weight(1f),
                                                onClick = { status = ""; SyncService.start(ctx, "restore") }
                                            ) { Text("Restore Data", maxLines = 1) }
                                        }

                                        SignOutButton(enabled = !busy) {
                                            client.signOut().addOnCompleteListener {
                                                account = null
                                                googlePhoto = null
                                                status = "Signed out"
                                            }
                                        }
                                    }

                                    if (status.isNotEmpty()) Text(status, fontSize = 13.sp, textAlign = TextAlign.Center)
                                }
                            }

                            // ---- Replay preview & permissions + credit ----
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Preview & Permissions · v$versionName",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(onClick = onShowOnboarding)
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                                Text(
                                    "Developed by\nKawoser Mahamud Shuvo",
                                    fontSize = 9.sp, lineHeight = 11.sp, color = cs.primary, textAlign = TextAlign.End
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // ---- Theme Choice Modal Bottom Sheet ----
    if (showThemesSheet) {
        ModalBottomSheet(
            onDismissRequest = { showThemesSheet = false },
            containerColor = cs.surface,
            scrimColor = Color.Black.copy(alpha = 0.28f),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Choose Theme", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = cs.onSurface)
                    TextButton(onClick = { showThemesSheet = false }) { Text("Done") }
                }
                ThemeManager(themeId, mode, onTheme, onMode)
            }
        }
    }
}

@Composable
private fun UpdatesSubPage(
    versionName: String,
    versionCode: Int,
    state: UpdateUi,
    smartUpdates: Boolean,
    onToggleSmart: (Boolean) -> Unit,
    onCheckNow: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val inf = rememberInfiniteTransition(label = "updateSpin")
    val spin by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing)),
        label = "spinAngle"
    )

    val statusBadge = when {
        state.checking -> "Checking…" to cs.primary
        state.error -> "Check failed" to cs.error
        state.hasUpdate && state.latest != null -> "${state.latest.tag} Available" to cs.primary
        state.lastCheckedMs > 0L -> "Up to date" to JvStatus.Green.intensify()
        else -> "Not checked" to cs.onSurfaceVariant
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ---- A. Update Status ----
        GBox(0, Modifier.fillMaxWidth(), 18.dp, onClick = if (state.hasUpdate && state.latest != null) ({ Updater.showDialogFor(state.latest) }) else null) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    UpdateIconTile(PhIcons.Info, jvTint(0))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Update Status", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = tileText)
                        Text(
                            "Installed: v$versionName (build $versionCode)",
                            fontSize = 12.sp,
                            color = tileSub
                        )
                    }
                    Box(
                        Modifier.clip(RoundedCornerShape(10.dp))
                            .background(statusBadge.second.copy(alpha = 0.14f))
                            .border(1.dp, statusBadge.second.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(statusBadge.first, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = statusBadge.second)
                    }
                }
                HorizontalDivider(color = jvTint(0).copy(alpha = 0.18f), thickness = 1.dp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "Latest: ${state.latest?.tag ?: "—"}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = tileText
                    )
                    Text(
                        Updater.formatTimestamp(state.lastCheckedMs),
                        fontSize = 11.sp,
                        color = tileSub
                    )
                }
                if (state.message.isNotEmpty()) {
                    Text(
                        state.message,
                        fontSize = 12.sp,
                        color = if (state.error) cs.error else tileSub
                    )
                }
                if (state.hasUpdate && state.latest != null) {
                    JvButton(
                        onClick = { Updater.showDialogFor(state.latest) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("View & Install ${state.latest.tag}")
                    }
                }
            }
        }

        // ---- B. Check for updates ----
        GBox(1, Modifier.fillMaxWidth(), 18.dp, onClick = { if (!state.checking) onCheckNow() }) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(jvTint(1).copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        PhIcons.ArrowsClockwise,
                        contentDescription = null,
                        tint = jvTint(1),
                        modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = if (state.checking) spin else 0f }
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Check for updates", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = tileText)
                    Text(
                        if (state.checking) "Connecting to server…" else "Tap to check for the latest release",
                        fontSize = 12.sp,
                        color = tileSub
                    )
                }
                if (state.checking) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = jvTint(1))
                } else {
                    Icon(PhIcons.CaretRight, contentDescription = null, tint = tileSub, modifier = Modifier.size(16.dp))
                }
            }
        }

        // ---- C. Smart updates (animated on/off toggle) ----
        GBox(2, Modifier.fillMaxWidth(), 18.dp, onClick = { onToggleSmart(!smartUpdates) }) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UpdateIconTile(PhIcons.Lightning, jvTint(2))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).padding(end = 10.dp)) {
                    Text("Smart updates", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = tileText)
                    Text(
                        "Automatically check on app launch alongside Google Drive backup",
                        fontSize = 12.sp,
                        color = tileSub,
                        lineHeight = 16.sp
                    )
                }
                AnimatedToggleSwitch(checked = smartUpdates, onCheckedChange = onToggleSmart)
            }
        }

        // ---- D. Update history ----
        GBox(3, Modifier.fillMaxWidth(), 18.dp, onClick = onOpenHistory) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UpdateIconTile(PhIcons.ClockCounterClockwise, jvTint(3))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Update history", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = tileText)
                    Text(
                        if (state.history.isNotEmpty()) "${state.history.size} releases recorded"
                        else "View previous releases & changelogs",
                        fontSize = 12.sp,
                        color = tileSub
                    )
                }
                Icon(PhIcons.CaretRight, contentDescription = null, tint = tileSub, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpdateHistorySubPage(
    versionName: String,
    versionCode: Int,
    state: UpdateUi
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val pullState = rememberPullToRefreshState()

    LaunchedEffect(Unit) {
        Updater.loadHistory(ctx, force = false)
    }

    PullToRefreshBox(
        isRefreshing = state.historyLoading,
        onRefresh = { scope.launch { Updater.loadHistory(ctx, force = true) } },
        state = pullState,
        modifier = Modifier.fillMaxSize(),
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = state.historyLoading,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = cs.surfaceContainerHigh,
                color = cs.primary
            )
        }
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp)
        ) {
            if (state.historyError.isNotEmpty()) {
                item(key = "err") {
                    Text(state.historyError, fontSize = 12.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
            if (state.history.isEmpty()) {
                item(key = "empty") {
                    Box(Modifier.fillParentMaxHeight(0.7f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (state.historyLoading) {
                            CircularProgressIndicator(color = cs.primary)
                        } else {
                            Text("Pull down to load release history.", color = cs.onSurfaceVariant, fontSize = 14.sp)
                        }
                    }
                }
            } else {
                itemsIndexed(state.history, key = { idx, r -> "${idx}_${r.tag}" }) { i, rel ->
                    val isCurrent = rel.cleanVersion == versionName || (rel.versionCode != null && rel.versionCode == versionCode)
                    val isLatest = i == 0
                    val accent = jvTint(i)
                    val sizeText = Updater.formatBytes(rel.apkSize)
                    val notes = Updater.cleanNotes(rel.body)
                    GBox(i, Modifier.fillMaxWidth(), 16.dp, onClick = { Updater.showDialogFor(rel) }) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(rel.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = tileText, modifier = Modifier.weight(1f))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (isCurrent) HistoryBadge("CURRENT", JvStatus.Green.intensify())
                                    if (isLatest) HistoryBadge("LATEST", accent)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (rel.publishedAt.isNotBlank()) {
                                    Text(Updater.formatDate(rel.publishedAt), fontSize = 12.sp, color = tileSub)
                                }
                                if (rel.versionCode != null) {
                                    Text("Build ${rel.versionCode}", fontSize = 12.sp, color = tileSub)
                                }
                                if (sizeText.isNotEmpty()) {
                                    Text(sizeText, fontSize = 12.sp, color = accent, fontWeight = FontWeight.Medium)
                                }
                            }
                            if (notes.isNotEmpty()) {
                                Text(notes, fontSize = 12.sp, color = tileSub, lineHeight = 17.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryBadge(label: String, color: Color) {
    Box(
        Modifier.clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = color, letterSpacing = 0.5.sp)
    }
}

@Composable
private fun UpdateIconTile(icon: ImageVector, tint: Color) {
    Box(
        Modifier.size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

/** Custom animated on/off toggle switch with spring thumb slide, color morph, and scale pop. */
@Composable
fun AnimatedToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val trackColor by animateColorAsState(
        targetValue = if (checked) cs.primary else cs.surfaceVariant,
        animationSpec = tween(260),
        label = "switchTrack"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) cs.primary else cs.outline.copy(alpha = 0.6f),
        animationSpec = tween(260),
        label = "switchBorder"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 0.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "switchThumbX"
    )
    val thumbScale by animateFloatAsState(
        targetValue = if (checked) 1f else 0.86f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "switchThumbScale"
    )
    val checkAlpha by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(180),
        label = "switchCheck"
    )

    Box(
        modifier = modifier
            .width(54.dp)
            .height(30.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(trackColor)
            .border(1.5.dp, borderColor, RoundedCornerShape(15.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) }
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .offset(x = thumbOffset)
                .size(24.dp)
                .graphicsLayer { scaleX = thumbScale; scaleY = thumbScale }
                .clip(CircleShape)
                .background(if (checked) cs.onPrimary else cs.onSurfaceVariant.copy(alpha = 0.85f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.Check,
                contentDescription = null,
                tint = cs.primary,
                modifier = Modifier.size(14.dp).graphicsLayer { alpha = checkAlpha }
            )
        }
    }
}

@Composable
private fun SignOutButton(enabled: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    // follows the theme (Monet / presets); in dark mode the darker container tone keeps it readable on #EAEAEA
    val accent = if (dark) cs.primaryContainer else cs.primary
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.fillMaxWidth().height(46.dp)
            .clip(shape)
            .background(Color(0xFFEAEAEA), shape)
            .border(1.dp, accent.copy(alpha = if (enabled) 1f else 0.5f), shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text("Sign Out", color = accent.copy(alpha = if (enabled) 1f else 0.5f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Swatch(name: String, primary: Color, secondary: Color, selected: Boolean, onClick: () -> Unit) {
    val on = LocalContentColor.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick)) {
        Box(
            Modifier.size(44.dp)
                .clip(CircleShape)
                .background(primary)
                .border(if (selected) 3.dp else 1.dp, if (selected) on else on.copy(alpha = 0.3f), CircleShape)
        ) {
            Box(Modifier.align(Alignment.BottomEnd).size(18.dp).clip(CircleShape).background(secondary))
        }
        Text(name, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

/** Theme manager: Monet (dynamic colour), presets, and System / Light / Dark. */
@Composable
fun ThemeManager(themeId: String, mode: String, onTheme: (String) -> Unit, onMode: (String) -> Unit) {
    val ctx = LocalContext.current
    GBox(0, Modifier.fillMaxWidth(), 24.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("THEME", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                if (Themes.monetAvailable) {
                    val dyn = if (resolveDark(mode)) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
                    Swatch("Monet", dyn.primary.intensify(), dyn.tertiary.intensify(), themeId == "monet") { onTheme("monet") }
                }
                Themes.presets.forEach { p ->
                    Swatch(p.name, p.primary.intensify(), p.secondary.intensify(), themeId == p.id) { onTheme(p.id) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEach { (key, label) ->
                    FilterChip(selected = mode == key, onClick = { onMode(key) }, label = { Text(label) })
                }
            }
        }
    }
}
