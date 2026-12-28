package com.jobtracker.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val SITE = "https://alljobs.teletalk.com.bd"
private const val API = "$SITE/api/v1/govt-jobs"
private const val PAGE = "$SITE/jobs?orgid=1&keyword="

private class Post(val id: Int, val title: String)
private class Org(val name: String, val posts: List<Post>)

private fun get(u: String): String {
    val c = URL(u).openConnection() as HttpURLConnection
    c.connectTimeout = 15000; c.readTimeout = 20000
    c.setRequestProperty("Accept", "application/json")
    return try {
        if (c.responseCode != 200) error("Server returned ${c.responseCode}")
        c.inputStream.bufferedReader().readText()
    } finally { c.disconnect() }
}

private fun parse(json: String): List<Org> {
    val a = JSONObject(json).getJSONArray("govtOrgJobs")
    return (0 until a.length()).map { i ->
        val o = a.getJSONObject(i)
        val p = o.optJSONArray("govt_jobs")
        Org(o.optString("name"), (0 until (p?.length() ?: 0)).map { j ->
            val x = p!!.getJSONObject(j); Post(x.getInt("id"), x.optString("job_title"))
        })
    }.filter { it.posts.isNotEmpty() }
}

private fun JSONObject.text(k: String) = if (isNull(k)) "" else optString(k)

@Composable
fun GovtJobsPage(onOpen: (String) -> Unit, onSave: (String, String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var orgs by remember { mutableStateOf(listOf<Org>()) }
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Loading…") }
    var expanded by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<Pair<Post, JSONObject?>?>(null) }
    val cache = remember { File(ctx.filesDir, "govt_jobs.json") }

    fun load() = scope.launch {
        status = "Loading…"
        status = try {
            orgs = withContext(Dispatchers.IO) {
                val body = get("$API/org-list?page=1&limit=500")
                parse(body).also { cache.writeText(body) }
            }
            if (orgs.isEmpty()) "No openings found" else ""
        } catch (e: Exception) {
            if (orgs.isEmpty()) orgs = runCatching { parse(cache.readText()) }.getOrDefault(emptyList())
            (if (orgs.isEmpty()) "Couldn’t load" else "Showing saved list") + " (${e.message})"
        }
    }
    LaunchedEffect(Unit) { load() }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Search") }, singleLine = true)
        Row {
            TextButton({ load() }) { Text("Refresh") }
            TextButton({ onOpen(PAGE) }) { Text("Open website") }
        }
        if (status.isNotEmpty()) Text(status)
        val shown = orgs.filter { o -> o.name.contains(query, true) || o.posts.any { it.title.contains(query, true) } }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(shown) { o ->
                ElevatedCard(Modifier.fillMaxWidth().clickable { expanded = if (expanded == o.name) "" else o.name }) {
                    Column(Modifier.padding(16.dp)) {
                        Text(o.name, style = MaterialTheme.typography.titleMedium)
                        Text("Openings: ${o.posts.size}", color = MaterialTheme.colorScheme.primary)
                        if (expanded == o.name) o.posts.forEach { p ->
                            TextButton({
                                picked = p to null
                                scope.launch {
                                    val d = withContext(Dispatchers.IO) {
                                        runCatching { JSONObject(get("$API/public-details?id=${p.id}")).getJSONObject("details") }.getOrNull()
                                    }
                                    if (picked?.first == p) picked = p to (d ?: JSONObject())
                                }
                            }) { Text(p.title) }
                        }
                    }
                }
            }
        }
    }

    picked?.let { (p, d) ->
        val file = d?.text("advertisement_file").orEmpty()
        val circular = if (file.isEmpty() || file.startsWith("http")) file else "$SITE/media/" + file.removePrefix("/").removePrefix("media/")
        val site = d?.text("application_site").orEmpty().let { if (it.isEmpty()) PAGE else if (it.startsWith("http")) it else "https://$it" }
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text(p.title) },
            text = {
                Column {
                    if (d == null) Text("Loading details…") else {
                        Text("Vacancy: " + d.text("vacancy").ifEmpty { "Not given" })
                        Text("Deadline: " + d.text("deadline_date").take(10).ifEmpty { "Not given" })
                    }
                    if (circular.isNotEmpty()) TextButton({ picked = null; BrowserState.download(circular, null, null, "application/pdf") }) { Text("Download circular") }
                    TextButton({ picked = null; onSave(p.title, site) }) { Text("Save to Job Information") }
                }
            },
            confirmButton = { TextButton({ picked = null; onOpen(site) }) { Text("Apply") } },
            dismissButton = { TextButton({ picked = null }) { Text("Close") } }
        )
    }
}
