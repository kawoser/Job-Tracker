package com.jobtracker.app

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class VaultView(val form: VaultItem?, val group: String?) {
    val depth: Int get() = if (form != null) 2 else if (group != null) 1 else 0
}

/** One tile on the Personal Vault page. [key] is the option name (A–K) or "o:<name>" for Others. */
private data class VaultTile(val key: String, val title: String, val items: List<VaultItem>, val opensGroup: Boolean)

/** Title shown at the top while a tile (option / merged Others name) is open. */
fun vaultGroupTitle(key: String, entries: List<VaultItem>): String =
    entries.firstOrNull { VaultOptions.tileKey(it) == key }?.let {
        if (key.startsWith("o:")) it.subtype.ifBlank { it.category } else it.category
    } ?: "Personal Vault"

/** The blank item the "+" button starts while a tile is open (keeps the option / Others name filled in). */
fun vaultNewItemFor(key: String, entries: List<VaultItem>): VaultItem =
    entries.firstOrNull { VaultOptions.tileKey(it) == key }?.let {
        if (key.startsWith("o:")) VaultItem(category = it.category, subtype = it.subtype) else VaultItem(category = it.category)
    } ?: VaultItem()

/**
 * Builds the tiles: one per option A–K, and one per distinct "Others" name (same name = one tile).
 * Default order = options first, then Others; the user's own order (from dragging) wins when saved.
 */
private fun buildTiles(entries: List<VaultItem>, order: List<String>): List<VaultTile> {
    val tiles = ArrayList<VaultTile>()
    VaultOptions.categories.forEachIndexed { i, c ->
        if (i in 0..10) {
            val items = entries.filter { it.category == c }
            if (items.isNotEmpty()) tiles.add(VaultTile(c, c, items, true))
        }
    }
    entries.filter { VaultOptions.categories.indexOf(it.category) !in 0..10 }
        .groupBy { VaultOptions.tileKey(it) }
        .forEach { (k, items) ->
            val first = items.first()
            tiles.add(VaultTile(k, first.subtype.ifBlank { first.category }, items, items.size > 1))
        }
    val rank = HashMap<String, Int>()
    order.forEachIndexed { i, k -> rank[k] = i }
    return tiles.sortedBy { rank[it.key] ?: Int.MAX_VALUE }
}

@Composable
fun VaultPage(
    entries: List<VaultItem>,
    form: VaultItem?,
    openGroup: String?,
    order: List<String>,
    onReorder: (List<String>) -> Unit,
    onOpenGroup: (String?) -> Unit,
    onOpenForm: (VaultItem?) -> Unit,
    onSave: (VaultItem) -> Unit,
    onDelete: (VaultItem) -> Unit
) {
    var toDelete by remember { mutableStateOf<VaultItem?>(null) }

    AnimatedContent(
        targetState = VaultView(form, openGroup),
        modifier = Modifier.fillMaxSize(),
        transitionSpec = { pageTransition(targetState.depth > initialState.depth) },
        label = "vault"
    ) { view ->
        val f = view.form
        val groupKey = view.group
        val groupItems = if (groupKey != null) entries.filter { VaultOptions.tileKey(it) == groupKey } else emptyList()

        when {
            f != null -> VaultForm(f, onCancel = { onOpenForm(null) }, onSave = onSave)

            groupKey != null && groupItems.isNotEmpty() -> {
                // ---------- Inside one tile (all its saved items) ----------
                val isOthers = groupKey.startsWith("o:")
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = LocalDockSpace.current + 84.dp)
                    ) {
                        itemsIndexed(groupItems, key = { _, v -> v.id }) { i, v ->
                            GBox(i, Modifier.fillMaxWidth().animateItem(), onClick = { onOpenForm(v) }) {
                                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            if (isOthers) v.fileName else v.subtype,
                                            fontWeight = FontWeight.Bold, fontSize = 16.sp, color = tileText, maxLines = 1
                                        )
                                        if (!isOthers) Text(v.fileName, fontSize = 12.sp, color = tileSub, maxLines = 1)
                                    }
                                    IconButton(onClick = { toDelete = v }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = tileText)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                // ---------- Main list: tiles can be held and dragged into any order ----------
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    if (entries.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(bottom = LocalDockSpace.current), contentAlignment = Alignment.Center) {
                            Text("Your vault is empty.\nTap the + button to store a document.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        VaultTileList(
                            entries = entries,
                            order = order,
                            onReorder = onReorder,
                            onOpenGroup = onOpenGroup,
                            onOpenForm = onOpenForm,
                            onDeleteRequest = { toDelete = it }
                        )
                    }
                }
            }
        }
    }

    toDelete?.let { v ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete this document?") },
            text = { Text(if (VaultOptions.kind(v.category) == 2) v.subtype.ifBlank { v.category } else "${v.category} – ${v.subtype}") },
            confirmButton = { TextButton(onClick = { onDelete(v); toDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun VaultTileList(
    entries: List<VaultItem>,
    order: List<String>,
    onReorder: (List<String>) -> Unit,
    onOpenGroup: (String?) -> Unit,
    onOpenForm: (VaultItem?) -> Unit,
    onDeleteRequest: (VaultItem) -> Unit
) {
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val edgePx = with(LocalDensity.current) { 64.dp.toPx() }

    var dragOrder by remember { mutableStateOf<List<String>?>(null) }   // live order while dragging
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragDelta by remember { mutableStateOf(0f) }                    // finger offset from the tile's slot

    val tiles = buildTiles(entries, order)
    val shown = dragOrder?.let { d ->
        val byKey = tiles.associateBy { it.key }
        d.mapNotNull { byKey[it] }.let { list -> if (list.size == tiles.size) list else tiles }
    } ?: tiles
    val shownNow by rememberUpdatedState(shown)
    val onReorderNow by rememberUpdatedState(onReorder)

    // Swap the dragged tile with the neighbour it has been dragged over.
    fun trySwap() {
        val key = draggingKey ?: return
        val keys = dragOrder ?: return
        val infos = listState.layoutInfo.visibleItemsInfo
        val cur = infos.firstOrNull { it.key == key } ?: return
        val center = cur.offset + dragDelta + cur.size / 2f
        val target = infos.firstOrNull { it.key != key && center >= it.offset && center <= it.offset + it.size } ?: return
        val from = keys.indexOf(key)
        val to = keys.indexOf(target.key)
        if (from < 0 || to < 0 || from == to) return
        val moved = keys.toMutableList()
        moved.add(to, moved.removeAt(from))
        dragOrder = moved
        val newOffset = if (to > from) target.offset + target.size - cur.size else target.offset
        dragDelta -= (newOffset - cur.offset)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    // Scroll the list when a tile is held near the top or bottom edge.
    LaunchedEffect(draggingKey) {
        if (draggingKey == null) return@LaunchedEffect
        while (true) {
            val key = draggingKey ?: break
            val info = listState.layoutInfo
            val cur = info.visibleItemsInfo.firstOrNull { it.key == key }
            if (cur != null && dragOrder != null) {
                val center = cur.offset + dragDelta + cur.size / 2f
                val h = info.viewportSize.height.toFloat()
                val step = when {
                    center < edgePx -> -16f
                    center > h - edgePx * 2f -> 16f
                    else -> 0f
                }
                if (step != 0f) {
                    val used = listState.scrollBy(step)
                    dragDelta += used
                    trySwap()
                }
            }
            delay(16)
        }
    }

    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = LocalDockSpace.current + 84.dp)
    ) {
        itemsIndexed(shown, key = { _, t -> t.key }) { i, t ->
            val dragging = draggingKey == t.key
            GBox(
                i,
                Modifier
                    .fillMaxWidth()
                    .pointerInput(t.key) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                dragOrder = shownNow.map { it.key }
                                dragDelta = 0f
                                draggingKey = t.key
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                dragDelta += amount.y
                                trySwap()
                            },
                            onDragEnd = {
                                dragOrder?.let { onReorderNow(it) }
                                dragOrder = null
                                scope.launch {
                                    animate(dragDelta, 0f, animationSpec = tween(160)) { v, _ -> dragDelta = v }
                                    draggingKey = null
                                }
                            },
                            onDragCancel = {
                                dragOrder = null
                                dragDelta = 0f
                                draggingKey = null
                            }
                        )
                    }
                    .animateItem(
                        placementSpec = if (dragging) null
                        else spring<IntOffset>(stiffness = Spring.StiffnessMediumLow)
                    )
                    .zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer {
                        if (dragging) {
                            translationY = dragDelta
                            scaleX = 1.03f
                            scaleY = 1.03f
                            alpha = 0.94f
                        }
                    },
                onClick = {
                    if (t.opensGroup) onOpenGroup(t.key) else onOpenForm(t.items.first())
                }
            ) {
                if (t.opensGroup) {
                    Column(Modifier.padding(16.dp)) {
                        Text(t.title, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = tileText, maxLines = 1)
                        Text(
                            if (t.items.size == 1) "1 item" else "${t.items.size} items",
                            fontSize = 12.sp, color = tileSub
                        )
                    }
                } else {
                    val v = t.items.first()
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t.title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = tileText, maxLines = 1)
                            Text(v.fileName, fontSize = 12.sp, color = tileSub, maxLines = 1)
                        }
                        IconButton(onClick = { onDeleteRequest(v) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = tileText)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VaultForm(item: VaultItem, onCancel: () -> Unit, onSave: (VaultItem) -> Unit) {
    val ctx = LocalContext.current
    var category by remember { mutableStateOf(item.category) }
    var subtype by remember { mutableStateOf(item.subtype) }
    var file by remember { mutableStateOf(item.file) }
    var fileName by remember { mutableStateOf(item.fileName) }
    var error by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            val r = Store.copyAttachment(ctx, it)
            if (r != null) { file = r.first; fileName = r.second }
            else Toast.makeText(ctx, "Could not read file", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        DropdownField("Choice Items", category, VaultOptions.categories, index = 0) {
            if (it != category) subtype = ""
            category = it
        }

        when (VaultOptions.kind(category)) {
            0 -> DropdownField("Select Item", subtype, VaultOptions.eduSubs, index = 1) { subtype = it }
            1 -> DropdownField("Select Item", subtype, VaultOptions.langSubs, index = 1) { subtype = it }
            2 -> GTextField(1, subtype, { subtype = it }, "Enter item name")
            else -> Text("Choose an item above to continue.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }

        AttachRow(
            index = 2,
            label = "Upload File (PDF / JPG / PNG)",
            uploadText = "Upload File",
            name = fileName,
            file = file,
            onPick = { picker.launch(arrayOf("application/pdf", "image/jpeg", "image/png")) },
            onRemove = { file = ""; fileName = "" }
        )

        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)

        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Jv3DButton(onClick = onCancel, filled = false, modifier = Modifier.weight(1f)) { Text("Cancel") }
            Jv3DButton(
                onClick = {
                    when {
                        category.isEmpty() -> error = "Please choose an item"
                        subtype.isBlank() -> error = "Please select or enter the item type"
                        file.isEmpty() -> error = "Please upload a file"
                        else -> onSave(item.copy(category = category, subtype = subtype.trim(), file = file, fileName = fileName))
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text("Save") }
        }
    }
}
