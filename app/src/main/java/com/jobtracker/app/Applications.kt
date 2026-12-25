package com.jobtracker.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One tracked job application (the extension's "Applications" page). */
data class AppEntry(
    val id: String,
    val organization: String = "",
    val position: String = "",
    val profileId: String = "",
    val url: String = "",
    val deadline: String = "",
    val status: String = "planned",
    val userId: String = "",
    val feeStatus: String = "Unpaid",
    val password: String = "",
    val notes: String = ""
)

object ApplicationStore {
    const val FILE = "applications.json"
    val statuses = listOf(
        "planned" to "Planned", "applied" to "Applied", "admit_card" to "Admit Card",
        "exam" to "Exam", "result" to "Result", "rejected" to "Rejected"
    )
    val feeOptions = listOf("Unpaid", "1st SMS Sent", "Paid")

    fun statusLabel(key: String) = statuses.firstOrNull { it.first == key }?.second ?: key

    fun file(ctx: android.content.Context) = File(ctx.filesDir, FILE)

    fun newId() = "application_${System.currentTimeMillis()}_${(100000..999999).random()}"

    fun load(ctx: android.content.Context): List<AppEntry> = try {
        val f = file(ctx)
        if (!f.exists()) emptyList() else {
            val a = JSONArray(f.readText())
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                AppEntry(
                    o.optString("id").ifBlank { newId() }, o.optString("organization"), o.optString("position"),
                    o.optString("profileId"), o.optString("url"), o.optString("deadline"),
                    o.optString("status", "planned").ifBlank { "planned" }, o.optString("userId"),
                    o.optString("feeStatus", "Unpaid"), o.optString("password"), o.optString("notes")
                )
            }
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun save(ctx: android.content.Context, list: List<AppEntry>) {
        val a = JSONArray()
        list.forEach {
            a.put(
                JSONObject().put("id", it.id).put("organization", it.organization).put("position", it.position)
                    .put("profileId", it.profileId).put("url", it.url).put("deadline", it.deadline).put("status", it.status)
                    .put("userId", it.userId).put("feeStatus", it.feeStatus).put("password", it.password).put("notes", it.notes)
            )
        }
        file(ctx).writeText(a.toString())
    }
}

private fun formatDeadline(d: String): String = try {
    if (d.isBlank()) "—" else LocalDate.parse(d).format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH))
} catch (e: Exception) {
    "—"
}

private fun isOverdue(d: String): Boolean = try {
    d.isNotBlank() && LocalDate.parse(d).isBefore(LocalDate.now())
} catch (e: Exception) {
    false
}

/** Application tracker: organization, position, applicant profile, deadline, status, user id, fee status and notes. */
@Composable
fun ApplicationsScreen(onClose: () -> Unit, onOpenUrl: ((String) -> Unit)? = null) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var profiles by remember { mutableStateOf<List<ApplicantStore.Rec>>(emptyList()) }
    var editing by remember { mutableStateOf<AppEntry?>(null) }
    var isNew by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            apps = ApplicationStore.load(ctx)
            profiles = ApplicantStore.loadAll(ctx).recs
        }
    }
    fun profileName(id: String) = profiles.firstOrNull { it.id == id }?.let { ApplicantStore.displayName(it.data) } ?: "—"
    fun persist(list: List<AppEntry>, after: () -> Unit = {}) {
        scope.launch {
            withContext(Dispatchers.IO) { ApplicationStore.save(ctx, list) }
            apps = list
            after()
        }
    }

    val cur = editing
    BackHandler(enabled = cur != null) { editing = null }

    if (cur != null) {
        ApplicationForm(
            initial = cur, isNew = isNew, profiles = profiles, onOpenUrl = onOpenUrl,
            onSave = { e -> persist(if (isNew) apps + e else apps.map { if (it.id == e.id) e else it }) { editing = null } },
            onDelete = {
                val before = apps
                persist(apps.filter { it.id != cur.id }) {
                    editing = null
                    Undo.show("Application deleted", onUndo = { persist(before) })
                }
            },
            onBack = { editing = null }
        )
        return
    }

    val sorted = apps.sortedWith(compareBy<AppEntry> { it.deadline.isBlank() }.thenBy { it.deadline })
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
            Text("Applications", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("${apps.size}", color = cs.onSurfaceVariant)
        }
        Jv3DButton(onClick = {
            isNew = true
            editing = AppEntry(ApplicationStore.newId(), profileId = ApplicantStore.loadAll(ctx).activeId.orEmpty())
        }, modifier = Modifier.fillMaxWidth()) { Text("New application") }
        if (apps.isEmpty()) Text("No applications tracked yet.", color = cs.onSurfaceVariant)
        sorted.forEach { a ->
            OutlineBox(Modifier.fillMaxWidth().clickable { isNew = false; editing = a }, 12.dp) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(a.organization.ifBlank { "Untitled" }, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(ApplicationStore.statusLabel(a.status), color = cs.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text(listOf(a.position, profileName(a.profileId)).filter { it.isNotBlank() && it != "—" }.joinToString(" · "), fontSize = 12.sp, color = cs.onSurfaceVariant)
                    val overdue = isOverdue(a.deadline) && a.status != "result" && a.status != "rejected"
                    Row {
                        Text("Deadline: ${formatDeadline(a.deadline)}", fontSize = 12.sp, color = if (overdue) cs.error else cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                        if (a.feeStatus.isNotBlank()) Text("Fee: ${a.feeStatus}", fontSize = 12.sp, color = if (a.feeStatus == "Paid") cs.primary else cs.tertiary)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ApplicationForm(
    initial: AppEntry, isNew: Boolean, profiles: List<ApplicantStore.Rec>, onOpenUrl: ((String) -> Unit)?,
    onSave: (AppEntry) -> Unit, onDelete: () -> Unit, onBack: () -> Unit
) {
    var org by remember(initial) { mutableStateOf(initial.organization) }
    var position by remember(initial) { mutableStateOf(initial.position) }
    var profileId by remember(initial) { mutableStateOf(initial.profileId) }
    var url by remember(initial) { mutableStateOf(initial.url) }
    var deadline by remember(initial) { mutableStateOf(initial.deadline) }
    var status by remember(initial) { mutableStateOf(initial.status) }
    var userId by remember(initial) { mutableStateOf(initial.userId) }
    var fee by remember(initial) { mutableStateOf(initial.feeStatus) }
    var password by remember(initial) { mutableStateOf(initial.password) }
    var notes by remember(initial) { mutableStateOf(initial.notes) }
    var message by remember { mutableStateOf("") }
    var showDate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val names = profiles.map { ApplicantStore.displayName(it.data) }
    var n = 0

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
            Text(if (isNew) "New application" else "Edit application", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        GTextField(n++, org, { org = it }, "Organization")
        GTextField(n++, position, { position = it }, "Position")
        if (profiles.isNotEmpty()) {
            val idx = profiles.indexOfFirst { it.id == profileId }
            DropdownField("Applicant profile", if (idx >= 0) names[idx] else "", names, n++) { picked ->
                profileId = profiles.getOrNull(names.indexOf(picked))?.id.orEmpty()
            }
        }
        GTextField(n++, url, { url = it }, "Job URL")
        if (url.isNotBlank() && onOpenUrl != null) TextButton(onClick = { onOpenUrl(url.trim()) }) { Text("Open in browser") }
        GTextField(
            n++, deadline, { deadline = it }, "Deadline (YYYY-MM-DD)",
            trailingIcon = { TextButton(onClick = { showDate = true }) { Text("Pick") } }
        )
        DropdownField("Status", ApplicationStore.statusLabel(status), ApplicationStore.statuses.map { it.second }, n++) { picked ->
            status = ApplicationStore.statuses.firstOrNull { it.second == picked }?.first ?: status
        }
        GTextField(n++, userId, { userId = it.uppercase() }, "User ID (e.g. 7A8B9C)")
        DropdownField("Fee status", fee, ApplicationStore.feeOptions, n++) { fee = it }
        GTextField(n++, password, { password = it }, "Password")
        GTextField(n++, notes, { notes = it }, "Notes", singleLine = false, minLines = 3)
        if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!isNew) Jv3DButton(onClick = { confirmDelete = true }, filled = false, modifier = Modifier.weight(1f)) { Text("Delete") }
            Jv3DButton(onClick = {
                if (org.isBlank()) message = "Organization is required."
                else onSave(AppEntry(initial.id, org.trim(), position.trim(), profileId, url.trim(), deadline.trim(), status, userId.trim().uppercase(), fee, password.trim(), notes.trim()))
            }, modifier = Modifier.weight(1f)) { Text("Save") }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showDate) DateDialog(onDate = { deadline = it }, onDismiss = { showDate = false })
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete application?") },
            text = { Text("Remove this application from the tracker?") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}
