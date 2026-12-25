package com.jobtracker.app

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

object Alerts {
    const val CHANNEL = "deadline_alerts"
    const val ACTION = "com.jobtracker.app.DEADLINE_ALERT"

    fun fmtTime(hhmm: String): String = try {
        LocalTime.parse(hhmm).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
    } catch (e: Exception) {
        hhmm
    }

    fun fmtDate(iso: String): String = try {
        LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH))
    } catch (e: Exception) {
        iso
    }

    fun shortLabel(date: String, time: String): String = try {
        LocalDate.parse(date).format(DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)) + ", " + fmtTime(time)
    } catch (e: Exception) {
        "$date $time"
    }

    private fun millis(date: String, time: String): Long? = try {
        if (date.isBlank()) null
        else LocalDateTime.of(LocalDate.parse(date), LocalTime.parse(time.ifBlank { "00:00" }))
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    } catch (e: Exception) {
        null
    }

    /** Whole days from today to the deadline date (negative if passed); null when no deadline is set. */
    fun daysLeft(j: Job): Long? = try {
        if (j.deadline.isBlank()) null
        else ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(j.deadline))
    } catch (e: Exception) {
        null
    }

    fun deadlineMillis(j: Job): Long? = millis(j.deadline, j.deadlineTime.ifBlank { "23:59" })
    fun alertMillis(j: Job): Long? = millis(j.alertDate, j.alertTime.ifBlank { "09:00" })

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val ch = NotificationChannel(CHANNEL, "Deadline alerts", NotificationManager.IMPORTANCE_DEFAULT)
            ch.description = "Reminders before job application deadlines"
            nm.createNotificationChannel(ch)
        }
    }

    private fun pending(ctx: Context, j: Job): PendingIntent {
        val deadlineText = if (j.deadline.isBlank()) "" else "${fmtDate(j.deadline)}, ${fmtTime(j.deadlineTime.ifBlank { "23:59" })}"
        val intent = Intent(ctx, AlarmReceiver::class.java).apply {
            action = ACTION
            putExtra("title", j.title)
            putExtra("deadline", deadlineText)
            putExtra("code", j.id.hashCode())
        }
        return PendingIntent.getBroadcast(
            ctx, j.id.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun cancel(ctx: Context, j: Job) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pending(ctx, j)
        am.cancel(pi)
        pi.cancel()
    }

    /** Schedules the early alert for a job. Returns true if an alert was scheduled. */
    fun schedule(ctx: Context, j: Job): Boolean {
        cancel(ctx, j)
        val trigger = alertMillis(j) ?: return false
        if (trigger <= System.currentTimeMillis()) return false
        ensureChannel(ctx)
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending(ctx, j))
        return true
    }

    fun rescheduleAll(ctx: Context) {
        Store.load(ctx).forEach { schedule(ctx, it) }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        Alerts.ensureChannel(context)
        val title = intent.getStringExtra("title") ?: "Job"
        val deadline = intent.getStringExtra("deadline") ?: ""
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val text = if (deadline.isEmpty()) title else "$title – deadline $deadline"
        val n = NotificationCompat.Builder(context, Alerts.CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("Deadline reminder")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        val nm = NotificationManagerCompat.from(context)
        if (nm.areNotificationsEnabled()) nm.notify(intent.getIntExtra("code", 0), n)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            Alerts.rescheduleAll(context)
        }
    }
}
