package com.jobtracker.app

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import kotlinx.coroutines.delay
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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

@Composable
fun ProfilePage(
    themeId: String,
    mode: String,
    onTheme: (String) -> Unit,
    onMode: (String) -> Unit,
    onShowOnboarding: () -> Unit = {}
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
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

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val minH = maxHeight
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = minH).padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.fillMaxWidth()) {
                // ---- Gradient banner card (same style as the Dashboard quote banner) ----
                Box(
                    Modifier.fillMaxWidth()
                        .background(
                            Brush.verticalGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)),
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
                            color = MaterialTheme.colorScheme.onPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                        )
                        Text(
                            account?.email ?: "Sign in to back up your data",
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f), fontSize = 14.sp, textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
                ThemeManager(themeId, mode, onTheme, onMode)
                Spacer(Modifier.height(12.dp))

                // ---- "Backup complete" toast + done animation, above the card ----
                SyncDoneToast(sync, toastVisible, Modifier.fillMaxWidth().padding(bottom = 10.dp))

                // ---- Backup & Restore card (bottom): tinted card, same style as the other cards ----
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
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Preview & Permissions · v3.1",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onShowOnboarding)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                    Text(
                        "Developed by\nKawoser Mahamud Shuvo",
                        fontSize = 9.sp, lineHeight = 11.sp, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End
                    )
                }
            }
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

/** Theme manager: Monet (dynamic colour), five presets, and System / Light / Dark. */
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
