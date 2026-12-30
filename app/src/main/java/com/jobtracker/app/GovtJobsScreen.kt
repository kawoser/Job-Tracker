package com.jobtracker.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
private data class PickedPost(val org: Org, val post: Post, val details: JSONObject?)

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

private fun JSONObject.text(k: String) = if (isNull(k)) "" else optString(k).trim()

private fun normalizeVacancy(d: JSONObject?): String {
    if (d == null || d.optBoolean("vacancy_not_specific", false)) return ""
    val raw = d.text("vacancy")
    return if (raw.equals("not given", true) || raw.equals("null", true)) "" else raw
}

private fun normalizeDeadlineDate(d: JSONObject?): String {
    val raw = d?.text("deadline_date").orEmpty()
    if (raw.isEmpty() || raw.equals("not given", true) || raw.equals("null", true)) return ""
    return runCatching {
        java.time.Instant.parse(raw).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
    }.getOrElse {
        val datePart = raw.take(10)
        if (Regex("""^\d{4}-\d{2}-\d{2}$""").matches(datePart)) datePart else ""
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GovtJobsPage(onOpen: (String) -> Unit, onSave: (Job) -> Unit) {
    val ctx = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    var orgs by remember { mutableStateOf(listOf<Org>()) }
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Loading…") }
    var isRefreshing by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<PickedPost?>(null) }
    val cache = remember { File(ctx.filesDir, "govt_jobs.json") }
    val pullState = rememberPullToRefreshState()

    fun load(fromPull: Boolean = false) = scope.launch {
        if (fromPull) isRefreshing = true
        else if (orgs.isEmpty()) status = "Loading…"
        status = try {
            orgs = withContext(Dispatchers.IO) {
                val body = get("$API/org-list?page=1&limit=500")
                parse(body).also { cache.writeText(body) }
            }
            if (orgs.isEmpty()) "No openings found" else ""
        } catch (e: Exception) {
            if (orgs.isEmpty()) orgs = runCatching { parse(cache.readText()) }.getOrDefault(emptyList())
            (if (orgs.isEmpty()) "Couldn’t load" else "Showing saved list") + " (${e.message})"
        } finally {
            isRefreshing = false
        }
    }
    LaunchedEffect(Unit) { load(fromPull = false) }

    val q = query.trim()
    val shown = orgs.filter { o ->
        q.isEmpty() || o.name.contains(q, true) || o.posts.any { it.title.contains(q, true) }
    }

    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
        // ---- Same themed search bar style as Job Information ----
        OutlineBox(Modifier.fillMaxWidth(), 28.dp, borderColor = cs.primary.copy(alpha = 0.55f)) {
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search organization or job title") },
                leadingIcon = { Icon(PhIcons.MagnifyingGlass, contentDescription = null, modifier = Modifier.size(24.dp)) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "Clear") }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                colors = TextFieldDefaults.colors(
                    focusedTextColor = cs.onSurface,
                    unfocusedTextColor = cs.onSurface,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    cursorColor = cs.primary,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedLeadingIconColor = cs.primary,
                    unfocusedLeadingIconColor = cs.primary,
                    focusedTrailingIconColor = cs.onSurface,
                    unfocusedTrailingIconColor = cs.onSurface,
                    focusedPlaceholderColor = cs.onSurfaceVariant,
                    unfocusedPlaceholderColor = cs.onSurfaceVariant
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (status.isNotEmpty()) {
            Text(
                status,
                fontSize = 12.sp,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp)
            )
        }

        Spacer(Modifier.height(12.dp))

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { load(fromPull = true) },
            state = pullState,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = isRefreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                    containerColor = cs.surfaceContainerHigh,
                    color = cs.primary
                )
            }
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = LocalDockSpace.current + 16.dp)
            ) {
                if (shown.isEmpty()) {
                    item(key = "empty") {
                        Box(
                            Modifier.fillParentMaxHeight(0.75f).fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                when {
                                    status == "Loading…" || isRefreshing -> "Loading government jobs…"
                                    q.isNotEmpty() -> "No jobs match “$q”."
                                    orgs.isEmpty() -> "Pull down to refresh."
                                    else -> "No openings found."
                                },
                                color = cs.onSurfaceVariant,
                                fontSize = 14.sp
                            )
                        }
                    }
                } else {
                    itemsIndexed(shown, key = { idx, o -> "${idx}_${o.name}" }) { i, o ->
                        val isExpanded = expanded == o.name
                        val arrowRotation by animateFloatAsState(
                            targetValue = if (isExpanded) 180f else 0f,
                            animationSpec = tween(220),
                            label = "expandArrow"
                        )
                        val accent = jvTint(i)
                        // Exact same GBox rotating tinted tile style & theme support as Job Information
                        GBox(
                            index = i,
                            modifier = Modifier.fillMaxWidth().animateItem(),
                            onClick = { expanded = if (isExpanded) "" else o.name }
                        ) {
                            Column(
                                Modifier.fillMaxWidth()
                                    .padding(start = 14.dp, top = 12.dp, end = 12.dp, bottom = 12.dp)
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            o.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = tileText,
                                            lineHeight = 21.sp
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "${o.posts.size} ${if (o.posts.size == 1) "opening" else "openings"}",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = accent
                                        )
                                    }
                                    Box(
                                        Modifier.size(32.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(accent.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.KeyboardArrowDown,
                                            contentDescription = if (isExpanded) "Collapse" else "Expand",
                                            tint = accent,
                                            modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = arrowRotation }
                                        )
                                    }
                                }
                                AnimatedVisibility(
                                    visible = isExpanded,
                                    enter = JvMotion.expandEnter,
                                    exit = JvMotion.collapseExit
                                ) {
                                    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        HorizontalDivider(color = accent.copy(alpha = 0.22f), thickness = 1.dp)
                                        o.posts.forEach { p ->
                                            Row(
                                                Modifier.fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(cs.surface.copy(alpha = 0.55f))
                                                    .clickable {
                                                        picked = PickedPost(o, p, null)
                                                        scope.launch {
                                                            val d = withContext(Dispatchers.IO) {
                                                                runCatching {
                                                                    JSONObject(get("$API/public-details?id=${p.id}")).getJSONObject("details")
                                                                }.getOrNull()
                                                            }
                                                            if (picked?.post == p && picked?.org == o) {
                                                                picked = PickedPost(o, p, d ?: JSONObject())
                                                            }
                                                        }
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    p.title,
                                                    color = tileText,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Icon(
                                                    PhIcons.CaretRight,
                                                    contentDescription = null,
                                                    tint = accent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    picked?.let { (org, p, d) ->
        val file = d?.text("advertisement_file").orEmpty()
        val circular = if (file.isEmpty() || file.startsWith("http")) file else "$SITE/media/" + file.removePrefix("/").removePrefix("media/")
        val site = d?.text("application_site").orEmpty().let { if (it.isEmpty()) PAGE else if (it.startsWith("http")) it else "https://$it" }
        val vacancy = normalizeVacancy(d)
        val deadline = normalizeDeadlineDate(d)
        AlertDialog(
            onDismissRequest = { picked = null },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(p.title, fontWeight = FontWeight.Bold)
                    Text(org.name, fontSize = 12.sp, color = cs.onSurfaceVariant, fontWeight = FontWeight.Normal)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (d == null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = cs.primary)
                            Text("Loading details…", color = cs.onSurfaceVariant, fontSize = 13.sp)
                        }
                    } else {
                        Text("Vacancy: " + vacancy.ifEmpty { "Not given" }, fontSize = 14.sp)
                        Text("Deadline: " + deadline.ifEmpty { "Not given" }, fontSize = 14.sp)
                    }
                    if (circular.isNotEmpty()) {
                        JvOutlinedButton(
                            onClick = { picked = null; BrowserState.download(circular, null, null, "application/pdf") },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Download circular") }
                    }
                    JvOutlinedButton(
                        enabled = d != null,
                        onClick = {
                            picked = null
                            onSave(
                                Job(
                                    title = org.name.trim(),
                                    position = p.title.trim(),
                                    url = site.trim(),
                                    vacancy = vacancy,
                                    deadline = deadline
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (d == null) "Loading job details…" else "Save to Job Information") }
                }
            },
            confirmButton = {
                JvButton(onClick = { picked = null; onOpen(site) }) { Text("Apply", modifier = Modifier.padding(horizontal = 8.dp)) }
            },
            dismissButton = {
                TextButton(onClick = { picked = null }) { Text("Close") }
            }
        )
    }
}
