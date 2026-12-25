package com.jobtracker.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The browser's Downloads page: running downloads with progress, then every saved file. Tap a file to open it. */
@Composable
fun DownloadsPanel(onClose: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    LaunchedEffect(Unit) { Downloads.prune() }
    val running = Downloads.active.toList()
    val saved = Downloads.items.toList()

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
            Text("Downloads", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        if (running.isEmpty() && saved.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(top = 56.dp), contentAlignment = Alignment.Center) {
                Text("No downloads yet", color = cs.onSurfaceVariant)
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(running, key = { it.id }) { a -> RunningRow(a) }
            itemsIndexed(saved, key = { _, d -> d.id }) { i, d -> SavedRow(i, d) }
        }
    }
}

@Composable
private fun RunningRow(a: ActiveDownload) {
    val cs = MaterialTheme.colorScheme
    GBox(1, Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(a.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                val bar = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                if (a.total > 0) {
                    LinearProgressIndicator(progress = { (a.done.toFloat() / a.total).coerceIn(0f, 1f) }, modifier = bar)
                } else {
                    LinearProgressIndicator(modifier = bar)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    if (a.total > 0) "${Downloads.fmtSize(a.done)} of ${Downloads.fmtSize(a.total)} · ${(a.done * 100 / a.total).toInt()}%"
                    else "${Downloads.fmtSize(a.done)} downloaded",
                    fontSize = 12.sp, color = cs.onSurfaceVariant
                )
            }
            IconButton(onClick = { Downloads.cancel(a) }) { Icon(Icons.Default.Close, contentDescription = "Cancel download") }
        }
    }
}

@Composable
private fun SavedRow(index: Int, d: DownloadItem) {
    val cs = MaterialTheme.colorScheme
    GBox(index, Modifier.fillMaxWidth(), onClick = { Downloads.open(d) }) {
        Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(cs.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Text(extOf(d.name), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = cs.primary)
            }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(d.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${Downloads.fmtSize(d.size)} · ${Downloads.fmtTime(d.time)}", fontSize = 12.sp, color = cs.onSurfaceVariant)
            }
            IconButton(onClick = {
                val idx = Downloads.items.indexOf(d)
                Downloads.removeFromList(d)
                Undo.show("File deleted", onUndo = { Downloads.restoreToList(d, idx) }, onCommit = { Downloads.deleteFile(d) })
            }) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
        }
    }
}

private fun extOf(name: String): String =
    if (name.contains('.')) name.substringAfterLast('.').uppercase().take(4) else "FILE"
