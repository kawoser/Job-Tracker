package com.jobtracker.app

import android.app.Activity
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay

/**
 * The in-app browser page (dock tab 3). Real Chromium WebViews, a themed top bar with omnibox,
 * a tab strip, a bottom navigation bar, Teletalk auto-fill and "Save job" into the tracker.
 */
@Composable
fun BrowserPage(
    jobs: List<Job>,
    onExit: () -> Unit,
    onSaveJob: (title: String, url: String, linkedJobId: String?) -> Unit
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var showFind by remember { mutableStateOf(false) }
    var showLibrary by remember { mutableStateOf(false) }
    var showDownloads by remember { mutableStateOf(false) }
    var showProfile by remember { mutableStateOf(false) }
    var showApplications by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmFill by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        BrowserState.ensureTabs()
        BrowserState.loadBookmarks() // a Drive restore may have replaced the file
    }

    // Web pages' file pickers (photo / signature / PDF uploads) start an activity through this launcher
    var pending by remember { mutableStateOf<android.webkit.ValueCallback<Array<Uri>>?>(null) }
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        pending?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res.resultCode, res.data))
        pending = null
    }
    DisposableEffect(Unit) {
        BrowserState.visible = true
        BrowserState.resumeActive()
        BrowserState.chooserLauncher = { intent, cb ->
            pending?.onReceiveValue(null)
            pending = cb
            try { chooser.launch(intent) } catch (e: Exception) { cb.onReceiveValue(null); pending = null }
        }
        onDispose {
            BrowserState.visible = false
            BrowserState.chooserLauncher = null
            pending?.onReceiveValue(null)
            BrowserState.pauseAll()
            if (BrowserState.customView != null) BrowserState.exitFullscreen()
        }
    }

    val tab = BrowserState.active
    val fullscreen = BrowserState.customView
    BackHandler(enabled = fullscreen != null || showProfile || showLibrary || showDownloads || showFind || tab?.canGoBack == true) {
        when {
            fullscreen != null -> BrowserState.exitFullscreen()
            showProfile -> showProfile = false
            showLibrary -> showLibrary = false
            showDownloads -> showDownloads = false
            showFind -> { showFind = false; tab?.webView?.clearMatches() }
            else -> tab?.webView?.goBack()
        }
    }

    fun doFill() {
        val t = BrowserState.active ?: return
        if (!BrowserState.hasProfile()) {
            Toast.makeText(ctx, "Set up your applicant profile first", Toast.LENGTH_SHORT).show()
            showProfile = true
            return
        }
        if (t.url.isBlank()) { Toast.makeText(ctx, "Open an application page first", Toast.LENGTH_SHORT).show(); return }
        if (!BrowserState.isTeletalk(t.url)) confirmFill = true else BrowserState.autofill(t)
    }

    fun doSaveJob() {
        val t = BrowserState.active ?: return
        if (t.url.isBlank()) { Toast.makeText(ctx, "Open a job page first", Toast.LENGTH_SHORT).show(); return }
        onSaveJob(t.title.ifBlank { hostOf(t.url) }.trim().take(140), t.url, t.linkedJobId)
    }

    val barColor by animateColorAsState(cs.surfaceContainerHigh, tween(500), label = "bar")

    Box(Modifier.fillMaxSize().background(cs.background)) {
        Column(Modifier.fillMaxSize()) {
            // ------------------------------------------------ top bar
            Column(
                Modifier.fillMaxWidth().background(barColor)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = onExit, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Home, contentDescription = "Back to Job Tracker", tint = cs.primary)
                    }
                    Omnibox(tab, Modifier.weight(1f)) { text -> tab?.let { BrowserState.navigate(it, text) } }
                    IconButton(
                        onClick = { tab?.let { if (it.loading) it.webView.stopLoading() else if (it.url.isNotBlank()) it.webView.reload() } },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            if (tab?.loading == true) Icons.Default.Close else Icons.Default.Refresh,
                            contentDescription = "Reload", tint = cs.onSurface
                        )
                    }
                }
                TabStrip()
                ProgressLine(tab)
            }

            AnimatedVisibility(showFind) {
                FindBar(tab) { showFind = false; tab?.webView?.clearMatches() }
            }

            // ------------------------------------------------ page area
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = BrowserState.activeId,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(140)) },
                    label = "webTab"
                ) { id ->
                    val t = BrowserState.tabs.firstOrNull { it.id == id }
                    if (t != null) WebHost(t)
                }

                val cur = tab
                if (cur != null) {
                    androidx.compose.animation.AnimatedVisibility(visible = cur.error != null, enter = fadeIn(tween(220)), exit = fadeOut(tween(160))) {
                        ErrorPage(cur.error ?: "") { cur.error = null; cur.webView.reload() }
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = cur.url.isBlank() && cur.pendingUrl == null && cur.error == null,
                        enter = fadeIn(tween(260)), exit = fadeOut(tween(160))
                    ) {
                        StartPage(
                            jobs = jobs,
                            onOpen = { url, jobId -> cur.linkedJobId = jobId; BrowserState.navigate(cur, url) },
                            onEditProfile = { showProfile = true },
                            onApplications = { showApplications = true },
                            refreshKey = showProfile || showApplications
                        )
                    }
                }

                // Copy / Paste toolbar for selected page text, and the "download complete" banner
                val sel = BrowserState.selection
                if (sel != null && sel.tabId == BrowserState.activeId) SelectionBar(sel, Modifier.matchParentSize())
                SavedBanner(Modifier.align(Alignment.TopCenter))

                // Floating hints: auto-fill result, or "Teletalk page detected"
                val result = BrowserState.fillResult
                LaunchedEffect(result) {
                    if (result != null) { delay(7000); if (BrowserState.fillResult == result) BrowserState.fillResult = null }
                }
                val onTeletalk = tab != null && BrowserState.isTeletalk(tab.url) && tab.error == null
                Box(Modifier.align(Alignment.BottomCenter).padding(12.dp)) {
                    androidx.compose.animation.AnimatedVisibility(visible = result != null, enter = JvMotion.overlayEnter, exit = JvMotion.overlayExit) {
                        Surface(
                            shape = RoundedCornerShape(16.dp), color = cs.primaryContainer, contentColor = cs.onPrimaryContainer,
                            shadowElevation = 8.dp, modifier = Modifier.clickable { BrowserState.fillResult = null }
                        ) {
                            Text(result ?: "", fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = result == null && onTeletalk && tab?.loading == false,
                        enter = JvMotion.overlayEnter, exit = JvMotion.overlayExit
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp), color = cs.primary, contentColor = cs.onPrimary,
                            shadowElevation = 8.dp, modifier = Modifier.clickable { doFill() }
                        ) {
                            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(JvIcons.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Teletalk page · Auto-fill", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // ------------------------------------------------ bottom navigation bar
            Row(
                Modifier.fillMaxWidth().background(barColor).padding(horizontal = 6.dp, vertical = 4.dp).height(60.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BNavItem(Icons.Default.ArrowBack, "Back", tab?.canGoBack == true, Modifier.weight(1f)) { tab?.webView?.goBack() }
                BNavItem(Icons.Default.ArrowForward, "Forward", tab?.canGoForward == true, Modifier.weight(1f)) { tab?.webView?.goForward() }
                FillButton(
                    highlight = tab != null && BrowserState.isTeletalk(tab.url),
                    modifier = Modifier.weight(1.2f)
                ) { doFill() }
                BNavItem(Icons.Default.Add, "Save Job", true, Modifier.weight(1f)) { doSaveJob() }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    BNavItem(Icons.Default.MoreVert, "Menu", true, Modifier.fillMaxWidth()) { menuOpen = true }
                    BrowserMenu(
                        expanded = menuOpen, onDismiss = { menuOpen = false }, tab = tab,
                        onFind = { showFind = true },
                        onLibrary = { showLibrary = true },
                        onDownloads = { showDownloads = true },
                        onProfile = { showProfile = true },
                        onApplications = { showApplications = true }
                    )
                }
            }
        }

        // ---------------------------------------------------- overlays
        AnimatedVisibility(showLibrary, enter = JvMotion.overlayEnter, exit = JvMotion.overlayExit) {
            OverlaySurface {
                LibraryPanel(onClose = { showLibrary = false }, onOpen = { url ->
                    showLibrary = false
                    BrowserState.active?.let { BrowserState.navigate(it, url) }
                })
            }
        }
        AnimatedVisibility(showDownloads, enter = JvMotion.overlayEnter, exit = JvMotion.overlayExit) {
            OverlaySurface { DownloadsPanel(onClose = { showDownloads = false }) }
        }
        AnimatedVisibility(showProfile, enter = JvMotion.overlayEnter, exit = JvMotion.overlayExit) {
            OverlaySurface {
                ApplicantProfileScreen(
                    onClose = { showProfile = false },
                    onOpenApplications = { showProfile = false; showApplications = true }
                )
            }
        }
        AnimatedVisibility(showApplications, enter = JvMotion.overlayEnter, exit = JvMotion.overlayExit) {
            OverlaySurface {
                ApplicationsScreen(
                    onClose = { showApplications = false },
                    onOpenUrl = { url -> showApplications = false; BrowserState.active?.let { BrowserState.navigate(it, url) } }
                )
            }
        }
        if (fullscreen != null) FullscreenVideo(fullscreen)
    }

    WebDialogHost()

    if (confirmFill) {
        AlertDialog(
            onDismissRequest = { confirmFill = false },
            title = { Text("Not a Teletalk page") },
            text = { Text("This page isn't on teletalk.com.bd. Your personal details will be typed into any matching fields on ${hostOf(tab?.url ?: "")}. Continue only if you trust this site.") },
            confirmButton = {
                TextButton(onClick = { confirmFill = false; BrowserState.active?.let { BrowserState.autofill(it) } }) { Text("Fill anyway") }
            },
            dismissButton = { TextButton(onClick = { confirmFill = false }) { Text("Cancel") } }
        )
    }
}

// ============================================================ pieces

@Composable
private fun OverlaySurface(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
    ) { content() }
}

@Composable
private fun WebHost(tab: BrowserTab) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { c -> FrameLayout(c) },
        update = { frame ->
            val wv = tab.webView
            if (frame.childCount != 1 || frame.getChildAt(0) !== wv) {
                frame.removeAllViews()
                (wv.parent as? ViewGroup)?.removeView(wv)
                frame.addView(wv, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            }
        },
        onRelease = { it.removeAllViews() }
    )
}

/** Our own Copy / Paste toolbar: shown above (or below) the selected text of a web page. */
@Composable
private fun SelectionBar(sel: WebSelection, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val hasClip = remember(sel) { BrowserState.hasClipboardText() }
    val actions = buildList<Pair<String, String>> {
        if (sel.collapsed) {
            if (hasClip) add("Paste" to "paste")
            add("Select all" to "all")
        } else if (sel.editable) {
            add("Cut" to "cut")
            add("Copy" to "copy")
            if (hasClip) add("Paste" to "paste")
            add("Select all" to "all")
        } else {
            add("Copy" to "copy")
            add("Select all" to "all")
            add("Share" to "share")
            add("Search" to "search")
        }
    }
    BoxWithConstraints(modifier) {
        val maxW = constraints.maxWidth.toFloat()
        val maxH = constraints.maxHeight.toFloat()
        var size by remember { mutableStateOf(IntSize.Zero) }
        val gap = with(density) { 14.dp.toPx() }
        val margin = with(density) { 8.dp.toPx() }
        val cx = (sel.left + sel.right) / 2f
        val aboveY = sel.top - size.height - gap
        val rawY = if (aboveY >= margin) aboveY else sel.bottom + gap * 3.2f
        val y = rawY.coerceIn(margin, (maxH - size.height - margin).coerceAtLeast(margin))
        val x = (cx - size.width / 2f).coerceIn(margin, (maxW - size.width - margin).coerceAtLeast(margin))
        Surface(
            modifier = Modifier
                .onSizeChanged { size = it }
                .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                .graphicsLayer { alpha = if (size == IntSize.Zero) 0f else 1f },
            shape = RoundedCornerShape(26.dp), color = cs.surfaceContainerHigh, contentColor = cs.onSurface,
            shadowElevation = 10.dp, tonalElevation = 2.dp
        ) {
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                actions.forEachIndexed { i, (label, key) ->
                    if (i > 0) Box(Modifier.width(1.dp).height(18.dp).background(cs.outlineVariant))
                    Text(
                        label, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(20.dp))
                            .clickable { BrowserState.runSelection(key) }
                            .padding(horizontal = 14.dp, vertical = 11.dp)
                    )
                }
            }
        }
    }
}

/** "Download complete" card with an Open button, shown after a PDF or other file was saved. */
@Composable
private fun SavedBanner(modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val f = BrowserState.saved
    var last by remember { mutableStateOf<DownloadItem?>(null) }
    LaunchedEffect(f) {
        if (f != null) {
            last = f
            delay(9000)
            if (BrowserState.saved === f) BrowserState.saved = null
        }
    }
    Box(modifier.padding(10.dp)) {
        androidx.compose.animation.AnimatedVisibility(visible = f != null, enter = JvMotion.overlayEnter, exit = JvMotion.overlayExit) {
            val shown = f ?: last
            if (shown != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp), color = cs.primaryContainer, contentColor = cs.onPrimaryContainer,
                    shadowElevation = 8.dp
                ) {
                    Row(Modifier.padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.widthIn(max = 220.dp)) {
                            Text("Download complete", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(shown.name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(onClick = { BrowserState.saved = null; Downloads.open(shown) }) { Text("Open") }
                        IconButton(onClick = { BrowserState.saved = null }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Omnibox(tab: BrowserTab?, modifier: Modifier, onSubmit: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val fr = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var tfv by remember { mutableStateOf(TextFieldValue("")) }
    val url = tab?.url ?: ""
    val shape = RoundedCornerShape(21.dp)
    val borderAlpha by animateFloatAsState(if (focused) 0.8f else 0.25f, tween(220), label = "omniBorder")
    val bookmarked = BrowserState.bookmarks.any { it.url == url }
    val secure = url.startsWith("https://")
    val display = url.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')

    Row(
        modifier.height(42.dp).clip(shape)
            .background(cs.surfaceContainerHighest, shape)
            .border(1.dp, cs.primary.copy(alpha = borderAlpha), shape)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            when {
                url.isBlank() -> Icons.Default.Search
                secure -> Icons.Default.Lock
                else -> Icons.Default.Warning
            },
            contentDescription = if (secure) "Secure" else "Not secure",
            tint = if (url.isNotBlank() && !secure) cs.error else cs.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            BasicTextField(
                value = tfv,
                onValueChange = { tfv = it },
                singleLine = true,
                textStyle = TextStyle(color = cs.onSurface, fontSize = 14.sp),
                cursorBrush = SolidColor(cs.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, keyboardType = KeyboardType.Uri),
                keyboardActions = KeyboardActions(onGo = { onSubmit(tfv.text); focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().focusRequester(fr)
                    .onFocusChanged { st ->
                        if (st.isFocused && !focused) tfv = TextFieldValue(url, TextRange(0, url.length))
                        focused = st.isFocused
                    }
                    .graphicsLayer { alpha = if (focused) 1f else 0f }
            )
            if (!focused) {
                Text(
                    if (url.isBlank()) "Search or type URL" else display,
                    fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (url.isBlank()) cs.onSurfaceVariant else cs.onSurface,
                    modifier = Modifier.fillMaxWidth()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { fr.requestFocus() }
                )
            }
        }
        IconButton(onClick = { tab?.let { BrowserState.toggleBookmark(it) } }, modifier = Modifier.size(34.dp)) {
            Icon(
                Icons.Default.Star, contentDescription = "Bookmark",
                tint = if (bookmarked) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun TabStrip() {
    val cs = MaterialTheme.colorScheme
    val state = rememberLazyListState()
    val activeIdx = BrowserState.tabs.indexOfFirst { it.id == BrowserState.activeId }
    LaunchedEffect(activeIdx, BrowserState.tabs.size) { if (activeIdx >= 0) state.animateScrollToItem(activeIdx) }
    LazyRow(
        state = state,
        modifier = Modifier.fillMaxWidth().height(40.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(BrowserState.tabs, key = { it.id }) { t ->
            TabChip(t, t.id == BrowserState.activeId, Modifier.animateItem())
        }
        item(key = "add") {
            Box(
                Modifier.animateItem().size(34.dp).clip(CircleShape).background(cs.primary.copy(alpha = 0.14f), CircleShape)
                    .clickable { BrowserState.newTab() },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Default.Add, contentDescription = "New tab", tint = cs.primary, modifier = Modifier.size(20.dp)) }
        }
    }
}

@Composable
private fun TabChip(tab: BrowserTab, active: Boolean, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    val bg by animateColorAsState(if (active) cs.primaryContainer else cs.surfaceContainerHighest, tween(300), label = "chipBg")
    val fg by animateColorAsState(if (active) cs.onPrimaryContainer else cs.onSurfaceVariant, tween(300), label = "chipFg")
    Row(
        modifier.width(150.dp).height(34.dp).clip(shape).background(bg, shape)
            .border(1.dp, if (active) cs.primary.copy(alpha = 0.45f) else cs.outline.copy(alpha = 0.25f), shape)
            .clickable { BrowserState.select(tab.id) }
            .padding(start = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val icon = tab.favicon
        if (tab.loading) {
            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = cs.primary)
        } else if (icon != null) {
            Image(icon.asImageBitmap(), contentDescription = null, modifier = Modifier.size(16.dp))
        } else {
            Icon(JvIcons.Globe, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(6.dp))
        Text(
            if (tab.url.isBlank()) "New tab" else tab.title,
            fontSize = 12.sp, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        Box(
            Modifier.size(28.dp).clickable { BrowserState.closeTab(tab.id) },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Default.Close, contentDescription = "Close tab", tint = fg, modifier = Modifier.size(14.dp)) }
    }
}

@Composable
private fun ProgressLine(tab: BrowserTab?) {
    val cs = MaterialTheme.colorScheme
    val loading = tab?.loading == true
    val frac by animateFloatAsState((tab?.progress ?: 0) / 100f, tween(260, easing = LinearOutSlowInEasing), label = "progress")
    val sweep = rememberInfiniteTransition(label = "sweep")
    val x by sweep.animateFloat(0f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Restart), label = "sweepX")
    Box(Modifier.fillMaxWidth().height(3.dp)) {
        AnimatedVisibility(visible = loading, enter = fadeIn(tween(120)), exit = fadeOut(tween(300))) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier.fillMaxWidth(frac.coerceIn(0.04f, 1f)).fillMaxHeight()
                        .background(Brush.horizontalGradient(listOf(cs.primary, cs.tertiary)))
                )
                Box(
                    Modifier.fillMaxWidth(0.25f).fillMaxHeight()
                        .graphicsLayer { translationX = size.width * 4f * x - size.width * 0.5f; alpha = 0.45f }
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, Color.White, Color.Transparent)))
                )
            }
        }
    }
}

@Composable
private fun FindBar(tab: BrowserTab?, onClose: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var q by remember { mutableStateOf("") }
    var count by remember { mutableStateOf("") }
    LaunchedEffect(tab) {
        tab?.webView?.setFindListener { active, total, _ ->
            count = if (q.isBlank()) "" else if (total == 0) "0" else "${active + 1}/$total"
        }
    }
    Row(
        Modifier.fillMaxWidth().background(cs.surfaceContainer).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlineBox(Modifier.weight(1f), 20.dp) {
            BasicTextField(
                value = q,
                onValueChange = { q = it; if (it.isBlank()) tab?.webView?.clearMatches() else tab?.webView?.findAllAsync(it) },
                singleLine = true,
                textStyle = TextStyle(color = cs.onSurface, fontSize = 14.sp),
                cursorBrush = SolidColor(cs.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { tab?.webView?.findNext(true) }),
                decorationBox = { inner ->
                    Box(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        if (q.isEmpty()) Text("Find in page", color = cs.onSurfaceVariant, fontSize = 14.sp)
                        inner()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        Text(count, fontSize = 12.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp))
        IconButton(onClick = { tab?.webView?.findNext(false) }, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Previous match", modifier = Modifier.graphicsLayer { rotationZ = 90f })
        }
        IconButton(onClick = { tab?.webView?.findNext(true) }, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Default.ArrowForward, contentDescription = "Next match", modifier = Modifier.graphicsLayer { rotationZ = 90f })
        }
        IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.Close, contentDescription = "Close find") }
    }
}

@Composable
private fun BNavItem(icon: ImageVector, label: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.88f else 1f, tween(JvMotion.PressFeedback), label = "navPress")
    val tint by animateColorAsState(if (enabled) cs.onSurface else cs.onSurface.copy(alpha = 0.32f), tween(200), label = "navTint")
    Column(
        modifier.fillMaxHeight().graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp))
        Text(label, fontSize = 10.sp, color = tint, maxLines = 1)
    }
}

/** The centre button: gradient bolt that pulses on Teletalk pages. */
@Composable
private fun FillButton(highlight: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, tween(JvMotion.PressFeedback), label = "fillPress")
    val inf = rememberInfiniteTransition(label = "pulse")
    val pulse by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearOutSlowInEasing), RepeatMode.Restart), label = "pulseV")
    Column(
        modifier.fillMaxHeight().clickable(interactionSource = source, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (highlight) {
                Box(
                    Modifier.size(38.dp)
                        .graphicsLayer { scaleX = 1f + 0.5f * pulse; scaleY = 1f + 0.5f * pulse; alpha = (1f - pulse) * 0.5f }
                        .background(cs.primary, CircleShape)
                )
            }
            Box(
                Modifier.size(38.dp).graphicsLayer { scaleX = scale; scaleY = scale }
                    .background(Brush.linearGradient(listOf(cs.primary, cs.tertiary)), CircleShape),
                contentAlignment = Alignment.Center
            ) { Icon(JvIcons.Bolt, contentDescription = "Auto-fill", tint = cs.onPrimary, modifier = Modifier.size(22.dp)) }
        }
        Text("Auto-fill", fontSize = 10.sp, color = cs.primary, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MItem(text: String, enabled: Boolean = true, onDismiss: () -> Unit, action: () -> Unit) {
    DropdownMenuItem(text = { Text(text) }, enabled = enabled, onClick = { onDismiss(); action() })
}

@Composable
private fun BrowserMenu(
    expanded: Boolean, onDismiss: () -> Unit, tab: BrowserTab?,
    onFind: () -> Unit, onLibrary: () -> Unit, onDownloads: () -> Unit, onProfile: () -> Unit, onApplications: () -> Unit
) {
    val bookmarked = tab != null && BrowserState.bookmarks.any { it.url == tab.url }
    val hasPage = tab?.url?.isNotBlank() == true
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        MItem("New tab", true, onDismiss) { BrowserState.newTab() }
        MItem(if (bookmarked) "Remove bookmark" else "Bookmark this page", hasPage, onDismiss) { tab?.let { BrowserState.toggleBookmark(it) } }
        MItem("Bookmarks & history", true, onDismiss) { onLibrary() }
        MItem("Find in page", hasPage, onDismiss) { onFind() }
        MItem(if (tab?.desktop == true) "✓ Desktop site" else "Desktop site", tab != null, onDismiss) { tab?.let { BrowserState.toggleDesktop(it) } }
        MItem("Share page", hasPage, onDismiss) { tab?.let { BrowserState.shareText(it.url) } }
        MItem("Downloads", true, onDismiss) { onDownloads() }
        MItem("Open in another browser", hasPage, onDismiss) { tab?.let { BrowserState.openExternal(it.url) } }
        HorizontalDivider()
        MItem("Applicant profiles (Auto-fill)", true, onDismiss) { onProfile() }
        MItem("Applications tracker", true, onDismiss) { onApplications() }
        MItem("Clear browsing data", true, onDismiss) { BrowserState.clearBrowsingData() }
        MItem("Close all tabs", true, onDismiss) { BrowserState.closeAll() }
    }
}

@Composable
private fun ErrorPage(message: String, onRetry: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().background(cs.background)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.Warning, contentDescription = null, tint = cs.error, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(12.dp))
        Text("Can't open this page", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(message, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, fontSize = 14.sp)
        Spacer(Modifier.height(18.dp))
        JvButton(onClick = onRetry) { Text("Try again") }
    }
}

// ============================================================ start page

@Composable
private fun Stagger(index: Int, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(70L * index); shown = true }
    AnimatedVisibility(
        visible = shown,
        enter = fadeIn(tween(360)) + slideInVertically(tween(360)) { it / 6 }
    ) { content() }
}

@Composable
private fun StartPage(
    jobs: List<Job>, onOpen: (String, String?) -> Unit, onEditProfile: () -> Unit,
    onApplications: () -> Unit, refreshKey: Boolean
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var all by remember { mutableStateOf(ApplicantStore.All(null, emptyList())) }
    LaunchedEffect(refreshKey) {
        all = withContext(Dispatchers.IO) { ApplicantStore.loadAll(ctx) }
    }
    val active = all.recs.firstOrNull { it.id == all.activeId }
    val profileInfo = if (active == null) "No applicant profile yet" else {
        val imgs = listOfNotNull(active.data.photo, active.data.signature).size
        "${ApplicantStore.displayName(active.data)} · ${ApplicantStore.filledCount(active.data)} fields · $imgs/2 images"
    }
    val withLinks = jobs.filter { it.url.isNotBlank() }.sortedByDescending { it.deadline }.take(8)
    var n = 0
    Column(
        Modifier.fillMaxSize().background(cs.background).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Stagger(n++) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).background(Brush.linearGradient(listOf(cs.primary, cs.tertiary)), CircleShape),
                    contentAlignment = Alignment.Center
                ) { Icon(JvIcons.Globe, contentDescription = null, tint = cs.onPrimary, modifier = Modifier.size(26.dp)) }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Job Browser", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("Apply, auto-fill and save jobs in one place", fontSize = 12.sp, color = cs.onSurfaceVariant)
                }
            }
        }
        Stagger(n++) {
            GBox(0, Modifier.fillMaxWidth(), onClick = { onOpen(BrowserState.TELETALK_HOME, null) }) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Teletalk Jobs", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text("alljobs.teletalk.com.bd", fontSize = 12.sp, color = cs.onSurfaceVariant)
                    }
                    Icon(Icons.Default.ArrowForward, contentDescription = null, tint = cs.primary)
                }
            }
        }
        Stagger(n++) {
            GBox(1, Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(JvIcons.Bolt, contentDescription = null, tint = cs.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Teletalk Auto-fill", fontWeight = FontWeight.SemiBold)
                        Text(profileInfo, fontSize = 12.sp, color = cs.onSurfaceVariant)
                    }
                    JvOutlinedButton(onClick = onEditProfile) { Text("Profiles") }
                }
            }
        }
        Stagger(n++) {
            GBox(2, Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (all.recs.size > 1) {
                        val names = all.recs.map { ApplicantStore.displayName(it.data) }
                        DropdownField("Auto-fill profile", active?.let { ApplicantStore.displayName(it.data) } ?: "", names, 0) { picked ->
                            val r = all.recs.getOrNull(names.indexOf(picked))
                            if (r != null) {
                                all = ApplicantStore.All(r.id, all.recs)
                                ApplicantStore.saveAll(ctx, all)
                            }
                        }
                    }
                    JvOutlinedButton(onClick = onApplications) { Text("Applications tracker") }
                }
            }
        }
        if (withLinks.isNotEmpty()) {
            Stagger(n++) { Text("Your saved jobs", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp)) }
            withLinks.forEachIndexed { i, j ->
                Stagger(n++) {
                    GBox(i + 2, Modifier.fillMaxWidth(), onClick = { onOpen(j.url, j.id) }) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(j.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOf(j.position, hostOf(j.url)).filter { it.isNotBlank() }.joinToString(" · "),
                                fontSize = 12.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        if (BrowserState.bookmarks.isNotEmpty()) {
            Stagger(n++) { Text("Bookmarks", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp)) }
            BrowserState.bookmarks.take(6).forEachIndexed { i, b ->
                Stagger(n++) {
                    GBox(i + 3, Modifier.fillMaxWidth(), onClick = { onOpen(b.url, null) }) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(b.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(hostOf(b.url), fontSize = 12.sp, color = cs.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

// ============================================================ library (bookmarks + history)

@Composable
private fun LibraryPanel(onClose: () -> Unit, onOpen: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var tabIdx by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
            Text("Bookmarks & History", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (tabIdx == 1 && BrowserState.history.isNotEmpty()) {
                TextButton(onClick = { BrowserState.clearHistory() }) { Text("Clear") }
            }
        }
        TabRow(selectedTabIndex = tabIdx, containerColor = Color.Transparent, contentColor = cs.primary) {
            Tab(selected = tabIdx == 0, onClick = { tabIdx = 0 }, text = { Text("Bookmarks") })
            Tab(selected = tabIdx == 1, onClick = { tabIdx = 1 }, text = { Text("History") })
        }
        Spacer(Modifier.height(8.dp))
        if (tabIdx == 0) {
            if (BrowserState.bookmarks.isEmpty()) Text("No bookmarks yet. Tap the star in the address bar.", color = cs.onSurfaceVariant, modifier = Modifier.padding(16.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BrowserState.bookmarks.toList(), key = { it.url }) { b ->
                    GBox(0, Modifier.fillMaxWidth(), onClick = { onOpen(b.url) }) {
                        Row(Modifier.padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(b.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(b.url, fontSize = 11.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { BrowserState.removeBookmark(b) }) { Icon(Icons.Default.Delete, contentDescription = "Remove") }
                        }
                    }
                }
            }
        } else {
            if (BrowserState.history.isEmpty()) Text("Nothing here yet.", color = cs.onSurfaceVariant, modifier = Modifier.padding(16.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BrowserState.history.toList()) { h ->
                    GBox(1, Modifier.fillMaxWidth(), onClick = { onOpen(h.url) }) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(h.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(h.url, fontSize = 11.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

// ============================================================ fullscreen video + page dialogs

@Composable
private fun FullscreenVideo(view: android.view.View) {
    val ctx = LocalContext.current
    DisposableEffect(view) {
        val act = ctx.findActivity()
        val ctrl = act?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        ctrl?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctrl?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { ctrl?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                FrameLayout(c).apply {
                    (view.parent as? ViewGroup)?.removeView(view)
                    addView(view, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                }
            },
            onRelease = { it.removeAllViews() }
        )
    }
}

@Composable
private fun WebDialogHost() {
    val d = BrowserState.dialog ?: return
    fun close() { BrowserState.dialog = null }
    when (d) {
        is WebDialog.Alert -> AlertDialog(
            onDismissRequest = { d.result.confirm(); close() },
            text = { Text(d.message) },
            confirmButton = { TextButton(onClick = { d.result.confirm(); close() }) { Text("OK") } }
        )
        is WebDialog.Confirm -> AlertDialog(
            onDismissRequest = { d.result.cancel(); close() },
            text = { Text(d.message) },
            confirmButton = { TextButton(onClick = { d.result.confirm(); close() }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { d.result.cancel(); close() }) { Text("Cancel") } }
        )
        is WebDialog.Prompt -> {
            var text by remember(d) { mutableStateOf(d.default) }
            AlertDialog(
                onDismissRequest = { d.result.cancel(); close() },
                title = { Text(d.message) },
                text = { GTextField(0, text, { text = it }, "") },
                confirmButton = { TextButton(onClick = { d.result.confirm(text); close() }) { Text("OK") } },
                dismissButton = { TextButton(onClick = { d.result.cancel(); close() }) { Text("Cancel") } }
            )
        }
        is WebDialog.Ssl -> AlertDialog(
            onDismissRequest = { d.handler.cancel(); close() },
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Connection isn't private") },
            text = { Text("${hostOf(d.url)}\n\n${d.message}\n\nProceeding is unsafe: don't enter passwords or payment details unless you trust this site.") },
            confirmButton = { TextButton(onClick = { d.handler.cancel(); close() }) { Text("Go back") } },
            dismissButton = { TextButton(onClick = { d.handler.proceed(); close() }) { Text("Proceed anyway", color = MaterialTheme.colorScheme.error) } }
        )
        is WebDialog.Link -> AlertDialog(
            onDismissRequest = { close() },
            title = { Text(if (d.isImage) "Image" else "Link", fontSize = 16.sp) },
            text = {
                Column {
                    Text(d.url, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { BrowserState.newTab(d.url); close() }) { Text("Open in new tab") }
                    if (d.isImage) {
                        TextButton(onClick = { BrowserState.download(d.url, null, null, null); close() }) { Text("Download image") }
                    }
                    TextButton(onClick = { BrowserState.copyText(d.url); close() }) { Text("Copy link") }
                    TextButton(onClick = { BrowserState.shareText(d.url); close() }) { Text("Share") }
                }
            },
            confirmButton = { TextButton(onClick = { close() }) { Text("Close") } }
        )
    }
}
