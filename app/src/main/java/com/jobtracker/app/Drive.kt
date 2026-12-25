package com.jobtracker.app

import android.content.Context
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential
import com.google.api.client.googleapis.media.MediaHttpDownloaderProgressListener
import com.google.api.client.googleapis.media.MediaHttpUploaderProgressListener
import com.google.api.client.http.FileContent
import com.google.api.client.http.HttpRequestInitializer
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.drive.Drive
import com.google.api.services.drive.DriveScopes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import com.google.api.services.drive.model.File as DriveFile

private data class UpJob(val file: File, val remoteId: String?, val md5: String)
private data class DownJob(val remote: DriveFile, val target: File, val size: Long)

/**
 * The app's own record of what is already on Drive (name -> checksum, size, Drive id), kept per Google account.
 * A file whose checksum matches this record (and still exists on Drive) is skipped, even if Drive does not
 * report a checksum for it.
 */
private class Manifest(ctx: Context, private val account: String) {
    class Entry(val md5: String, val size: Long, val id: String)

    private val file = File(ctx.filesDir, "sync_manifest.json")
    val map = ConcurrentHashMap<String, Entry>()

    init {
        runCatching {
            if (file.exists()) {
                val root = JSONObject(file.readText())
                if (root.optString("account") == account) {
                    val files = root.getJSONObject("files")
                    files.keys().forEach { k ->
                        val o = files.getJSONObject(k)
                        map[k] = Entry(o.getString("m"), o.getLong("s"), o.getString("i"))
                    }
                }
            }
        }
    }

    fun put(name: String, md5: String, size: Long, id: String) { map[name] = Entry(md5, size, id) }
    fun remove(name: String) { map.remove(name) }

    @Synchronized
    fun save() {
        runCatching {
            val files = JSONObject()
            map.forEach { (k, e) ->
                files.put(k, JSONObject().put("m", e.md5).put("s", e.size).put("i", e.id))
            }
            file.writeText(JSONObject().put("account", account).put("files", files).toString())
        }
    }
}

/** Counts finished bytes / files across the parallel transfers and publishes them to SyncState. */
private class Tracker(private val totalBytes: Long, private val totalFiles: Int) {
    private val bytes = AtomicLong(0)
    private val files = AtomicInteger(0)

    fun addBytes(n: Long) {
        if (n != 0L) bytes.addAndGet(n)
        push("")
    }

    fun fileDone(name: String) {
        files.incrementAndGet()
        push(name)
    }

    private fun push(name: String) {
        val frac = if (totalBytes > 0) bytes.get().toFloat() / totalBytes
        else files.get().toFloat() / maxOf(1, totalFiles)
        SyncState.set {
            it.copy(
                fraction = maxOf(it.fraction, frac.coerceIn(0f, 1f)),
                done = files.get(),
                current = if (name.isNotEmpty()) name else it.current
            )
        }
    }
}

/**
 * Google Drive backup in the hidden "appDataFolder" (invisible in the Drive app, readable only by JobTracker).
 *
 * Speed-ups in 1.9: unchanged files are skipped by MD5 checksum, 4 files transfer at once, small files use
 * single-request direct transfer, big files use 4 MB chunks, failed transfers retry, and nothing is compressed.
 */
object DriveBackup {
    private const val APP = "appDataFolder"
    private const val PARALLEL = 4
    private const val DIRECT_LIMIT = 4L * 1024 * 1024
    private const val CHUNK = 4 * 1024 * 1024

    private fun service(ctx: Context, acct: GoogleSignInAccount): Drive {
        val cred = GoogleAccountCredential.usingOAuth2(ctx, listOf(DriveScopes.DRIVE_APPDATA, DriveScopes.DRIVE_FILE))
        cred.selectedAccount = acct.account
        val init = HttpRequestInitializer { req ->
            cred.initialize(req)
            req.setConnectTimeout(30_000)
            req.setReadTimeout(120_000)
        }
        return Drive.Builder(NetHttpTransport(), GsonFactory.getDefaultInstance(), init)
            .setApplicationName("Job Tracker")
            .build()
    }

    private fun appFiles(d: Drive): List<DriveFile> {
        val out = mutableListOf<DriveFile>()
        var token: String? = null
        do {
            val r = d.files().list()
                .setSpaces(APP)
                .setFields("nextPageToken, files(id,name,md5Checksum,size)")
                .setPageSize(1000)
                .setPageToken(token)
                .execute()
            r.files?.let { out.addAll(it) }
            token = r.nextPageToken
        } while (token != null)
        return out
    }

    private fun md5(f: File): String {
        val md = MessageDigest.getInstance("MD5")
        f.inputStream().buffered(1 shl 16).use { ins ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private suspend fun <T> parallel(items: List<T>, block: suspend (T) -> Unit) {
        if (items.isEmpty()) return
        coroutineScope {
            val gate = Semaphore(PARALLEL)
            items.map { item -> async(Dispatchers.IO) { gate.withPermit { block(item) } } }.awaitAll()
        }
    }

    private suspend fun <T> retrying(block: () -> T): T {
        var last: Exception? = null
        for (attempt in 1..3) {
            try {
                return block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                last = e
                if (attempt < 3) delay(700L * attempt)
            }
        }
        throw last ?: IllegalStateException("Transfer failed")
    }

    private fun uploadOne(d: Drive, job: UpJob, t: Tracker, mf: Manifest) {
        val file = job.file
        val remoteId = job.remoteId
        val size = maxOf(file.length(), 1L)
        var counted = 0L
        val content = FileContent(Store.mimeOf(file.name), file)
        val req = if (remoteId != null) {
            d.files().update(remoteId, DriveFile(), content).setFields("id")
        } else {
            val meta = DriveFile().apply {
                name = file.name
                parents = listOf(APP)
            }
            d.files().create(meta, content).setFields("id")
        }
        val up = req.mediaHttpUploader
        if (size <= DIRECT_LIMIT) {
            up.setDirectUploadEnabled(true)
        } else {
            up.setChunkSize(CHUNK)
            up.setProgressListener(MediaHttpUploaderProgressListener { u ->
                val n = u.numBytesUploaded
                t.addBytes(n - counted)
                counted = n
            })
        }
        val saved = req.execute()
        mf.put(file.name, job.md5, file.length(), saved?.id ?: remoteId ?: "")
        t.addBytes(size - counted)
        t.fileDone(file.name)
    }

    private fun downloadOne(d: Drive, job: DownJob, t: Tracker, mf: Manifest) {
        val size = maxOf(job.size, 1L)
        var counted = 0L
        job.target.parentFile?.mkdirs()
        val part = File(job.target.parentFile, job.target.name + ".part")
        try {
            val get = d.files().get(job.remote.id)
            val dl = get.mediaHttpDownloader
            if (size <= DIRECT_LIMIT) {
                dl.setDirectDownloadEnabled(true)
            } else {
                dl.setChunkSize(CHUNK)
                dl.setProgressListener(MediaHttpDownloaderProgressListener { x ->
                    val n = x.numBytesDownloaded
                    t.addBytes(n - counted)
                    counted = n
                })
            }
            part.outputStream().buffered().use { out -> get.executeMediaAndDownloadTo(out) }
            if (!part.renameTo(job.target)) {
                part.copyTo(job.target, overwrite = true)
            }
        } finally {
            part.delete()
        }
        mf.put(job.target.name, md5(job.target), job.target.length(), job.remote.id)
        t.addBytes(size - counted)
        t.fileDone(job.target.name)
    }

    private fun isJson(name: String) = name.endsWith(".json")

    /** Uploads only new / edited files. Returns (uploaded, unchanged-and-skipped). */
    suspend fun backup(ctx: Context, acct: GoogleSignInAccount): Pair<Int, Int> {
        val d = service(ctx, acct)
        val mf = Manifest(ctx, acct.email ?: "")
        SyncState.set { it.copy(phase = Phase.Checking, message = "Comparing files…") }

        val attachments = Store.pdfDir(ctx).listFiles()?.filter { it.isFile && !it.name.endsWith(".part") }.orEmpty()
        val roots = Store.rootNames.map { File(ctx.filesDir, it) }.filter { it.exists() }
        val local = attachments + roots

        val remote = retrying { appFiles(d) }
        val byName = remote.groupBy { it.name }
        val withMd5 = remote.count { it.md5Checksum != null }
        SyncState.set { it.copy(note = "Drive holds ${remote.size} files · checksums for $withMd5") }

        val changed = Collections.synchronizedList(mutableListOf<UpJob>())
        parallel(local) { f ->
            val r = byName[f.name]?.firstOrNull()
            val sum = md5(f)
            val driveSame = r != null && r.md5Checksum != null &&
                (r.size == null || r.size.toLong() == f.length()) && sum == r.md5Checksum
            val m = mf.map[f.name]
            val recordSame = r != null && m != null && m.md5 == sum && m.size == f.length() && m.id == r.id
            if (!(driveSame || recordSame)) changed.add(UpJob(f, r?.id, sum))
            else if (!recordSame) mf.put(f.name, sum, f.length(), r!!.id)
        }
        val skipped = local.size - changed.size

        val total = changed.sumOf { maxOf(it.file.length(), 1L) }
        val tracker = Tracker(total, changed.size)
        SyncState.set { it.copy(phase = Phase.Running, total = changed.size, skipped = skipped, done = 0, fraction = 0f) }

        try {
            // Attachments first, the data files (jobs/vault) last, so Drive never holds data pointing to missing files.
            val (late, early) = changed.partition { isJson(it.file.name) }
            parallel(early) { j -> retrying { uploadOne(d, j, tracker, mf) } }
            parallel(late) { j -> retrying { uploadOne(d, j, tracker, mf) } }

            // Tidy up attachments that no longer exist locally (only when this phone has real data).
            if (Store.jobsFile(ctx).exists()) {
                val names = local.map { it.name }.toSet()
                val stale = remote.filter { it.name !in names && it.name !in Store.rootNames } +
                    byName.values.flatMap { it.drop(1) }
                parallel(stale) { f -> runCatching { d.files().delete(f.id).execute() } }
                mf.map.keys.filter { it !in names }.forEach { mf.remove(it) }
            }
        } finally {
            mf.save()
        }
        return changed.size to skipped
    }

    /** Downloads only files that are missing or different on this phone. Returns (downloaded, skipped). */
    suspend fun restore(ctx: Context, acct: GoogleSignInAccount): Pair<Int, Int> {
        val d = service(ctx, acct)
        val mf = Manifest(ctx, acct.email ?: "")
        SyncState.set { it.copy(phase = Phase.Checking, message = "Comparing files…") }

        val remote = retrying { appFiles(d) }
        if (remote.isEmpty()) throw IllegalStateException("No backup found in your Google Drive app storage")
        val unique = remote.distinctBy { File(it.name).name }
        val withMd5 = remote.count { it.md5Checksum != null }
        SyncState.set { it.copy(note = "Drive holds ${remote.size} files · checksums for $withMd5") }

        Store.pdfDir(ctx).listFiles()?.filter { it.name.endsWith(".part") }?.forEach { it.delete() }

        val need = Collections.synchronizedList(mutableListOf<DownJob>())
        parallel(unique) { r ->
            val safe = File(r.name).name
            val target = if (safe in Store.rootNames) File(ctx.filesDir, safe) else File(Store.pdfDir(ctx), safe)
            val rSize = r.size?.toLong() ?: -1L
            var same = false
            if (target.exists()) {
                val sum = md5(target)
                val driveSame = r.md5Checksum != null && (rSize < 0 || target.length() == rSize) && sum == r.md5Checksum
                val m = mf.map[safe]
                val recordSame = m != null && m.md5 == sum && m.size == target.length() && m.id == r.id
                same = driveSame || recordSame
                if (driveSame && !recordSame) mf.put(safe, sum, target.length(), r.id)
            }
            if (!same) need.add(DownJob(r, target, maxOf(rSize, 0L)))
        }
        val skipped = unique.size - need.size

        val total = need.sumOf { maxOf(it.size, 1L) }
        val tracker = Tracker(total, need.size)
        SyncState.set { it.copy(phase = Phase.Running, total = need.size, skipped = skipped, done = 0, fraction = 0f) }

        try {
            val (late, early) = need.partition { isJson(it.target.name) }
            parallel(early) { j -> retrying { downloadOne(d, j, tracker, mf) } }
            parallel(late) { j -> retrying { downloadOne(d, j, tracker, mf) } }
        } finally {
            mf.save()
        }
        return need.size to skipped
    }
}
