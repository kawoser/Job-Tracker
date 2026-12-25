package com.jobtracker.app

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.common.api.Scope
import com.google.api.services.drive.DriveScopes
import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAuthIOException
import com.google.api.client.googleapis.extensions.android.gms.auth.UserRecoverableAuthIOException
import com.google.api.client.googleapis.json.GoogleJsonResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Phase { Idle, Queued, Checking, Running, Done, Failed }

data class SyncUi(
    val phase: Phase = Phase.Idle,
    val mode: String = "backup",
    val fraction: Float = 0f,
    val done: Int = 0,
    val total: Int = 0,
    val skipped: Int = 0,
    val current: String = "",
    val message: String = "",
    val note: String = "",
    val token: Long = 0,
    /** Started by the app itself when it was opened (not by the Backup button). */
    val auto: Boolean = false
) {
    val active: Boolean get() = phase == Phase.Queued || phase == Phase.Checking || phase == Phase.Running
}

/** Process-wide progress of the current backup / restore; the UI and the notification both read it. */
object SyncState {
    val flow = MutableStateFlow(SyncUi())
    @Volatile var appVisible = false
    /** Last finished restore the UI has already reloaded its data for. */
    @Volatile var consumedToken = 0L
    /** The automatic sync on opening the app runs once per app start. */
    @Volatile var autoChecked = false

    /** Signed in, online, and this phone has data worth backing up (never overwrite Drive from an empty phone). */
    fun canAutoSync(ctx: Context): Boolean {
        val acct = GoogleSignIn.getLastSignedInAccount(ctx) ?: return false
        if (!GoogleSignIn.hasPermissions(acct, Scope(DriveScopes.DRIVE_APPDATA))) return false
        val online = runCatching {
            (ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).activeNetwork != null
        }.getOrDefault(false)
        return online && Store.jobsFile(ctx).exists()
    }

    fun set(change: (SyncUi) -> SyncUi) = flow.update(change)
}

/**
 * Runs Drive backup / restore as a foreground service, so the transfer keeps going (with a progress
 * notification) when the user leaves or closes the app.
 */
class SyncService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var running: kotlinx.coroutines.Job? = null

    companion object {
        private const val CHANNEL = "sync_progress"
        private const val CHANNEL_DONE = "sync_done"
        private const val NOTIF_ID = 4101
        private const val DONE_ID = 4102

        fun start(ctx: Context, mode: String, auto: Boolean = false) {
            if (SyncState.flow.value.active) return
            SyncState.set { SyncUi(phase = Phase.Queued, mode = mode, message = "Starting…", token = it.token + 1, auto = auto) }
            try {
                ContextCompat.startForegroundService(
                    ctx, Intent(ctx, SyncService::class.java).putExtra("mode", mode).putExtra("auto", auto)
                )
            } catch (e: Exception) {
                SyncState.set { it.copy(phase = Phase.Failed, message = e.message ?: "Could not start", token = it.token + 1) }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val mode = intent?.getStringExtra("mode") ?: "backup"
        val auto = intent?.getBooleanExtra("auto", false) ?: false
        ensureChannels()
        val first = notification(mode, auto, 0, true, "Starting…")
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(NOTIF_ID, first)

        if (running?.isActive == true) return START_NOT_STICKY
        running = scope.launch {
            val watcher = launch {
                var last = 0L
                SyncState.flow.collect { s ->
                    val now = SystemClock.elapsedRealtime()
                    if (s.active && now - last > 700) {
                        last = now
                        val pct = (s.fraction * 100).toInt().coerceIn(0, 100)
                        val text = when (s.phase) {
                            Phase.Running -> "${s.done} of ${s.total} files"
                            else -> "Comparing files…"
                        }
                        post(NOTIF_ID, notification(mode, auto, pct, s.phase != Phase.Running, text))
                    }
                }
            }
            try {
                runSync(mode)
            } finally {
                watcher.cancel()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun runSync(mode: String) {
        val ctx = applicationContext
        val label = if (mode == "backup") "Backup" else "Restore"
        try {
            val offline = runCatching {
                (ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).activeNetwork == null
            }.getOrDefault(false)
            if (offline) throw IllegalStateException("No internet connection")
            val acct = GoogleSignIn.getLastSignedInAccount(ctx)
                ?: throw IllegalStateException("Please sign in with Google first")
            SyncState.set { it.copy(phase = Phase.Checking, mode = mode, message = "Comparing files…") }

            val (moved, skipped) =
                if (mode == "backup") DriveBackup.backup(ctx, acct) else DriveBackup.restore(ctx, acct)
            if (mode == "restore") Alerts.rescheduleAll(ctx)

            val msg = when {
                moved == 0 -> "Everything is already up to date"
                mode == "backup" -> "$moved file${if (moved == 1) "" else "s"} uploaded"
                else -> "$moved file${if (moved == 1) "" else "s"} restored"
            } + if (moved > 0 && skipped > 0) " · $skipped unchanged skipped" else ""
            SyncState.set {
                it.copy(phase = Phase.Done, mode = mode, fraction = 1f, done = moved, message = msg, current = "", token = it.token + 1)
            }
            if (!SyncState.appVisible) post(DONE_ID, doneNotification("$label complete", msg))
        } catch (e: CancellationException) {
            SyncState.set { SyncUi(token = it.token + 1) }
            throw e
        } catch (e: Exception) {
            val msg = describe(e)
            SyncState.set { it.copy(phase = Phase.Failed, mode = mode, message = msg, current = "", token = it.token + 1) }
            if (!SyncState.appVisible) post(DONE_ID, doneNotification("$label failed", msg))
        }
    }

    /** Turns Drive / Google errors into a message a person can act on. */
    private fun describe(e: Exception): String = when {
        e is UserRecoverableAuthIOException || e is GoogleAuthIOException ->
            "Google needs permission again. Sign out, then sign in again on the Profile page."
        e is GoogleJsonResponseException ->
            "Google Drive error ${e.statusCode}: ${e.details?.message ?: e.statusMessage ?: "request refused"}"
        !e.message.isNullOrBlank() -> e.message!!
        else -> e.javaClass.simpleName
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Backup & restore progress", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CHANNEL_DONE, "Backup & restore results", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun notification(mode: String, auto: Boolean, pct: Int, indeterminate: Boolean, text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(
                if (auto) "Synchronizing with Google Drive"
                else if (mode == "backup") "Backing up to Google Drive" else "Restoring from Google Drive"
            )
            .setContentText(text)
            .setProgress(100, pct, indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openApp())
            .build()

    private fun doneNotification(title: String, text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .build()

    @SuppressLint("MissingPermission")
    private fun post(id: Int, n: Notification) {
        runCatching { NotificationManagerCompat.from(this).notify(id, n) }
    }
}
