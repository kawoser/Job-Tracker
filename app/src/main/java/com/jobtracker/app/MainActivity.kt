package com.jobtracker.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.graphics.luminance
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.delay
import android.app.Activity
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Velocity
import androidx.core.view.WindowCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.ArrowBack
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke

class MainActivity : ComponentActivity() {
    override fun onStart() {
        super.onStart()
        SyncState.appVisible = true
        if (BrowserState.visible) BrowserState.resumeActive()
    }

    override fun onStop() {
        Undo.commit()
        SyncState.appVisible = false
        BrowserState.pauseAll()
        super.onStop()
    }

    override fun onDestroy() {
        BrowserState.unbind(this)
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        BrowserState.init(applicationContext)
        BrowserState.bind(this)
        enableEdgeToEdge()
        setContent {
            val ctx = LocalContext.current
            var themeId by remember { mutableStateOf(Prefs.themeId(ctx)) }
            var mode by remember { mutableStateOf(Prefs.mode(ctx)) }
            val dark = resolveDark(mode)
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark }
                )
                onDispose { }
            }
            AppTheme(themeId, mode) {
                var showOnboarding by remember { mutableStateOf(!Prefs.onboardingDone(ctx)) }
                val view = LocalView.current
                DisposableEffect(showOnboarding, dark) {
                    if (showOnboarding) {
                        val w = (view.context as? Activity)?.window
                        if (w != null) WindowCompat.getInsetsController(w, view).isAppearanceLightStatusBars = !dark
                    }
                    onDispose { }
                }
                AnimatedContent(
                    targetState = showOnboarding,
                    transitionSpec = { fadeTransition() },
                    label = "onboarding"
                ) { onboarding ->
                    if (onboarding) {
                        OnboardingScreen(
                            onFinish = {
                                Prefs.setOnboardingDone(ctx, true)
                                showOnboarding = false
                            }
                        )
                    } else {
                        App(
                            themeId = themeId,
                            mode = mode,
                            onTheme = { themeId = it; Prefs.setThemeId(ctx, it) },
                            onMode = { mode = it; Prefs.setMode(ctx, it) },
                            onShowOnboarding = { showOnboarding = true }
                        )
                    }
                }
            }
        }
    }
}

const val CURRENCY = "৳"

fun openFile(ctx: Context, fileName: String) {
    val f = File(Store.pdfDir(ctx), fileName)
    if (!f.exists()) {
        Toast.makeText(ctx, "File not found on this device", Toast.LENGTH_SHORT).show()
        return
    }
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
    val i = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, Store.mimeOf(fileName))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        ctx.startActivity(i)
    } catch (e: Exception) {
        Toast.makeText(ctx, "No app found to open this file", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun App(
    themeId: String,
    mode: String,
    onTheme: (String) -> Unit,
    onMode: (String) -> Unit,
    onShowOnboarding: () -> Unit = {}
) {
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    val tabHistory = remember { mutableStateListOf(0) }
    var jobs by remember { mutableStateOf(Store.load(ctx)) }
    var vault by remember { mutableStateOf(Store.loadVault(ctx)) }
    var vaultOrder by remember { mutableStateOf(Store.loadVaultOrder(ctx)) }
    var formJob by remember { mutableStateOf<Job?>(null) }
    var previewJob by remember { mutableStateOf<Job?>(null) }
    var formVault by remember { mutableStateOf<VaultItem?>(null) }
    var openGroup by remember { mutableStateOf<String?>(null) }
    var profileSub by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { Alerts.rescheduleAll(ctx) }

    // First open of the app: back up / synchronize with Google Drive in the background; the app stays fully usable.
    // Simultaneously check for app updates if Smart updates is enabled.
    LaunchedEffect(Unit) {
        if (!SyncState.autoChecked) {
            SyncState.autoChecked = true
            if (SyncState.canAutoSync(ctx)) SyncService.start(ctx, "backup", auto = true)
        }
        if (!Updater.autoChecked) {
            Updater.autoChecked = true
            Updater.hydrateCache(ctx)
            if (Prefs.smartUpdates(ctx)) {
                launch { Updater.checkForUpdates(ctx, fromSmartLaunch = true) }
            }
        }
    }

    // A restore can finish while the user is on any page (or after returning to the app): reload the data once.
    val sync by SyncState.flow.collectAsState()
    LaunchedEffect(sync.token, sync.phase) {
        if (sync.phase == Phase.Done && sync.mode == "restore" && SyncState.consumedToken != sync.token) {
            SyncState.consumedToken = sync.token
            jobs = Store.load(ctx)
            vault = Store.loadVault(ctx)
            vaultOrder = Store.loadVaultOrder(ctx)
            previewJob = null
            formJob = null
        }
    }
    LaunchedEffect(vault, openGroup) {
        val g = openGroup
        if (g != null && vault.none { VaultOptions.tileKey(it) == g }) openGroup = null
    }

    fun select(t: Int) {
        if (t == tab) return
        if (t == 0) { tabHistory.clear(); tabHistory.add(0) }
        else { tabHistory.remove(t); tabHistory.add(t) }
        tab = t
    }

    // The system back button returns to the previous page / sub-page before it ever exits the app.
    val canGoBack = (tab == 1 && (formJob != null || previewJob != null)) ||
        (tab == 3 && (formVault != null || openGroup != null)) ||
        (tab == 4 && profileSub != null) ||
        tabHistory.size > 1
    BackHandler(enabled = canGoBack) {
        when {
            tab == 1 && formJob != null -> formJob = null
            tab == 1 && previewJob != null -> previewJob = null
            tab == 3 && formVault != null -> formVault = null
            tab == 3 && openGroup != null -> openGroup = null
            tab == 4 && profileSub == "history" -> profileSub = "updates"
            tab == 4 && profileSub != null -> profileSub = null
            else -> {
                tabHistory.removeAt(tabHistory.lastIndex)
                tab = tabHistory.last()
            }
        }
    }

    val cs = MaterialTheme.colorScheme
    val isDark = cs.background.luminance() < 0.5f
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val bars = remember { BarsController(scope) }
    LaunchedEffect(tab) { bars.reset() }

    // The primary-coloured top bar sits under the status bar: pick light/dark status icons to match it.
    val topBarShown = tab != 2
    val primaryIsLight = cs.primary.luminance() > 0.5f
    DisposableEffect(topBarShown, primaryIsLight, isDark) {
        val w = (view.context as? Activity)?.window
        if (w != null) WindowCompat.getInsetsController(w, view).isAppearanceLightStatusBars = if (topBarShown) primaryIsLight else !isDark
        onDispose { }
    }

    // Page headlines live in the top bar.
    val editingJob = formJob?.let { f -> jobs.any { it.id == f.id } } == true
    val title = when (tab) {
        0 -> "Dashboard"
        1 -> when {
            formJob != null -> if (editingJob) "Edit Job" else "Add Job"
            previewJob != null -> "Job Details"
            else -> "Job Information"
        }
        2 -> "Job Browser"
        3 -> when {
            formVault != null -> "Vault Document"
            openGroup != null -> vaultGroupTitle(openGroup ?: "", vault)
            else -> "Personal Vault"
        }
        5 -> "Govt Jobs"
        else -> when (profileSub) {
            "updates" -> "Updates"
            "history" -> "Update History"
            else -> "Profile"
        }
    }

    // Back arrow at the far left of the top bar for sub-pages (same steps as the system back button)
    val backAction: (() -> Unit)? = when {
        tab == 1 && formJob != null -> ({ formJob = null })
        tab == 1 && previewJob != null -> ({ previewJob = null })
        tab == 3 && formVault != null -> ({ formVault = null })
        tab == 3 && openGroup != null -> ({ openGroup = null })
        tab == 4 && profileSub == "history" -> ({ profileSub = "updates" })
        tab == 4 && profileSub != null -> ({ profileSub = null })
        else -> null
    }
    val dockTabs = listOf(0, 1, 5, 3, 4)

    // "+" button: Job Information list (add job) and Personal Vault list (add document)
    val listMode = (tab == 1 && formJob == null && previewJob == null) || (tab == 3 && formVault == null)
    val extendsUnderDock = listMode || tab == 5
    val dockSpace = 88.dp
    val pageBottom by animateDpAsState(if (tab == 2 || extendsUnderDock) 0.dp else dockSpace, snap(), label = "pageBottom")
    val hideBars = bars.hidden && (tab == 1 || tab == 3 || tab == 5)

    Scaffold(
        contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
        topBar = {
            // The browser has its own address bar, so the top bar slides away on that page
            AnimatedVisibility(
                visible = topBarShown,
                enter = expandVertically(tween(300, easing = FastOutSlowInEasing)) + fadeIn(tween(220)),
                exit = shrinkVertically(tween(240, easing = FastOutSlowInEasing)) + fadeOut(tween(160))
            ) {
                AppTopBar(
                    title = title.uppercase(),
                    onBack = backAction,
                    onBrowser = { select(2) },
                    sync = sync
                )
            }
        }
    ) { pad ->
        CompositionLocalProvider(LocalDockSpace provides dockSpace) {
        Box(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding().nestedScroll(bars)) {
            if (tab != 2) BubbleBackground(Modifier.fillMaxSize())
            AnimatedContent(
                targetState = tab,
                modifier = Modifier.fillMaxSize().padding(bottom = pageBottom),
                transitionSpec = { JvMotion.tabSwitch(if (targetState > initialState) 1 else -1) },
                label = "tabs"
            ) { t ->
                when (t) {
                    0 -> DashboardPage(
                        jobs = jobs,
                        vaultCount = vault.size,
                        onOpenJobs = { select(1) },
                        onOpenVault = { select(3) },
                        onOpenJob = { j -> previewJob = j; formJob = null; select(1) },
                        onOpenBrowser = { j ->
                            if (j != null && j.url.isNotBlank()) BrowserState.openUrl(j.url, j.id)
                            select(2)
                        }
                    )
                    1 -> JobInfoPage(
                        jobs = jobs,
                        formJob = formJob,
                        previewJob = previewJob,
                        onPreview = { previewJob = it },
                        onOpenInBrowser = { j ->
                            BrowserState.openUrl(j.url, j.id)
                            select(2)
                        },
                        onOpenForm = { formJob = it },
                        onSave = { j ->
                            val idx = jobs.indexOfFirst { it.id == j.id }
                            jobs = if (idx >= 0) jobs.toMutableList().also { it[idx] = j } else jobs + j
                            Store.save(ctx, jobs)
                            val scheduled = Alerts.schedule(ctx, j)
                            if (!scheduled && j.alertDate.isNotBlank()) {
                                Toast.makeText(ctx, "That alert time has already passed", Toast.LENGTH_LONG).show()
                            }
                            if (previewJob?.id == j.id) previewJob = j
                            formJob = null
                        },
                        onDelete = { j ->
                            val at = jobs.indexOfFirst { it.id == j.id }
                            jobs = jobs.filter { it.id != j.id }
                            Store.save(ctx, jobs)
                            Alerts.cancel(ctx, j)
                            if (previewJob?.id == j.id) previewJob = null
                            Undo.show(
                                "Job deleted",
                                onUndo = {
                                    if (jobs.none { it.id == j.id }) {
                                        jobs = jobs.toMutableList().also { it.add(at.coerceIn(0, it.size), j) }
                                        Store.save(ctx, jobs)
                                        Alerts.rescheduleAll(ctx)
                                    }
                                },
                                onCommit = {
                                    listOf(j.admitFile, j.applicantFile, j.circularFile, j.receiptFile)
                                        .filter { it.isNotEmpty() }
                                        .forEach { File(Store.pdfDir(ctx), it).delete() }
                                }
                            )
                        }
                    )
                    5 -> GovtJobsPage(
                        onOpen = { u -> BrowserState.openUrl(u); select(2) },
                        onSave = { prefilled -> previewJob = null; formJob = prefilled; select(1) }
                    )
                    2 -> BrowserPage(
                        jobs = jobs,
                        onExit = {
                            if (tabHistory.size > 1) {
                                tabHistory.removeAt(tabHistory.lastIndex)
                                tab = tabHistory.last()
                            } else select(0)
                        },
                        onSaveJob = { title, url, linkedId ->
                            val existing = jobs.firstOrNull { it.id == linkedId || (it.url.isNotBlank() && it.url == url) }
                            if (existing != null) {
                                Toast.makeText(ctx, "Already saved in Job Information", Toast.LENGTH_SHORT).show()
                                previewJob = existing
                                formJob = null
                            } else {
                                previewJob = null
                                formJob = Job(title = title, url = url)
                            }
                            select(1)
                        }
                    )
                    3 -> VaultPage(
                        entries = vault,
                        form = formVault,
                        openGroup = openGroup,
                        order = vaultOrder,
                        onReorder = { keys ->
                            vaultOrder = keys
                            Store.saveVaultOrder(ctx, keys)
                        },
                        onOpenGroup = { openGroup = it },
                        onOpenForm = { formVault = it },
                        onSave = { v ->
                            val idx = vault.indexOfFirst { it.id == v.id }
                            vault = if (idx >= 0) vault.toMutableList().also { it[idx] = v } else vault + v
                            Store.saveVault(ctx, vault)
                            formVault = null
                        },
                        onDelete = { v ->
                            val at = vault.indexOfFirst { it.id == v.id }
                            vault = vault.filter { it.id != v.id }
                            Store.saveVault(ctx, vault)
                            Undo.show(
                                "Document deleted",
                                onUndo = {
                                    if (vault.none { it.id == v.id }) {
                                        vault = vault.toMutableList().also { it.add(at.coerceIn(0, it.size), v) }
                                        Store.saveVault(ctx, vault)
                                    }
                                },
                                onCommit = { if (v.file.isNotEmpty()) File(Store.pdfDir(ctx), v.file).delete() }
                            )
                        }
                    )
                    else -> ProfilePage(
                        themeId = themeId,
                        mode = mode,
                        onTheme = onTheme,
                        onMode = onMode,
                        onShowOnboarding = onShowOnboarding,
                        subPage = profileSub,
                        onSubPage = { profileSub = it }
                    )
                }
            }

            // Floating dock (hides while Job Information / Govt Jobs / Personal Vault scroll)
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                AnimatedVisibility(
                    visible = tab != 2 && !hideBars,
                    enter = slideInVertically(tween(320, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(220)),
                    exit = slideOutVertically(tween(260, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(160))
                ) {
                    FloatingDock(
                        selected = dockTabs.indexOf(tab).coerceAtLeast(0),
                        onSelect = { select(dockTabs[it]) }
                    )
                }
            }

            DownloadConfirm()
            UpdateAvailableDialog(onOpenInBrowser = { u -> BrowserState.openUrl(u); select(2) })

            // Temporary "Undo" toast after a delete
            UndoToastHost(
                Modifier.align(Alignment.BottomCenter).padding(
                    bottom = if (tab == 2) 72.dp else if (listMode) dockSpace + 70.dp else dockSpace + 12.dp,
                    start = 16.dp, end = 16.dp
                )
            )

            // 3D "+" button above the dock, right corner
            Box(Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = dockSpace + 2.dp)) {
                AnimatedVisibility(
                    visible = listMode && !hideBars,
                    enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow), initialScale = 0.3f) +
                        fadeIn(tween(200)) + slideInVertically(tween(300, easing = FastOutSlowInEasing)) { it / 2 },
                    exit = scaleOut(tween(180), targetScale = 0.3f) + fadeOut(tween(140)) + slideOutVertically(tween(220)) { it / 2 }
                ) {
                    Jv3DFab(
                        onClick = {
                            if (tab == 1) formJob = Job()
                            else formVault = openGroup?.let { vaultNewItemFor(it, vault) } ?: VaultItem()
                        },
                        contentDescription = if (tab == 1) "Add job" else "Add to vault"
                    )
                }
            }
        }
        }
    }
}

/** Dock height incl. its padding. Scrolling lists use it as bottom content padding so they can scroll under the dock. */
val LocalDockSpace = compositionLocalOf { 0.dp }

/**
 * Hides the dock and the "+" button while a page scrolls and brings them back as soon as the scrolling
 * (including the fling) has stopped.
 */
class BarsController(private val scope: CoroutineScope) : NestedScrollConnection {
    var hidden by mutableStateOf(false)
        private set
    private var idle: kotlinx.coroutines.Job? = null

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (available.y != 0f) {
            hidden = true
            idle?.cancel()
            idle = scope.launch { delay(160); hidden = false }
        }
        return Offset.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        idle?.cancel()
        hidden = false
        return Velocity.Zero
    }

    fun reset() {
        idle?.cancel()
        hidden = false
    }
}

/** Primary-coloured, themed top bar: back arrow (sub-pages) on the left, headline, Browser button on the right. */
@Composable
fun AppTopBar(title: String, onBack: (() -> Unit)?, onBrowser: () -> Unit, sync: SyncUi = SyncUi()) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .shadow(8.dp, shape, ambientColor = cs.primary, spotColor = cs.primary)
            .background(
                Brush.verticalGradient(listOf(lerpColor(cs.primary, Color.White, 0.10f), cs.primary, lerpColor(cs.primary, Color.Black, 0.16f))),
                shape
            )
            .clip(shape)
            .drawBehind {
                drawCircle(Color.White.copy(alpha = 0.08f), radius = size.height * 0.95f, center = Offset(size.width * 0.93f, size.height * 0.05f))
                drawCircle(Color.White.copy(alpha = 0.06f), radius = size.height * 0.55f, center = Offset(size.width * 0.78f, size.height * 0.95f))
            }
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))
    ) {
        Row(
            Modifier.fillMaxWidth().height(60.dp).padding(start = if (onBack != null) 6.dp else 20.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedVisibility(visible = onBack != null, enter = fadeIn(tween(180)) + expandHorizontally(), exit = fadeOut(tween(120)) + shrinkHorizontally()) {
                IconButton(onClick = { onBack?.invoke() }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = cs.onPrimary)
                }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                AnimatedContent(targetState = title, transitionSpec = { fadeTransition() }, label = "topTitle") { t ->
                    Text(
                        t, color = cs.onPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
            Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(cs.onPrimary.copy(alpha = 0.18f))
                        .clickable(onClick = onBrowser),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(PhIcons.Globe, contentDescription = "Open browser", tint = cs.onPrimary, modifier = Modifier.size(26.dp))
                }
                SyncTopRing(sync)
            }
        }
    }
}

private data class DockItem(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

/**
 * Job Vault floating dock: 64dp tall, 28dp corners, icons only. One selection pill glides to the chosen
 * tab and stretches like liquid on the way (the front edge leads in the first half, the back edge catches up
 * in the second). The chosen icon grows from 24dp to 28dp and takes the primary colour.
 */
@Composable
fun FloatingDock(selected: Int, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val items = listOf(
        DockItem("Dashboard", PhIcons.HouseLine),
        DockItem("Job Information", PhIcons.Briefcase),
        DockItem("Govt Jobs", PhIcons.Drone),
        DockItem("Personal Vault", PhIcons.Bookmarks),
        DockItem("Profile", PhIcons.UserCircle)
    )
    val n = items.size
    val isDark = cs.background.luminance() < 0.5f
    val shape = RoundedCornerShape(28.dp)

    // from -> to travel with progress 0..1; an interrupted glide continues from where the pill is now
    var from by remember { mutableFloatStateOf(selected.toFloat()) }
    var to by remember { mutableFloatStateOf(selected.toFloat()) }
    val prog = remember { Animatable(1f) }
    LaunchedEffect(selected) {
        if (selected.toFloat() != to) {
            from = from + (to - from) * prog.value
            to = selected.toFloat()
            prog.snapTo(0f)
            prog.animateTo(1f, tween(JvMotion.DockSlide, easing = FastOutSlowInEasing))
        }
    }
    val pr = prog.value
    val center = from + (to - from) * pr

    Box(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 18.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .height(64.dp)
                .shadow(10.dp, shape, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.25f))
                .clip(shape)
                .background(lerpColor(cs.background, cs.primary, if (isDark) 0.08f else 0.05f).copy(alpha = 0.98f), shape)
                .border(
                    1.5.dp,
                    Brush.verticalGradient(
                        listOf(
                            cs.primary.copy(alpha = if (isDark) 0.70f else 0.55f),
                            lerpColor(cs.primary, cs.tertiary, 0.5f).copy(alpha = if (isDark) 0.40f else 0.30f),
                            cs.tertiary.copy(alpha = if (isDark) 0.55f else 0.40f)
                        )
                    ),
                    shape
                )
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val tabW = maxWidth / n
                val f = pr * 2f
                val head = minOf(f, 1f)
                val tail = maxOf(f - 1f, 0f)
                val a = head * (to - from) + from
                val b = tail * (to - from) + from
                val lo = minOf(a, b)
                val hi = maxOf(a, b)
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = (tabW - 62.dp) / 2 + tabW * lo)
                        .width(tabW * (hi - lo) + 62.dp)
                        .height(52.dp)
                        .clip(shape)
                        .background(Brush.verticalGradient(listOf(cs.primary.copy(alpha = 0.28f), cs.primary.copy(alpha = 0.14f))), shape)
                        .border(1.dp, cs.primary.copy(alpha = 0.35f), shape)
                )
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    items.forEachIndexed { i, it ->
                        val sel = (1f - kotlin.math.abs(i - center)).coerceIn(0f, 1f)
                        val tint = lerpColor(cs.onSurfaceVariant, cs.primary, sel)
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(it.icon, contentDescription = it.label, tint = tint, modifier = Modifier.size((24f + 4f * sel).dp))
                        }
                    }
                }
            }
        }
    }
}

/** Deadline of a job as epoch millis (date + time), or null when it has none. */
private fun deadlineMillis(j: Job): Long? = try {
    if (j.deadline.isBlank()) null else {
        val t = try { LocalTime.parse(j.deadlineTime) } catch (e: Exception) { LocalTime.of(23, 59) }
        LocalDate.parse(j.deadline).atTime(t).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
} catch (e: Exception) {
    null
}

@Composable
private fun RowScope.CountBox(value: String, label: String) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(cs.onPrimary.copy(alpha = 0.16f)).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = cs.onPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(label, color = cs.onPrimary.copy(alpha = 0.85f), fontSize = 11.sp)
    }
}

/** Ring of exam status: appeared / missed / pending, total in the middle. */
@Composable
private fun StatusRing(appeared: Int, missed: Int, pending: Int, diameter: Dp) {
    val cs = MaterialTheme.colorScheme
    val total = appeared + missed + pending
    Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 9.dp.toPx()
            val topLeft = Offset(sw / 2, sw / 2)
            val arc = Size(this.size.width - sw, this.size.height - sw)
            if (total == 0) {
                drawArc(cs.outline.copy(alpha = 0.4f), 0f, 360f, false, topLeft, arc, style = Stroke(sw))
            } else {
                var start = -90f
                listOf(appeared to cs.primary, missed to cs.error, pending to cs.outline.copy(alpha = 0.55f)).forEach { (n, c) ->
                    if (n > 0) {
                        val sweep = 360f * n / total
                        drawArc(c, start, if (sweep > 4f) sweep - 3f else sweep, false, topLeft, arc, style = Stroke(sw))
                        start += sweep
                    }
                }
            }
        }
        Text(total.toString(), fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun DashboardPage(
    jobs: List<Job>,
    vaultCount: Int,
    onOpenJobs: () -> Unit = {},
    onOpenVault: () -> Unit = {},
    onOpenJob: (Job) -> Unit = {},
    onOpenBrowser: (Job?) -> Unit = {}
) {
    val cs = MaterialTheme.colorScheme
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            now = System.currentTimeMillis()
        }
    }
    val next = jobs.mapNotNull { j -> deadlineMillis(j)?.let { j to it } }.filter { it.second > now }.minByOrNull { it.second }

    val total = jobs.sumOf { it.fee.trim().toDoubleOrNull() ?: 0.0 }
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(revealed) {
        if (revealed) {
            delay(3000)
            revealed = false
        }
    }
    val appeared = jobs.count { it.examStatus == "appeared" }
    val missed = jobs.count { it.examStatus == "not_appeared" }
    val pending = (jobs.size - appeared - missed).coerceAtLeast(0)
    val thisMonth = YearMonth.now()
    fun monthJobs(m: YearMonth) = jobs.count { it.appDate.startsWith(m.toString()) }
    fun monthFee(m: YearMonth) = jobs.filter { it.appDate.startsWith(m.toString()) }.sumOf { it.fee.trim().toDoubleOrNull() ?: 0.0 }
    val feeBars = (3 downTo 0).map { monthFee(thisMonth.minusMonths(it.toLong())) }
    val feeMax = feeBars.maxOrNull() ?: 0.0
    val diffMonth = monthJobs(thisMonth) - monthJobs(thisMonth.minusMonths(1))

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ---- Countdown to the next deadline ----
        Box(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.verticalGradient(listOf(cs.primary, cs.tertiary)))
                .then(if (next != null) Modifier.clickable { onOpenJob(next.first) } else Modifier)
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Next deadline", color = cs.onPrimary.copy(alpha = 0.8f), fontSize = 13.sp)
                if (next != null) {
                    val job = next.first
                    val diff = next.second - now
                    Text(
                        job.title.ifBlank { "Untitled job" } + if (job.position.isNotBlank()) " · ${job.position}" else "",
                        color = cs.onPrimary, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CountBox("%02d".format(diff / 86_400_000L), "days")
                        CountBox("%02d".format((diff % 86_400_000L) / 3_600_000L), "hours")
                        CountBox("%02d".format((diff % 3_600_000L) / 60_000L), "minutes")
                    }
                    Button(
                        onClick = { onOpenBrowser(job) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = cs.onPrimary, contentColor = cs.primary)
                    ) {
                        Icon(PhIcons.Globe, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (job.url.isNotBlank()) "Open in browser" else "Open browser")
                    }
                } else {
                    Text("No upcoming deadline", color = cs.onPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Add a job with a deadline in Job Information to start the countdown.",
                        color = cs.onPrimary.copy(alpha = 0.85f), fontSize = 13.sp
                    )
                    Button(
                        onClick = { onOpenBrowser(null) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = cs.onPrimary, contentColor = cs.primary)
                    ) {
                        Icon(PhIcons.Globe, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open browser")
                    }
                }
            }
        }

        // ---- Applied jobs (exam status ring) + total fee ----
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GBox(1, Modifier.weight(1f).fillMaxHeight(), 20.dp, onOpenJobs) {
                Column(Modifier.padding(14.dp)) {
                    Text("Applied jobs", fontSize = 13.sp, color = tileSub)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatusRing(appeared, missed, pending, 64.dp)
                        Column {
                            Text("Appeared $appeared", fontSize = 11.sp, color = tileSub)
                            Text("Missed $missed", fontSize = 11.sp, color = tileSub)
                            Text("Pending $pending", fontSize = 11.sp, color = tileSub)
                        }
                    }
                }
            }
            GBox(2, Modifier.weight(1f).fillMaxHeight(), 20.dp, { revealed = !revealed }) {
                Column(Modifier.padding(14.dp)) {
                    Text("Total Fee", fontSize = 13.sp, color = tileSub)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (revealed) "$CURRENCY ${"%.2f".format(total)}" else "$CURRENCY ****",
                        fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().height(24.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
                        feeBars.forEachIndexed { i, v ->
                            val frac = if (feeMax > 0.0) (v / feeMax).toFloat().coerceIn(0.1f, 1f) else 0.1f
                            Box(
                                Modifier.weight(1f).fillMaxHeight(frac).clip(RoundedCornerShape(3.dp))
                                    .background(if (i == feeBars.lastIndex) cs.primary else cs.primary.copy(alpha = 0.35f))
                            )
                        }
                    }
                    Text(if (revealed) "Tap to hide" else "Tap to show · last 4 months", fontSize = 11.sp, color = tileSub, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }

        // ---- This month + vault ----
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(
                3, "Applied this month", "${monthJobs(thisMonth)} jobs", Modifier.weight(1f).fillMaxHeight(),
                hint = when {
                    diffMonth > 0 -> "+$diffMonth vs last month"
                    diffMonth < 0 -> "$diffMonth vs last month"
                    else -> "Same as last month"
                },
                onClick = onOpenJobs
            )
            StatCard(
                4, "Personal vault", "$vaultCount files", Modifier.weight(1f).fillMaxHeight(),
                hint = "Tap to open", onClick = onOpenVault
            )
        }

        Text(
            "“${Quotes.today()}”",
            color = tileSub, fontSize = 12.sp, fontStyle = FontStyle.Italic, lineHeight = 17.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)
        )
    }
}

@Composable
fun StatCard(
    index: Int,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    onClick: (() -> Unit)? = null
) {
    GBox(index, modifier, 20.dp, onClick) {
        Column(Modifier.padding(18.dp)) {
            Text(label, fontSize = 14.sp, color = tileSub)
            Spacer(Modifier.height(6.dp))
            Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            if (hint != null) Text(hint, fontSize = 11.sp, color = tileSub)
        }
    }
}

private data class JobView(val preview: Job?, val form: Job?) {
    val depth: Int get() = if (form != null) 2 else if (preview != null) 1 else 0
}

@Composable
fun JobInfoPage(
    jobs: List<Job>,
    formJob: Job?,
    previewJob: Job?,
    onPreview: (Job?) -> Unit,
    onOpenForm: (Job?) -> Unit,
    onSave: (Job) -> Unit,
    onDelete: (Job) -> Unit,
    onOpenInBrowser: (Job) -> Unit = {}
) {
    val ctx = LocalContext.current
    val focus = LocalFocusManager.current
    var query by remember { mutableStateOf("") }
    var searchFocused by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(Store.loadHistory(ctx)) }
    var toDelete by remember { mutableStateOf<Job?>(null) }

    fun record(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        history = (listOf(t) + history.filter { !it.equals(t, ignoreCase = true) }).take(10)
        Store.saveHistory(ctx, history)
    }

    val q = query.trim()
    val sortedJobs = jobs.sortedWith(compareByDescending<Job> { it.appDate }.thenByDescending { jobs.indexOf(it) })
    val shown = sortedJobs.filter { q.isEmpty() || it.title.contains(q, ignoreCase = true) || it.position.contains(q, ignoreCase = true) }
    val suggestions = history.filter { q.isEmpty() || (it.contains(q, ignoreCase = true) && !it.equals(q, ignoreCase = true)) }

    AnimatedContent(
        targetState = JobView(previewJob, formJob),
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            if (targetState.depth == initialState.depth) fadeTransition()
            else pageTransition(targetState.depth > initialState.depth)
        },
        label = "jobPage"
    ) { view ->
        val fj = view.form
        val pj = view.preview
        if (fj != null) {
            key(fj.id) {
                JobForm(fj, onCancel = { onOpenForm(null) }, onSave = onSave)
            }
        } else if (pj != null) {
            JobPreview(pj, onBack = { onPreview(null) }, onEdit = { onOpenForm(pj) }, onOpenInBrowser = { onOpenInBrowser(pj) })
        } else {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                // ---- Light gradient search bar ----
                OutlineBox(Modifier.fillMaxWidth(), 28.dp, borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)) {
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search job title or position") },
                        leadingIcon = { Icon(PhIcons.MagnifyingGlass, contentDescription = null, modifier = Modifier.size(24.dp)) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "Clear") }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { record(query); focus.clearFocus() }),
                        colors = TextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            cursorColor = MaterialTheme.colorScheme.primary,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedLeadingIconColor = MaterialTheme.colorScheme.primary,
                            unfocusedLeadingIconColor = MaterialTheme.colorScheme.primary,
                            focusedTrailingIconColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTrailingIconColor = MaterialTheme.colorScheme.onSurface,
                            focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth().onFocusChanged { searchFocused = it.isFocused }
                    )
                }

                // ---- Compact search history / suggestions ----
                if (searchFocused && suggestions.isNotEmpty()) {
                    GBox(1, Modifier.fillMaxWidth().padding(top = 6.dp), 12.dp) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                            Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Recent searches", fontSize = 12.sp, color = tileSub, modifier = Modifier.weight(1f))
                                TextButton(
                                    onClick = { history = emptyList(); Store.saveHistory(ctx, history) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier.height(28.dp)
                                ) { Text("Clear all", fontSize = 12.sp) }
                            }
                            suggestions.forEach { h ->
                                Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        h, fontSize = 13.sp, color = tileText, maxLines = 1,
                                        modifier = Modifier.weight(1f)
                                            .clickable { query = h; record(h); focus.clearFocus() }
                                    )
                                    Box(
                                        Modifier.size(34.dp).clickable {
                                            history = history.filter { it != h }
                                            Store.saveHistory(ctx, history)
                                        },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove", tint = tileSub, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                if (shown.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(bottom = LocalDockSpace.current), contentAlignment = Alignment.Center) {
                        Text(
                            if (jobs.isEmpty()) "No jobs added yet.\nTap the + button to start." else "No jobs match “$q”.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = LocalDockSpace.current + 84.dp)
                    ) {
                        itemsIndexed(shown, key = { _, j -> j.id }) { i, j ->
                            GBox(i, Modifier.fillMaxWidth().animateItem(), onClick = { record(query); onPreview(j) }) {
                                val days = Alerts.daysLeft(j)
                                Box(
                                    Modifier.fillMaxWidth().heightIn(min = 108.dp)
                                        .padding(start = 14.dp, top = 12.dp, end = 6.dp, bottom = 2.dp)
                                ) {
                                    Column(Modifier.align(Alignment.TopStart).padding(end = 84.dp)) {
                                        val struck = j.examStatus == "appeared" || j.examStatus == "not_appeared"
                                        ThinStrikeText(j.title, struck, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                        if (j.position.isNotBlank()) ThinStrikeText(j.position, struck, color = tileSub)
                                        val dateLine = when {
                                            j.appDate.isNotBlank() -> "Applied: ${j.appDate}"
                                            j.deadline.isNotBlank() -> "Deadline: ${j.deadline}"
                                            else -> ""
                                        }
                                        if (dateLine.isNotEmpty()) Text(dateLine, fontSize = 13.sp, color = tileSub)
                                        if (j.examResult == "pass" && j.examDate.isNotBlank()) {
                                            Text("Written Exam: ${Alerts.fmtDate(j.examDate)}", fontSize = 13.sp, color = tileSub)
                                        }
                                    }
                                    if (days != null) {
                                        Box(Modifier.align(Alignment.TopEnd).padding(end = 8.dp)) { DaysBadge(days) }
                                    }
                                    Row(Modifier.align(Alignment.BottomEnd), verticalAlignment = Alignment.CenterVertically) {
                                        if (j.alertDate.isNotBlank()) {
                                            Icon(
                                                Icons.Default.Notifications,
                                                contentDescription = "Alert set",
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        IconButton(onClick = { toDelete = j }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete")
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

    toDelete?.let { j ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete this job?") },
            text = { Text(j.title) },
            confirmButton = { TextButton(onClick = { onDelete(j); toDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun JobForm(job: Job, onCancel: () -> Unit, onSave: (Job) -> Unit) {
    val ctx = LocalContext.current
    var title by remember { mutableStateOf(job.title) }
    var position by remember { mutableStateOf(job.position) }
    var payGrade by remember { mutableStateOf(job.payGrade) }
    var vacancy by remember { mutableStateOf(job.vacancy) }
    var appDate by remember { mutableStateOf(job.appDate) }
    var fee by remember { mutableStateOf(job.fee) }
    var username by remember { mutableStateOf(job.username) }
    var password by remember { mutableStateOf(job.password) }
    var showPass by remember { mutableStateOf(false) }
    var admitFile by remember { mutableStateOf(job.admitFile) }
    var admitName by remember { mutableStateOf(job.admitName) }
    var applicantFile by remember { mutableStateOf(job.applicantFile) }
    var applicantName by remember { mutableStateOf(job.applicantName) }
    var circFile by remember { mutableStateOf(job.circularFile) }
    var circName by remember { mutableStateOf(job.circularName) }
    var receiptFile by remember { mutableStateOf(job.receiptFile) }
    var receiptName by remember { mutableStateOf(job.receiptName) }
    var deadline by remember { mutableStateOf(job.deadline) }
    var deadlineTime by remember { mutableStateOf(job.deadlineTime) }
    var alertDate by remember { mutableStateOf(job.alertDate) }
    var alertTime by remember { mutableStateOf(job.alertTime) }
    var showDate by remember { mutableStateOf(false) }
    var showDeadline by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    var showAlert by remember { mutableStateOf(false) }
    var examStatus by remember { mutableStateOf(job.examStatus) }
    var examTotal by remember { mutableStateOf(job.examTotal) }
    var examRight by remember { mutableStateOf(job.examRight) }
    var examWrong by remember { mutableStateOf(job.examWrong) }
    var examObtained by remember { mutableStateOf(job.examObtained) }
    var examResult by remember { mutableStateOf(job.examResult) }
    var examDate by remember { mutableStateOf(job.examDate) }
    var jobUrl by remember { mutableStateOf(job.url) }
    var showExamDialog by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val admitPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            val r = Store.copyAttachment(ctx, it)
            if (r != null) { admitFile = r.first; admitName = r.second }
            else Toast.makeText(ctx, "Could not read file", Toast.LENGTH_SHORT).show()
        }
    }
    val applicantPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            val r = Store.copyAttachment(ctx, it)
            if (r != null) { applicantFile = r.first; applicantName = r.second }
            else Toast.makeText(ctx, "Could not read file", Toast.LENGTH_SHORT).show()
        }
    }
    val circPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            val r = Store.copyAttachment(ctx, it)
            if (r != null) { circFile = r.first; circName = r.second }
            else Toast.makeText(ctx, "Could not read file", Toast.LENGTH_SHORT).show()
        }
    }
    val receiptPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            val r = Store.copyAttachment(ctx, it)
            if (r != null) { receiptFile = r.first; receiptName = r.second }
            else Toast.makeText(ctx, "Could not read file", Toast.LENGTH_SHORT).show()
        }
    }

    val defaultAlertDate = remember(deadline) {
        try {
            if (deadline.isNotEmpty()) LocalDate.parse(deadline).minusDays(1).toString() else LocalDate.now().toString()
        } catch (e: Exception) {
            LocalDate.now().toString()
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GTextField(0, title, { title = it }, "Job Title *")
        GTextField(1, position, { position = it }, "Position")
        GTextField(
            2, jobUrl, { jobUrl = it }, "Job / Apply Link (optional)",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
        )

        Text("Grade & Vacancies", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
        PayGradeField(payGrade) { payGrade = it }
        GTextField(
            3, vacancy, { vacancy = it }, "Total Vacancy",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )

        GOutlinedButton(4, onClick = { showDate = true }, modifier = Modifier.fillMaxWidth()) {
            Text(if (appDate.isEmpty()) "Select Application Date" else "Application Date: $appDate")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GOutlinedButton(5, onClick = { showDeadline = true }, modifier = Modifier.weight(1f)) {
                Text(if (deadline.isEmpty()) "Deadline Date" else "Deadline: $deadline", maxLines = 1, fontSize = 13.sp)
            }
            GOutlinedButton(6, onClick = { showAlert = true }, modifier = Modifier.weight(1f)) {
                Text(
                    "⏰ " + if (alertDate.isEmpty()) "Early Alert" else Alerts.shortLabel(alertDate, alertTime),
                    maxLines = 1, fontSize = 13.sp
                )
            }
        }
        if (deadline.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                GOutlinedButton(7, onClick = { showTime = true }, modifier = Modifier.weight(1f)) {
                    Text("Deadline time: ${Alerts.fmtTime(deadlineTime)}", maxLines = 1, fontSize = 13.sp)
                }
                TextButton(onClick = { deadline = "" }) { Text("Clear") }
            }
        }
        GTextField(
            8, fee, { fee = it }, "Job Application Fee ($CURRENCY)",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        )

        Text("Exam", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val appeared = examStatus == "appeared"
            val notAppeared = examStatus == "not_appeared"
            Box(Modifier.weight(1f)) {
                if (appeared) JvButton(onClick = { examStatus = "" }, modifier = Modifier.fillMaxWidth()) { Text("Appeared", maxLines = 1) }
                else JvOutlinedButton(
                    onClick = { examStatus = "appeared" }, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = LocalContentColor.current)
                ) { Text("Appeared", maxLines = 1) }
            }
            Box(Modifier.weight(1f)) {
                if (notAppeared) JvButton(onClick = { examStatus = "" }, modifier = Modifier.fillMaxWidth()) { Text("Not Appeared", maxLines = 1) }
                else JvOutlinedButton(
                    onClick = { examStatus = "not_appeared"; examResult = ""; examDate = "" }, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = LocalContentColor.current)
                ) { Text("Not Appeared", maxLines = 1) }
            }
        }
        AnimatedVisibility(
            visible = examStatus == "appeared",
            enter = JvMotion.expandEnter,
            exit = JvMotion.collapseExit
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExamNumberRow(7, "Total Marks", examTotal) { examTotal = it }
                ExamNumberRow(8, "Right Answered", examRight) { examRight = it }
                ExamNumberRow(9, "Wrong Answered", examWrong) { examWrong = it }
                ExamNumberRow(10, "Obtained Marks", examObtained) { examObtained = it }
                OutlineBox(Modifier.fillMaxWidth(), 12.dp) {
                    Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = examResult == "pass",
                            onClick = { examResult = "pass"; showExamDialog = true },
                            colors = RadioButtonDefaults.colors(selectedColor = LocalContentColor.current, unselectedColor = LocalContentColor.current)
                        )
                        Text("Pass", modifier = Modifier.clickable { examResult = "pass"; showExamDialog = true }.padding(end = 20.dp))
                        RadioButton(
                            selected = examResult == "fail",
                            onClick = { examResult = "fail"; examDate = "" },
                            colors = RadioButtonDefaults.colors(selectedColor = LocalContentColor.current, unselectedColor = LocalContentColor.current)
                        )
                        Text("Fail", modifier = Modifier.clickable { examResult = "fail"; examDate = "" })
                        if (examResult == "pass" && examDate.isNotBlank()) {
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { showExamDialog = true }) {
                                Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(Alerts.fmtDate(examDate), fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        Text("Login Credentials", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
        GTextField(9, username, { username = it }, "User Name")
        GTextField(
            10, password, { password = it }, "Password",
            visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = { TextButton(onClick = { showPass = !showPass }) { Text(if (showPass) "Hide" else "Show") } }
        )

        AttachRow(
            index = 11, label = "Admit Card (PDF)", uploadText = "Upload PDF", name = admitName, file = admitFile,
            onPick = { admitPicker.launch(arrayOf("application/pdf")) },
            onRemove = { admitFile = ""; admitName = "" }
        )
        AttachRow(
            index = 12, label = "Applicant's Copy (PDF)", uploadText = "Upload PDF", name = applicantName, file = applicantFile,
            onPick = { applicantPicker.launch(arrayOf("application/pdf")) },
            onRemove = { applicantFile = ""; applicantName = "" }
        )
        AttachRow(
            index = 13, label = "Job Circular (PDF)", uploadText = "Upload PDF", name = circName, file = circFile,
            onPick = { circPicker.launch(arrayOf("application/pdf")) },
            onRemove = { circFile = ""; circName = "" }
        )
        AttachRow(
            index = 14, label = "Payment Receipt (JPG / PNG)", uploadText = "Upload Image", name = receiptName, file = receiptFile,
            onPick = { receiptPicker.launch(arrayOf("image/jpeg", "image/png")) },
            onRemove = { receiptFile = ""; receiptName = "" }
        )

        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)

        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Jv3DButton(onClick = onCancel, filled = false, modifier = Modifier.weight(1f)) { Text("Cancel") }
            Jv3DButton(
                onClick = {
                    if (title.isBlank()) { error = "Job title is required"; return@Jv3DButton }
                    val candidate = job.copy(
                        deadline = deadline, deadlineTime = deadlineTime,
                        alertDate = alertDate, alertTime = alertTime
                    )
                    if (alertDate.isNotEmpty()) {
                        val a = Alerts.alertMillis(candidate)
                        val dl = Alerts.deadlineMillis(candidate)
                        if (a != null && dl != null && a >= dl) {
                            error = "The alert must be before the deadline"; return@Jv3DButton
                        }
                    }
                    onSave(
                        job.copy(
                            title = title.trim(), position = position.trim(), payGrade = payGrade.trim(),
                            vacancy = vacancy.trim(), appDate = appDate, fee = fee.trim(),
                            username = username.trim(), password = password,
                            admitFile = admitFile, admitName = admitName,
                            applicantFile = applicantFile, applicantName = applicantName,
                            circularFile = circFile, circularName = circName,
                            receiptFile = receiptFile, receiptName = receiptName,
                            deadline = deadline, deadlineTime = deadlineTime,
                            alertDate = alertDate, alertTime = alertTime,
                            examStatus = examStatus,
                            examTotal = examTotal.trim(), examRight = examRight.trim(),
                            examWrong = examWrong.trim(), examObtained = examObtained.trim(),
                            url = jobUrl.trim(),
                            examResult = if (examStatus == "appeared") examResult else "",
                            examDate = if (examStatus == "appeared" && examResult == "pass") examDate else ""
                        )
                    )
                },
                modifier = Modifier.weight(1f)
            ) { Text("Save") }
        }
    }

    if (showDate) DateDialog(onDate = { appDate = it }, onDismiss = { showDate = false })
    if (showExamDialog) {
        WrittenExamDialog(
            initial = examDate,
            onSubmit = { examDate = it; showExamDialog = false },
            onCancel = {
                if (examDate.isBlank()) examResult = ""
                showExamDialog = false
            }
        )
    }
    if (showDeadline) DateDialog(onDate = { deadline = it }, onDismiss = { showDeadline = false })
    if (showTime) TimeDialog(initial = deadlineTime, onTime = { deadlineTime = it }, onDismiss = { showTime = false })
    if (showAlert) {
        AlarmDialog(
            initialDate = alertDate.ifEmpty { defaultAlertDate },
            initialTime = alertTime.ifBlank { "09:00" },
            onSet = { d, t ->
                alertDate = d; alertTime = t
                showAlert = false
                requestNotifications()
            },
            onRemove = { alertDate = ""; showAlert = false },
            onDismiss = { showAlert = false }
        )
    }
}

/** Label + small rectangular number box, side by side. */
@Composable
private fun ExamNumberRow(index: Int, label: String, value: String, onChange: (String) -> Unit) {
    OutlineBox(Modifier.fillMaxWidth(), 12.dp) {
        Row(Modifier.padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            val on = LocalContentColor.current
            OutlinedTextField(
                value = value,
                onValueChange = { v -> onChange(v.filter { it.isDigit() || it == '.' }.take(7)) },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = on),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(6.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary, unfocusedBorderColor = MaterialTheme.colorScheme.outline, cursorColor = MaterialTheme.colorScheme.primary,
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent
                ),
                modifier = Modifier.width(88.dp).height(48.dp)
            )
        }
    }
}

/** Short dialog shown when "Pass" is tapped: pick the written exam date. */
@Composable
fun WrittenExamDialog(initial: String, onSubmit: (String) -> Unit, onCancel: () -> Unit) {
    val ctx = LocalContext.current
    var date by remember { mutableStateOf(initial) }
    var showPicker by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Written Exam Date") },
        text = {
            JvOutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.DateRange, contentDescription = "Calendar")
                Spacer(Modifier.width(8.dp))
                Text(if (date.isBlank()) "Select date" else Alerts.fmtDate(date))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (date.isBlank()) Toast.makeText(ctx, "Select the written exam date", Toast.LENGTH_SHORT).show()
                else onSubmit(date)
            }) { Text("Submit") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } }
    )
    if (showPicker) DateDialog(onDate = { date = it }, onDismiss = { showPicker = false })
}
