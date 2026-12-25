package com.jobtracker.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

data class Job(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val position: String = "",
    val payGrade: String = "",
    val vacancy: String = "",
    val appDate: String = "",
    val fee: String = "",
    val username: String = "",
    val password: String = "",
    val admitFile: String = "",
    val admitName: String = "",
    val applicantFile: String = "",
    val applicantName: String = "",
    val circularFile: String = "",
    val circularName: String = "",
    val receiptFile: String = "",
    val receiptName: String = "",
    val deadline: String = "",
    val deadlineTime: String = "23:59",
    val alertDate: String = "",
    val alertTime: String = "09:00",
    val examStatus: String = "",          // "", "appeared", "not_appeared"
    val examTotal: String = "",
    val examRight: String = "",
    val examWrong: String = "",
    val examObtained: String = "",
    val examResult: String = "",          // "", "pass", "fail"
    val examDate: String = "",            // written exam date (when passed)
    val url: String = ""                  // 2.4: job / apply link, opens in the in-app browser
)

data class VaultItem(
    val id: String = UUID.randomUUID().toString(),
    val category: String = "",
    val subtype: String = "",
    val file: String = "",
    val fileName: String = ""
)

object VaultOptions {
    val categories = listOf(
        "Primary School Education (PSE)",
        "Junior School Certificate (JSC)",
        "Secondary School Certificate (SSC)",
        "Higher Secondary Certificate (HSC)",
        "Graduation Equivalent (B.Sc)",
        "National ID Card",
        "Birth Certificate",
        "Holding Certificate",
        "Passport",
        "Competition Certificate",
        "Citizens Certificate",
        "Others"
    )
    val eduSubs = listOf("Admit Card", "Registration Card", "Transcript", "Certificate")
    val langSubs = listOf("Bangla", "English", "-")

    /** 2.8: items typed under "Others" with the same name (ignoring case and extra spaces) share one tile. */
    fun normName(s: String): String = s.trim().replace(Regex("\\s+"), " ").lowercase()

    /** Which tile an item belongs to: its option name (A–K) or "o:<normalised name>" for Others. */
    fun tileKey(v: VaultItem): String =
        if (categories.indexOf(v.category) in 0..10) v.category
        else "o:" + normName(v.subtype.ifBlank { v.category })

    /** 0 = education (A–E), 1 = documents (F–K), 2 = others (L), -1 = nothing chosen */
    fun kind(category: String): Int = when (categories.indexOf(category)) {
        in 0..4 -> 0
        in 5..10 -> 1
        11 -> 2
        else -> -1
    }
}

object Store {
    fun jobsFile(ctx: Context) = File(ctx.filesDir, "jobs.json")
    fun vaultFile(ctx: Context) = File(ctx.filesDir, "vault.json")
    fun vaultOrderFile(ctx: Context) = File(ctx.filesDir, "vault_order.json")
    fun photoFile(ctx: Context) = File(ctx.filesDir, "profile_photo.jpg")
    fun pdfDir(ctx: Context): File = File(ctx.filesDir, "pdfs").also { it.mkdirs() }

    /** Files stored directly in filesDir that are included in the Drive backup. */
    val rootNames = listOf("jobs.json", "vault.json", "profile_photo.jpg", "applicant_profile.json", "applicant_profiles.json", "applications.json", "browser_bookmarks.json", "vault_order.json")

    fun load(ctx: Context): List<Job> {
        val f = jobsFile(ctx)
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                var aDate = o.optString("alertDate")
                var aTime = o.optString("alertTime", "09:00").ifBlank { "09:00" }
                if (aDate.isBlank()) {
                    // migrate an alert saved by version 1.4 ("N before the deadline") to a fixed date and time
                    val lead = when (o.optString("alertMode", "off")) {
                        "1d" -> 1440L
                        "2d" -> 2880L
                        "custom" -> o.optInt("alertDays") * 1440L + o.optInt("alertHours") * 60L + o.optInt("alertMins")
                        else -> 0L
                    }
                    val dl = o.optString("deadline")
                    if (lead > 0 && dl.isNotBlank()) {
                        try {
                            val t = LocalDateTime.of(
                                LocalDate.parse(dl),
                                LocalTime.parse(o.optString("deadlineTime", "23:59").ifBlank { "23:59" })
                            ).minusMinutes(lead)
                            aDate = t.toLocalDate().toString()
                            aTime = "%02d:%02d".format(t.hour, t.minute)
                        } catch (e: Exception) {
                        }
                    }
                }
                Job(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    title = o.optString("title"),
                    position = o.optString("position"),
                    payGrade = o.optString("payGrade"),
                    vacancy = o.optString("vacancy"),
                    appDate = o.optString("appDate"),
                    fee = o.optString("fee"),
                    username = o.optString("username"),
                    password = o.optString("password"),
                    admitFile = o.optString("admitFile"),
                    admitName = o.optString("admitName"),
                    applicantFile = o.optString("applicantFile"),
                    applicantName = o.optString("applicantName"),
                    circularFile = o.optString("circularFile"),
                    circularName = o.optString("circularName"),
                    receiptFile = o.optString("receiptFile"),
                    receiptName = o.optString("receiptName"),
                    deadline = o.optString("deadline"),
                    deadlineTime = o.optString("deadlineTime", "23:59").ifBlank { "23:59" },
                    alertDate = aDate,
                    alertTime = aTime,
                    examStatus = o.optString("examStatus"),
                    examTotal = o.optString("examTotal"),
                    examRight = o.optString("examRight"),
                    examWrong = o.optString("examWrong"),
                    examObtained = o.optString("examObtained"),
                    examResult = o.optString("examResult"),
                    examDate = o.optString("examDate"),
                    url = o.optString("url")
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(ctx: Context, jobs: List<Job>) {
        val arr = JSONArray()
        jobs.forEach { j ->
            arr.put(JSONObject().apply {
                put("id", j.id); put("title", j.title); put("position", j.position)
                put("payGrade", j.payGrade); put("vacancy", j.vacancy)
                put("appDate", j.appDate); put("fee", j.fee)
                put("username", j.username); put("password", j.password)
                put("admitFile", j.admitFile); put("admitName", j.admitName)
                put("applicantFile", j.applicantFile); put("applicantName", j.applicantName)
                put("circularFile", j.circularFile); put("circularName", j.circularName)
                put("receiptFile", j.receiptFile); put("receiptName", j.receiptName)
                put("deadline", j.deadline); put("deadlineTime", j.deadlineTime)
                put("alertDate", j.alertDate); put("alertTime", j.alertTime)
                put("examStatus", j.examStatus); put("examTotal", j.examTotal)
                put("examRight", j.examRight); put("examWrong", j.examWrong)
                put("examObtained", j.examObtained); put("examResult", j.examResult)
                put("examDate", j.examDate); put("url", j.url)
            })
        }
        jobsFile(ctx).writeText(arr.toString(2))
    }

    fun loadVault(ctx: Context): List<VaultItem> {
        val f = vaultFile(ctx)
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                VaultItem(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    category = o.optString("category"),
                    subtype = o.optString("subtype"),
                    file = o.optString("file"),
                    fileName = o.optString("fileName")
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveVault(ctx: Context, items: List<VaultItem>) {
        val arr = JSONArray()
        items.forEach { v ->
            arr.put(JSONObject().apply {
                put("id", v.id); put("category", v.category); put("subtype", v.subtype)
                put("file", v.file); put("fileName", v.fileName)
            })
        }
        vaultFile(ctx).writeText(arr.toString(2))
    }

    /** 2.8: the user's own tile order on the Personal Vault page (list of tile keys). */
    fun loadVaultOrder(ctx: Context): List<String> {
        val f = vaultOrderFile(ctx)
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { arr.getString(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveVaultOrder(ctx: Context, keys: List<String>) {
        val arr = JSONArray()
        keys.forEach { arr.put(it) }
        vaultOrderFile(ctx).writeText(arr.toString())
    }

    fun historyFile(ctx: Context) = File(ctx.filesDir, "search_history.json")

    fun loadHistory(ctx: Context): List<String> {
        val f = historyFile(ctx)
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { arr.getString(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveHistory(ctx: Context, list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        historyFile(ctx).writeText(arr.toString())
    }

    fun mimeOf(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "application/pdf"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "json" -> "application/json"
        else -> "application/octet-stream"
    }

    fun isImage(name: String) = mimeOf(name).startsWith("image/")

    /** Copies a picked PDF/JPG/PNG into app storage. Returns (storedFileName, displayName). */
    fun copyAttachment(ctx: Context, uri: Uri): Pair<String, String>? {
        return try {
            var display = "file"
            ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) display = c.getString(idx) ?: display
            }
            val ext = when (ctx.contentResolver.getType(uri)) {
                "application/pdf" -> "pdf"
                "image/jpeg" -> "jpg"
                "image/png" -> "png"
                else -> display.substringAfterLast('.', "").lowercase().let {
                    if (it == "jpeg") "jpg" else if (it in listOf("pdf", "jpg", "png")) it else "pdf"
                }
            }
            val stored = UUID.randomUUID().toString() + "." + ext
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                File(pdfDir(ctx), stored).outputStream().use { out -> input.copyTo(out) }
            } ?: return null
            Pair(stored, display)
        } catch (e: Exception) {
            null
        }
    }

    /** Small preview bitmap of a stored image attachment. */
    fun preview(ctx: Context, fileName: String): Bitmap? {
        return try {
            val f = File(pdfDir(ctx), fileName)
            if (!f.exists()) return null
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            BitmapFactory.decodeFile(f.absolutePath, opts)
        } catch (e: Exception) {
            null
        }
    }

    fun decodeFile(f: File): Bitmap? =
        try { if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null } catch (e: Exception) { null }

    /** Saves a user-picked profile photo (downscaled) to app storage. */
    fun saveProfilePhoto(ctx: Context, uri: Uri): Boolean {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / sample > 800 || bounds.outHeight / sample > 800) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return false
            photoFile(ctx).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Downloads the Google account photo (call from a background thread). */
    fun fetchGooglePhoto(url: String): Bitmap? {
        return try {
            val big = url.replace(Regex("=s\\d+-c"), "=s400-c")
            URL(big).openStream().use { BitmapFactory.decodeStream(it) }
        } catch (e: Exception) {
            null
        }
    }
}

object Quotes {
    private val list = listOf(
        "Success is the sum of small efforts, repeated day in and day out.",
        "Every rejection is a step closer to the right yes.",
        "Fall seven times, stand up eight.",
        "Struggle today builds the strength you need tomorrow.",
        "It always seems impossible until it is done.",
        "Don't watch the clock; do what it does. Keep going.",
        "Your only limit is the effort you give up on.",
        "Hard work beats talent when talent doesn't work hard.",
        "The harder the struggle, the sweeter the success.",
        "A river cuts through rock not by power, but by persistence.",
        "Believe you can, and you're halfway there.",
        "One more application could be the one that changes everything.",
        "Doors open for those who keep knocking.",
        "Patience and persistence turn dreams into jobs.",
        "Don't stop when you're tired. Stop when you're done.",
        "Courage is not the absence of fear, but moving forward in spite of it.",
        "Success doesn't come to you; you go to it.",
        "Today's preparation is tomorrow's opportunity.",
        "The expert in anything was once a beginner.",
        "Dream big, start small, act now.",
        "Failure is only the opportunity to begin again, more wisely.",
        "Little by little, a little becomes a lot.",
        "Keep your eyes on the goal, not on the obstacles.",
        "Great things never came from comfort zones.",
        "You are one step closer than you were yesterday.",
        "Discipline is the bridge between goals and achievement.",
        "Do something today that your future self will thank you for.",
        "Tough times never last, but tough people do.",
        "Start where you are. Use what you have. Do what you can.",
        "Every expert's path is paved with attempts that didn't work.",
        "Wake up with determination, go to bed with satisfaction."
    )

    fun today(): String = list[LocalDate.now().dayOfYear % list.size]
}
