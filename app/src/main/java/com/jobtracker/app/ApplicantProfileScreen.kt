package com.jobtracker.app

import android.graphics.BitmapFactory
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun decodePreview(img: ApplicantStore.Img?) = try {
    img?.let {
        val b = Base64.decode(it.dataUrl.substringAfter(","), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap()
    }
} catch (e: Exception) {
    null
}


private class Editing(val id: String?, val data: ApplicantStore.Data, val heading: String, val note: String = "")

/**
 * Applicant profiles, like the Teletalk auto-fill extension's profile manager: a searchable list of profiles
 * (add, copy, delete, choose the one Auto-fill uses), JSON backup/import and a sample profile.
 */
@Composable
fun ApplicantProfileScreen(onClose: () -> Unit, onOpenApplications: () -> Unit = {}) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var all by remember { mutableStateOf(ApplicantStore.All(null, emptyList())) }
    var loaded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Editing?>(null) }
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var copyFrom by remember { mutableStateOf("") }
    var sampleJson by remember { mutableStateOf<String?>(null) }
    var pendingExport by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        all = withContext(Dispatchers.IO) { ApplicantStore.loadAll(ctx) }
        loaded = true
    }

    fun persist(newAll: ApplicantStore.All, after: () -> Unit = {}) {
        scope.launch {
            withContext(Dispatchers.IO) { ApplicantStore.saveAll(ctx, newAll) }
            all = newAll
            after()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null && pendingExport.isNotEmpty()) {
            val text = pendingExport
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) } }
                    status = "File saved."
                } catch (e: Exception) {
                    status = "Could not save the file."
                }
            }
        }
    }
    fun export(name: String, text: String) {
        pendingExport = text
        exportLauncher.launch(name)
    }
    fun safeName(d: ApplicantStore.Data) = ApplicantStore.displayName(d).lowercase().replace(Regex("[^a-z0-9]"), "_")

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            status = "Reading and validating JSON file…"
            try {
                val text = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.use { String(it.readBytes(), Charsets.UTF_8) } ?: throw IllegalStateException("Could not read that file.")
                }
                val list = ApplicantStore.parseImport(text)
                val added = list.map { ApplicantStore.Rec(ApplicantStore.newId(), it) }
                val merged = all.recs + added
                persist(ApplicantStore.All(all.activeId ?: merged.firstOrNull()?.id, merged)) {
                    status = "Successfully imported ${added.size} profile(s)!"
                }
            } catch (e: Exception) {
                status = "Import failed: ${e.message ?: "invalid JSON"}"
            }
            busy = false
        }
    }

    val ed = editing
    BackHandler(enabled = ed != null) { editing = null }

    if (ed != null) {
        JvProfileEditor(
            heading = ed.heading, note = ed.note, data = ed.data,
            onSave = { d ->
                scope.launch {
                    val id = ed.id ?: ApplicantStore.newId()
                    val recs = if (ed.id == null) all.recs + ApplicantStore.Rec(id, d)
                    else all.recs.map { if (it.id == id) ApplicantStore.Rec(id, d) else it }
                    withContext(Dispatchers.IO) { ApplicantStore.saveAll(ctx, ApplicantStore.All(all.activeId ?: id, recs)) }
                    all = ApplicantStore.All(all.activeId ?: id, recs)
                    Toast.makeText(ctx, "Profile saved", Toast.LENGTH_SHORT).show()
                    editing = null
                }
            },
            onDelete = if (ed.id == null) null else ({
                val recs = all.recs.filter { it.id != ed.id }
                val active = if (all.activeId == ed.id) recs.firstOrNull()?.id else all.activeId
                val before = all
                persist(ApplicantStore.All(active, recs)) {
                    status = "Profile deleted."
                    editing = null
                    Undo.show("Profile deleted", onUndo = { persist(before) { status = "Profile restored." } })
                }
            }),
            onExport = { d -> export("${safeName(d)}_profile.json", ApplicantStore.flatJson(ed.id ?: "", d).toString(2)) },
            onBack = { editing = null }
        )
        return
    }

    val shown = all.recs.filter { ApplicantStore.matches(it.data, query) }
    var n = 0
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
            Text("Applicant profiles", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("${all.recs.size}", color = cs.onSurfaceVariant)
        }
        Text(
            "Same fields as the Teletalk application form. The profile marked Active is the one Auto-fill uses. Stored only on this device (and in your private Drive backup).",
            fontSize = 12.sp, color = cs.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Jv3DButton(
                onClick = { editing = Editing(null, ApplicantStore.Data(mapOf("nationality" to "Bangladeshi"), null, null), "New profile") },
                modifier = Modifier.weight(1f)
            ) { Text("New profile") }
            Jv3DButton(onClick = onOpenApplications, filled = false, modifier = Modifier.weight(1f)) { Text("Applications") }
        }

        Text("Profiles", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
        GTextField(n++, query, { query = it }, "Search name, mobile, NID or email")
        if (query.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Found ${shown.size} profile(s)", fontSize = 12.sp, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                TextButton(onClick = { query = "" }) { Text("Show all") }
            }
        }
        if (loaded && all.recs.isEmpty()) {
            Text("No profiles yet. Create one, import a JSON file, or load the sample.", color = cs.onSurfaceVariant, fontSize = 13.sp)
        }
        shown.forEach { r ->
            val isActive = r.id == all.activeId
            OutlineBox(Modifier.fillMaxWidth().clickable { editing = Editing(r.id, r.data, "Edit profile") }, 12.dp) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(ApplicantStore.displayName(r.data), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (isActive) Text("Active", color = cs.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    val sub = listOf(r.data.profile["applicant_name"], r.data.profile["mobile"]).filter { !it.isNullOrBlank() }.joinToString(" · ")
                    if (sub.isNotBlank()) Text(sub, fontSize = 12.sp, color = cs.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!isActive) TextButton(onClick = { persist(ApplicantStore.All(r.id, all.recs)) { status = "${ApplicantStore.displayName(r.data)} is now the Auto-fill profile." } }) { Text("Use for Auto-fill") }
                        TextButton(onClick = { editing = Editing(r.id, r.data, "Edit profile") }) { Text("Edit") }
                    }
                }
            }
        }

        Text("Backup & transfer", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            JvOutlinedButton(onClick = {
                if (all.recs.isEmpty()) status = "No profiles to backup yet."
                else export("bd_job_autofill_profiles_backup_${java.time.LocalDate.now()}.json", ApplicantStore.backupJson(all))
            }, modifier = Modifier.weight(1f)) { Text("Backup all") }
            JvOutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) { Text("Import JSON") }
        }
        if (all.recs.isNotEmpty()) {
            val names = all.recs.map { ApplicantStore.displayName(it.data) }
            val idx = all.recs.indexOfFirst { it.id == copyFrom }
            DropdownField("Copy details from a profile", if (idx >= 0) names[idx] else "", names, n++) { picked ->
                copyFrom = all.recs.getOrNull(names.indexOf(picked))?.id.orEmpty()
            }
            JvOutlinedButton(onClick = {
                val src = all.recs.firstOrNull { it.id == copyFrom }
                if (src == null) status = "Please select a profile to copy."
                else editing = Editing(
                    null, src.data.copy(profile = src.data.profile + ("name" to "${ApplicantStore.displayName(src.data)} (Copy)")),
                    "New profile (copy of ${ApplicantStore.displayName(src.data)})",
                    "Copied details. Edit and save as a new profile."
                )
            }) { Text("Copy as new profile") }
        }

        Text("Quick start", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            JvOutlinedButton(onClick = {
                editing = Editing(null, ApplicantStore.sample(), "New profile (sample)", "Sample profile loaded. You can edit and save.")
            }, modifier = Modifier.weight(1f)) { Text("Load sample") }
            JvOutlinedButton(onClick = {
                sampleJson = if (sampleJson == null) ApplicantStore.flatJson("", ApplicantStore.sample(), false).toString(2) else null
            }, modifier = Modifier.weight(1f)) { Text(if (sampleJson == null) "Show sample JSON" else "Hide sample JSON") }
        }
        sampleJson?.let {
            OutlineBox(Modifier.fillMaxWidth(), 8.dp) {
                Text(it, fontSize = 11.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, modifier = Modifier.padding(10.dp))
            }
        }

        if (status.isNotEmpty()) Text(status, color = cs.primary, fontSize = 13.sp)
        Spacer(Modifier.height(24.dp))
    }
}
