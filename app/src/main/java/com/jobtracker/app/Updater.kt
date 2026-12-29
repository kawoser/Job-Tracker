package com.jobtracker.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

data class ReleaseInfo(
    val tag: String,
    val name: String,
    val body: String,
    val publishedAt: String,
    val htmlUrl: String,
    val apkUrl: String,
    val apkName: String,
    val apkSize: Long,
    val versionCode: Int?
) {
    val cleanVersion: String get() = tag.trim().removePrefix("v").removePrefix("V")
}

data class UpdateUi(
    val checking: Boolean = false,
    val hasUpdate: Boolean = false,
    val latest: ReleaseInfo? = null,
    val message: String = "",
    val error: Boolean = false,
    val lastCheckedMs: Long = 0L,
    val dialogVisible: Boolean = false,
    val downloading: Boolean = false,
    val downloadFraction: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadError: String = "",
    val history: List<ReleaseInfo> = emptyList(),
    val historyLoading: Boolean = false,
    val historyError: String = ""
)

object Updater {
    private const val OWNER = "kawoser"
    private const val REPO = "Job-Tracker"
    private const val LATEST_API = "https://api.github.com/repos/$OWNER/$REPO/releases/latest"
    private const val RELEASES_API = "https://api.github.com/repos/$OWNER/$REPO/releases?per_page=20"
    const val RELEASES_PAGE = "https://github.com/$OWNER/$REPO/releases"

    private val VERSION_CODE_REGEX = Regex("""versionCode\s+(\d+)""", RegexOption.IGNORE_CASE)

    val flow = MutableStateFlow(UpdateUi())
    @Volatile var autoChecked = false

    private fun latestCache(ctx: Context) = File(ctx.filesDir, "update_latest.json")
    private fun historyCache(ctx: Context) = File(ctx.filesDir, "update_history.json")
    private fun apkDir(ctx: Context) = File(ctx.cacheDir, "updates").apply { mkdirs() }

    fun currentVersionName(ctx: Context): String = runCatching {
        val info = if (Build.VERSION.SDK_INT >= 33) {
            ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        }
        info.versionName ?: "3.3"
    }.getOrDefault("3.3")

    fun currentVersionCode(ctx: Context): Int = runCatching {
        val info = if (Build.VERSION.SDK_INT >= 33) {
            ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        }
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt()
        else {
            @Suppress("DEPRECATION")
            info.versionCode
        }
    }.getOrDefault(0)

    fun isOnline(ctx: Context): Boolean = runCatching {
        (ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).activeNetwork != null
    }.getOrDefault(false)

    /** Hydrates cached state once so Update Status & Update History show instantly before refreshing. */
    fun hydrateCache(ctx: Context) {
        val lastMs = Prefs.lastUpdateCheck(ctx)
        val cachedLatest = runCatching {
            val f = latestCache(ctx)
            if (f.exists()) parseRelease(JSONObject(f.readText())) else null
        }.getOrNull()
        val cachedHistory = runCatching {
            val f = historyCache(ctx)
            if (f.exists()) parseReleases(f.readText()) else emptyList()
        }.getOrDefault(emptyList())
        val localName = currentVersionName(ctx)
        val localCode = currentVersionCode(ctx)
        val hasNew = cachedLatest != null && isNewer(cachedLatest, localName, localCode)
        flow.update { cur ->
            if (cur.lastCheckedMs > 0L && cur.latest != null) cur
            else cur.copy(
                latest = cur.latest ?: cachedLatest,
                hasUpdate = if (cachedLatest != null) hasNew else cur.hasUpdate,
                lastCheckedMs = if (cur.lastCheckedMs == 0L) lastMs else cur.lastCheckedMs,
                history = if (cur.history.isEmpty()) cachedHistory else cur.history,
                message = if (cur.message.isEmpty() && cachedLatest != null) {
                    if (hasNew) "Update ${cachedLatest.tag} available" else "You're up to date (v$localName)"
                } else cur.message
            )
        }
    }

    /**
     * Checks GitHub Releases for a newer version.
     * When [fromSmartLaunch] is true, shows the update dialog ONLY if a newer version is found and stays quiet otherwise.
     */
    suspend fun checkForUpdates(ctx: Context, fromSmartLaunch: Boolean = false) {
        if (flow.value.checking) return
        if (!isOnline(ctx)) {
            if (!fromSmartLaunch) {
                flow.update {
                    it.copy(checking = false, error = true, message = "No internet connection")
                }
            }
            return
        }

        val localName = currentVersionName(ctx)
        val localCode = currentVersionCode(ctx)
        flow.update { it.copy(checking = true, error = false, message = "Checking for updates…") }

        val result = withContext(Dispatchers.IO) {
            runCatching {
                val body = httpGet(ctx, LATEST_API)
                val info = parseRelease(JSONObject(body))
                latestCache(ctx).writeText(body)
                info
            }
        }

        result.onSuccess { rel ->
            val now = System.currentTimeMillis()
            Prefs.setLastUpdateCheck(ctx, now)
            Prefs.setLastLatestTag(ctx, rel.tag)
            val newer = isNewer(rel, localName, localCode)
            flow.update {
                it.copy(
                    checking = false,
                    hasUpdate = newer,
                    latest = rel,
                    lastCheckedMs = now,
                    error = false,
                    message = if (newer) "New version ${rel.tag} is available" else "You're up to date (v$localName)",
                    dialogVisible = if (newer) true else it.dialogVisible
                )
            }
        }.onFailure { e ->
            if (fromSmartLaunch) {
                flow.update { it.copy(checking = false, message = it.message.takeIf { m -> m != "Checking for updates…" }.orEmpty()) }
            } else {
                flow.update {
                    it.copy(
                        checking = false,
                        error = true,
                        message = "Couldn't check for updates (${e.message ?: "network error"})"
                    )
                }
            }
        }
    }

    suspend fun loadHistory(ctx: Context, force: Boolean = false) {
        if (flow.value.historyLoading) return
        if (!force && flow.value.history.isNotEmpty()) return
        if (!isOnline(ctx)) {
            val cached = runCatching { parseReleases(historyCache(ctx).readText()) }.getOrDefault(emptyList())
            flow.update {
                it.copy(
                    history = cached.ifEmpty { it.history },
                    historyLoading = false,
                    historyError = if (cached.isEmpty() && it.history.isEmpty()) "No internet connection" else "Showing saved history"
                )
            }
            return
        }

        flow.update { it.copy(historyLoading = true, historyError = "") }
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val body = httpGet(ctx, RELEASES_API)
                val list = parseReleases(body)
                historyCache(ctx).writeText(body)
                list
            }
        }
        result.onSuccess { list ->
            flow.update { it.copy(history = list, historyLoading = false, historyError = "") }
        }.onFailure { e ->
            val cached = runCatching { parseReleases(historyCache(ctx).readText()) }.getOrDefault(emptyList())
            flow.update {
                it.copy(
                    history = cached.ifEmpty { it.history },
                    historyLoading = false,
                    historyError = (if (cached.isEmpty() && it.history.isEmpty()) "Couldn't load history" else "Showing saved history") +
                        " (${e.message ?: "error"})"
                )
            }
        }
    }

    fun dismissDialog() {
        flow.update { it.copy(dialogVisible = false, downloadError = "") }
    }

    fun showDialogFor(release: ReleaseInfo) {
        flow.update {
            it.copy(
                latest = release,
                dialogVisible = true,
                downloadError = ""
            )
        }
    }

    suspend fun downloadAndInstall(ctx: Context, release: ReleaseInfo) {
        if (flow.value.downloading) return
        if (release.apkUrl.isBlank()) {
            openExternalUrl(ctx, release.htmlUrl.ifBlank { RELEASES_PAGE })
            return
        }

        flow.update {
            it.copy(downloading = true, downloadFraction = 0f, downloadedBytes = 0L, totalBytes = release.apkSize, downloadError = "")
        }

        val result = withContext(Dispatchers.IO) {
            runCatching {
                val dir = apkDir(ctx)
                dir.listFiles()?.forEach { old -> if (old.extension == "apk") old.delete() }
                val fileName = release.apkName.ifBlank { "JobTracker-${release.tag}.apk" }
                val dest = File(dir, fileName)
                val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 30000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "JobTracker-Android/${currentVersionName(ctx)}")
                }
                try {
                    if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
                    val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.apkSize
                    var done = 0L
                    var lastEmit = 0L
                    conn.inputStream.use { input ->
                        dest.outputStream().use { out ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                out.write(buf, 0, n)
                                done += n
                                val now = System.currentTimeMillis()
                                if (now - lastEmit > 120L || done == total) {
                                    lastEmit = now
                                    val frac = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                                    flow.update { st ->
                                        st.copy(downloadFraction = frac, downloadedBytes = done, totalBytes = total)
                                    }
                                }
                            }
                        }
                    }
                    dest
                } finally {
                    conn.disconnect()
                }
            }
        }

        result.onSuccess { file ->
            flow.update { it.copy(downloading = false, downloadFraction = 1f) }
            installApk(ctx, file)
        }.onFailure { e ->
            flow.update {
                it.copy(downloading = false, downloadError = e.message ?: "Download failed")
            }
        }
    }

    fun installApk(ctx: Context, file: File) {
        if (!file.exists()) {
            Toast.makeText(ctx, "Downloaded APK not found", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ctx.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(ctx, "Allow installing apps from Job Tracker, then tap Install again", Toast.LENGTH_LONG).show()
            runCatching {
                val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${ctx.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.startActivity(i)
            }
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
        }.onFailure {
            Toast.makeText(ctx, "Could not launch installer", Toast.LENGTH_SHORT).show()
        }
    }

    fun openExternalUrl(ctx: Context, url: String) {
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            Toast.makeText(ctx, "Could not open link", Toast.LENGTH_SHORT).show()
        }
    }

    fun isNewer(remote: ReleaseInfo, localName: String, localCode: Int): Boolean {
        if (remote.versionCode != null && localCode > 0) {
            return remote.versionCode > localCode
        }
        return compareVersions(remote.cleanVersion, localName) > 0
    }

    private fun compareVersions(a: String, b: String): Int {
        val pa = a.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val pb = b.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val max = maxOf(pa.size, pb.size)
        for (i in 0 until max) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    private fun httpGet(ctx: Context, url: String): String {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "JobTracker-Android/${currentVersionName(ctx)}")
        }
        return try {
            val code = c.responseCode
            if (code == 404) error("No published release found")
            if (code == 403) error("GitHub rate limit reached")
            if (code != 200) error("Server returned $code")
            c.inputStream.bufferedReader().readText()
        } finally {
            c.disconnect()
        }
    }

    private fun parseReleases(json: String): List<ReleaseInfo> {
        val arr = JSONArray(json)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            if (o.optBoolean("draft", false)) return@mapNotNull null
            parseRelease(o)
        }
    }

    private fun parseRelease(o: JSONObject): ReleaseInfo {
        val tag = o.optString("tag_name")
        val body = o.optString("body")
        val assets = o.optJSONArray("assets")
        var apkUrl = ""
        var apkName = ""
        var apkSize = 0L
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val name = a.optString("name")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = a.optString("browser_download_url")
                    apkName = name
                    apkSize = a.optLong("size", 0L)
                    break
                }
            }
        }
        val code = VERSION_CODE_REGEX.find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return ReleaseInfo(
            tag = tag,
            name = o.optString("name").ifBlank { "Job Tracker $tag" },
            body = body.trim(),
            publishedAt = o.optString("published_at"),
            htmlUrl = o.optString("html_url").ifBlank { RELEASES_PAGE },
            apkUrl = apkUrl,
            apkName = apkName,
            apkSize = apkSize,
            versionCode = code
        )
    }

    fun formatDate(iso: String): String = runCatching {
        Instant.parse(iso).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault()))
    }.getOrDefault(iso.take(10))

    fun formatTimestamp(ms: Long): String {
        if (ms <= 0L) return "Never checked"
        return SimpleDateFormat("dd MMM yyyy · hh:mm a", Locale.getDefault()).format(Date(ms))
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) "%.1f MB".format(mb) else "${bytes / 1024} KB"
    }

    fun cleanNotes(raw: String): String = raw
        .replace("**", "")
        .replace("`", "")
        .trim()
}

/** Dialog shown when Smart Updates or manual "Check for updates" finds a new release. */
@Composable
fun UpdateAvailableDialog(onOpenInBrowser: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Updater.flow.collectAsState()
    val rel = state.latest ?: return
    if (!state.dialogVisible) return

    val cs = MaterialTheme.colorScheme
    val localName = remember { Updater.currentVersionName(ctx) }
    val sizeText = remember(rel.apkSize) { Updater.formatBytes(rel.apkSize) }
    val notes = remember(rel.body) { Updater.cleanNotes(rel.body) }
    val isNew = remember(rel.tag, rel.versionCode) {
        Updater.isNewer(rel, localName, Updater.currentVersionCode(ctx))
    }

    AlertDialog(
        onDismissRequest = { if (!state.downloading) Updater.dismissDialog() },
        icon = {
            Icon(
                PhIcons.CloudArrowDown,
                contentDescription = null,
                tint = cs.primary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (isNew) "Update Available" else rel.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (isNew) "v$localName → ${rel.tag}" else rel.tag,
                    fontSize = 13.sp,
                    color = cs.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (rel.publishedAt.isNotBlank() || sizeText.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(cs.primary.copy(alpha = 0.08f).compositeOver(cs.surface))
                            .border(1.dp, cs.primary.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            if (rel.publishedAt.isNotBlank()) "Released ${Updater.formatDate(rel.publishedAt)}" else rel.tag,
                            fontSize = 12.sp,
                            color = cs.onSurfaceVariant
                        )
                        if (sizeText.isNotEmpty()) {
                            Text(sizeText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = cs.primary)
                        }
                    }
                }
                if (notes.isNotEmpty()) {
                    Text(notes, fontSize = 13.sp, color = cs.onSurface, lineHeight = 19.sp)
                }
                if (state.downloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { state.downloadFraction },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                            color = cs.primary,
                            trackColor = cs.primary.copy(alpha = 0.16f)
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "Downloading… ${(state.downloadFraction * 100).toInt()}%",
                                fontSize = 12.sp,
                                color = cs.primary,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                listOf(
                                    Updater.formatBytes(state.downloadedBytes),
                                    Updater.formatBytes(state.totalBytes)
                                ).filter { it.isNotEmpty() }.joinToString(" / "),
                                fontSize = 11.sp,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                }
                if (state.downloadError.isNotEmpty()) {
                    Text(state.downloadError, fontSize = 12.sp, color = cs.error)
                }
            }
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                JvButton(
                    enabled = !state.downloading,
                    onClick = { scope.launch { Updater.downloadAndInstall(ctx, rel) } },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (state.downloading) "Downloading…" else if (rel.apkUrl.isNotBlank()) "Download & Update" else "Open Release")
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    JvOutlinedButton(
                        enabled = !state.downloading,
                        onClick = {
                            Updater.dismissDialog()
                            onOpenInBrowser(rel.htmlUrl.ifBlank { Updater.RELEASES_PAGE })
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Release Page", maxLines = 1, fontSize = 13.sp) }
                    JvOutlinedButton(
                        enabled = !state.downloading,
                        onClick = { Updater.dismissDialog() },
                        modifier = Modifier.weight(1f)
                    ) { Text("Later", maxLines = 1, fontSize = 13.sp) }
                }
            }
        }
    )
}
