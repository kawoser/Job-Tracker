package com.jobtracker.app

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** A finished download that is listed on the Downloads page. */
class DownloadItem(
    val id: String, val name: String, val mime: String, val uri: String,
    /** Only set on Android 9 and older, where the file lives in the app's own Downloads folder. */
    val path: String, val size: Long, val time: Long
)

/** A download that is still running (shown with a progress bar and in the status bar). */
class ActiveDownload(val id: String, firstName: String) {
    var name by mutableStateOf(firstName)
    var done by mutableLongStateOf(0L)
    var total by mutableLongStateOf(-1L)
    @Volatile var cancelled = false
    private var raw = 0L
    private var lastUi = 0L

    fun add(n: Int) {
        raw += n
        val now = SystemClock.elapsedRealtime()
        if (now - lastUi > 150) { lastUi = now; done = raw }
    }

    fun finish() { done = raw }
}

private class Sink(val out: OutputStream, val finish: (Long) -> DownloadItem?, val abort: () -> Unit)
private class CancelledException : IOException("cancelled")

/**
 * Everything the browser downloads goes through here: a progress notification in the status bar while it runs,
 * a copy in the phone's Downloads folder, a "Download complete" notification and an entry on the Downloads page.
 */
object Downloads {
    val items = mutableStateListOf<DownloadItem>()
    val active = mutableStateListOf<ActiveDownload>()

    const val NOTIF_ID = 4201
    private const val CH_PROGRESS = "dl_progress"
    private const val CH_DONE = "dl_done"
    private var doneSeq = 4300
    private var lastPush = 0L
    private var inited = false
    private lateinit var app: Context
    private val main = Handler(Looper.getMainLooper())

    fun init(ctx: Context) {
        if (inited) return
        app = ctx.applicationContext
        inited = true
        load()
    }

    // ---------------------------------------------------------------- list storage

    private fun listFile() = File(app.filesDir, "browser_downloads.json")

    private fun load() {
        items.clear()
        val f = listFile()
        if (!f.exists()) return
        try {
            val arr = JSONArray(f.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                items.add(
                    DownloadItem(
                        o.optString("id"), o.optString("name"), o.optString("mime"), o.optString("uri"),
                        o.optString("path"), o.optLong("size"), o.optLong("time")
                    )
                )
            }
        } catch (e: Exception) {
        }
    }

    private fun save() {
        val arr = JSONArray()
        items.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("name", it.name).put("mime", it.mime).put("uri", it.uri)
                    .put("path", it.path).put("size", it.size).put("time", it.time)
            )
        }
        try { listFile().writeText(arr.toString()) } catch (e: Exception) { }
    }

    fun removeFromList(item: DownloadItem) { items.remove(item); save() }

    fun restoreToList(item: DownloadItem, index: Int) {
        if (items.any { it.id == item.id }) return
        items.add(index.coerceIn(0, items.size), item)
        save()
    }

    /** Deletes the real file (after the Undo time has passed). */
    fun deleteFile(item: DownloadItem) {
        Thread {
            runCatching {
                if (item.path.isNotEmpty()) File(item.path).delete()
                else app.contentResolver.delete(Uri.parse(item.uri), null, null)
            }
        }.start()
    }

    fun exists(item: DownloadItem): Boolean = try {
        if (item.path.isNotEmpty()) File(item.path).exists()
        else app.contentResolver.openFileDescriptor(Uri.parse(item.uri), "r")?.use { true } ?: false
    } catch (e: Exception) {
        false
    }

    /** Drops list entries whose file was deleted outside the app. */
    suspend fun prune() {
        val snapshot = items.toList()
        val gone = withContext(Dispatchers.IO) { snapshot.filter { !exists(it) } }
        if (gone.isNotEmpty()) {
            items.removeAll(gone.toSet())
            save()
        }
    }

    // ---------------------------------------------------------------- opening

    /** Opens a downloaded file through the app chooser, so the person picks the app. */
    fun open(item: DownloadItem) {
        if (!exists(item)) {
            toast("This file no longer exists")
            main.post { removeFromList(item) }
            return
        }
        val uri = Uri.parse(item.uri)
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, item.mime.ifBlank { "*/*" })
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        view.clipData = ClipData.newRawUri("", uri)
        val chooser = Intent.createChooser(view, "Open with")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        chooser.clipData = ClipData.newRawUri("", uri)
        try { app.startActivity(chooser) } catch (e: Exception) { toast("No app found to open this file") }
    }

    private fun toast(msg: String) { main.post { Toast.makeText(app, msg, Toast.LENGTH_SHORT).show() } }

    // ---------------------------------------------------------------- formatting

    fun fmtSize(b: Long): String = when {
        b < 0 -> "—"
        b < 1024 -> "$b B"
        b < 1024L * 1024 -> String.format(Locale.US, "%.0f KB", b / 1024.0)
        b < 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", b / (1024.0 * 1024))
        else -> String.format(Locale.US, "%.2f GB", b / (1024.0 * 1024 * 1024))
    }

    fun fmtTime(t: Long): String = SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(t))

    fun cleanName(raw: String?, mime: String): String {
        var n = (raw ?: "").trim().substringAfterLast('/').substringAfterLast('\\')
        n = n.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_").trim().trim('.')
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: ""
        if (n.isBlank()) n = "download_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        if (!n.contains('.') && ext.isNotEmpty()) n += ".$ext"
        return n.take(120)
    }

    // ---------------------------------------------------------------- writing files

    private fun openSink(name: String, mime: String): Sink? {
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                val res = app.contentResolver
                val cv = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = res.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: return null
                val out = res.openOutputStream(uri)
                if (out == null) { res.delete(uri, null, null); return null }
                Sink(
                    out,
                    { size ->
                        val ready = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                        res.update(uri, ready, null, null)
                        var shown = name
                        res.query(uri, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)?.use { c ->
                            if (c.moveToFirst()) c.getString(0)?.let { shown = it }
                        }
                        DownloadItem(UUID.randomUUID().toString(), shown, mime, uri.toString(), "", size, System.currentTimeMillis())
                    },
                    { runCatching { out.close() }; runCatching { res.delete(uri, null, null) } }
                )
            } else {
                val dir = app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return null
                dir.mkdirs()
                val base = name.substringBeforeLast('.', name)
                val ext = if (name.contains('.')) "." + name.substringAfterLast('.') else ""
                var f = File(dir, name)
                var i = 1
                while (f.exists()) { f = File(dir, "$base ($i)$ext"); i++ }
                val target = f
                Sink(
                    FileOutputStream(target),
                    { size ->
                        DownloadItem(
                            UUID.randomUUID().toString(), target.name, mime,
                            FileProvider.getUriForFile(app, app.packageName + ".fileprovider", target).toString(),
                            target.absolutePath, size, System.currentTimeMillis()
                        )
                    },
                    { runCatching { target.delete() } }
                )
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Saves a file that the page produced itself (blob / data URL). Returns null if it could not be written. */
    private fun pdfName(n: String) = n.replace(Regex("\\.(html?|bin|pdf)$", RegexOption.IGNORE_CASE), "") + ".pdf"

    fun saveBytes(rawBytes: ByteArray, rawName: String, rawMime: String): DownloadItem? {
        val bytes = rawBytes
        val isPdf = bytes.size > 4 && String(bytes, 0, 4) == "%PDF"
        val name = if (isPdf) pdfName(rawName) else rawName
        val mime = if (isPdf) "application/pdf" else rawMime
        val sink = openSink(name, mime) ?: return null
        return try {
            sink.out.write(bytes)
            sink.out.close()
            sink.finish(bytes.size.toLong())?.also { complete(it) }
        } catch (e: Exception) {
            sink.abort()
            null
        }
    }

    private fun complete(item: DownloadItem) {
        main.post {
            items.add(0, item)
            save()
            notifyDone(item)
        }
    }

    // ---------------------------------------------------------------- network downloads

    /** Starts a normal web download with a progress notification. Works with logged-in sessions (cookies). */
    fun startHttp(url: String, ua: String?, contentDisposition: String?, mime: String?, referer: String?, post: String? = null) {
        val ad = ActiveDownload(UUID.randomUUID().toString(), cleanName(URLUtil.guessFileName(url, contentDisposition, mime), mime ?: ""))
        main.post {
            active.add(ad)
            if (active.size == 1) startService()
            pushProgress(true)
            Toast.makeText(app, "Downloading ${ad.name}", Toast.LENGTH_SHORT).show()
        }
        Thread { runHttp(ad, url, ua, contentDisposition, mime, referer, post) }.start()
    }

    fun cancel(a: ActiveDownload) { a.cancelled = true }

    private fun connect(start: String, ua: String?, referer: String?, post: String? = null): HttpURLConnection {
        var url = start
        for (i in 0..6) {
            val c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 30_000
            c.readTimeout = 30_000
            if (!ua.isNullOrBlank()) c.setRequestProperty("User-Agent", ua)
            if (!referer.isNullOrBlank()) c.setRequestProperty("Referer", referer)
            CookieManager.getInstance().getCookie(url)?.let { c.setRequestProperty("Cookie", it) }
            if (i == 0 && post != null) {
                c.requestMethod = "POST"; c.doOutput = true
                c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                c.outputStream.use { it.write(post.toByteArray()) }
            }
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location")
                c.disconnect()
                if (loc.isNullOrBlank()) throw IOException("Bad redirect")
                url = URL(URL(url), loc).toString()
                continue
            }
            if (code !in 200..299) { c.disconnect(); throw IOException("Server returned $code") }
            return c
        }
        throw IOException("Too many redirects")
    }

    private fun runHttp(ad: ActiveDownload, url: String, ua: String?, cd: String?, mime: String?, referer: String?, post: String? = null) {
        var sink: Sink? = null
        try {
            val c = connect(url, ua, referer, post)
            var type = c.contentType?.substringBefore(';')?.trim()?.takeIf { it.isNotBlank() }
                ?: mime?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
            val header = c.getHeaderField("Content-Disposition") ?: cd
            var name = cleanName(URLUtil.guessFileName(c.url.toString(), header, type), type)
            val body = c.inputStream.buffered()
            body.mark(8)
            val head = ByteArray(4); val got = body.read(head); body.reset()
            if (got == 4 && String(head) == "%PDF") {
                type = "application/pdf"; name = pdfName(name)
            } else if (type == "text/html" && listOfNotNull(mime, url, header).any { it.contains("pdf", true) }) {
                throw IOException("The site sent a web page, not a PDF. Reload the page and try again")
            }
            main.post { ad.name = name }
            ad.total = c.contentLengthLong
            val s = openSink(name, type) ?: throw IOException("Can't create the file")
            sink = s
            body.use { input ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    if (ad.cancelled) throw CancelledException()
                    val n = input.read(buf)
                    if (n < 0) break
                    s.out.write(buf, 0, n)
                    ad.add(n)
                    pushProgress(false)
                }
            }
            ad.finish()
            s.out.flush()
            s.out.close()
            val item = s.finish(ad.done)
            if (item != null) complete(item) else toast("Download failed")
        } catch (e: Exception) {
            sink?.abort?.invoke()
            if (!ad.cancelled) toast("Download failed: " + (e.message ?: "network error"))
            else toast("Download cancelled")
        } finally {
            main.post {
                active.remove(ad)
                if (active.isEmpty()) stopService() else pushProgress(true)
            }
        }
    }

    // ---------------------------------------------------------------- status bar notifications

    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_PROGRESS, "Downloads in progress", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_DONE, "Finished downloads", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        app, 1,
        Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun progressNotification(ctx: Context): Notification {
        val list = active.toList()
        var title = "Downloads"
        var text = "Finishing…"
        var pct = 0
        var indeterminate = true
        if (list.size == 1) {
            val a = list[0]
            title = "Downloading"
            text = a.name
            if (a.total > 0) { pct = (a.done * 100 / a.total).toInt().coerceIn(0, 100); indeterminate = false }
        } else if (list.size > 1) {
            title = "Downloading ${list.size} files"
            text = list.joinToString(", ") { it.name }
            if (list.all { it.total > 0 }) {
                pct = (list.sumOf { it.done } * 100 / list.sumOf { it.total }).toInt().coerceIn(0, 100)
                indeterminate = false
            }
        }
        return NotificationCompat.Builder(ctx, CH_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setProgress(100, pct, indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(PendingIntent.getActivity(
                ctx, 1,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            ))
            .build()
    }

    @SuppressLint("MissingPermission")
    private fun pushProgress(force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastPush < 500) return
        lastPush = now
        if (active.isEmpty()) return
        runCatching { NotificationManagerCompat.from(app).notify(NOTIF_ID, progressNotification(app)) }
    }

    private fun startService() {
        ensureChannels(app)
        runCatching { ContextCompat.startForegroundService(app, Intent(app, DownloadService::class.java)) }
    }

    private fun stopService() {
        runCatching { app.stopService(Intent(app, DownloadService::class.java)) }
        runCatching { NotificationManagerCompat.from(app).cancel(NOTIF_ID) }
    }

    @SuppressLint("MissingPermission")
    private fun notifyDone(item: DownloadItem) {
        ensureChannels(app)
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(Uri.parse(item.uri), item.mime.ifBlank { "*/*" })
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = PendingIntent.getActivity(app, item.id.hashCode(), view, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(app, CH_DONE)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Download complete")
            .setContentText(item.name)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { NotificationManagerCompat.from(app).notify(doneSeq++, n) }
    }
}

/** Keeps the app alive while a file downloads, so the progress stays in the status bar even if the app is closed. */
class DownloadService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Downloads.ensureChannels(this)
        val n = Downloads.progressNotification(this)
        if (Build.VERSION.SDK_INT >= 29) startForeground(Downloads.NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(Downloads.NOTIF_ID, n)
        if (Downloads.active.isEmpty()) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }
}
