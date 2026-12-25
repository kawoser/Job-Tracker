package com.jobtracker.app

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.foundation.ScrollState
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.time.Instant
import java.time.ZoneOffset

/** Sub-page transition (Job Vault): open = slide over, back = slide away. */
fun pageTransition(forward: Boolean): ContentTransform =
    if (forward) (JvMotion.pushEnter togetherWith JvMotion.pushExit).apply { targetContentZIndex = 1f }
    else (JvMotion.popEnter togetherWith JvMotion.popExit).apply { targetContentZIndex = -1f }

fun fadeTransition(): ContentTransform =
    fadeIn(tween(180)) togetherWith fadeOut(tween(140))

/** Remaining days with a simple count-up animation. */
@Composable
fun DaysBadge(days: Long) {
    when {
        days < 0 -> Text("Expired", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        days == 0L -> Text("Due today", color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        else -> {
            var started by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { started = true }
            val shown by animateIntAsState(
                targetValue = if (started) days.toInt() else 0,
                animationSpec = tween(1100, delayMillis = 150, easing = FastOutSlowInEasing),
                label = "daysLeft"
            )
            // Number + label side by side; number is sized to match the Position text in the tiles
            val posSize = LocalTextStyle.current.fontSize.let { if (it == TextUnit.Unspecified) 16.sp else it }
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("$shown", fontSize = posSize, fontWeight = FontWeight.Bold, color = tileText, modifier = Modifier.alignByBaseline())
                Text(if (days == 1L) "day left" else "days left", fontSize = 10.sp, color = tileSub, modifier = Modifier.alignByBaseline())
            }
        }
    }
}

/** Job Vault tinted card: tint at 10% over the surface, 1dp tint border at 28%, 14dp corners. */
@Composable
fun GBox(
    index: Int,
    modifier: Modifier = Modifier,
    radius: Dp = 14.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val tint = jvTint(index)
    val shape = RoundedCornerShape(radius)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && onClick != null) 0.975f else 1f, tween(JvMotion.PressFeedback, easing = FastOutSlowInEasing), label = "press")
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(tint.copy(alpha = 0.10f).compositeOver(cs.surface), shape)
            .border(1.dp, tint.copy(alpha = 0.28f), shape)
            .then(if (onClick != null) Modifier.clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick) else Modifier)
    ) {
        CompositionLocalProvider(LocalContentColor provides cs.onSurface) { content() }
    }
}

/** Transparent container with a themed outline: the look of every input-taking field. */
@Composable
fun OutlineBox(
    modifier: Modifier = Modifier,
    radius: Dp = 12.dp,
    borderColor: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(radius)
    Box(modifier.clip(shape).border(1.dp, borderColor ?: cs.outline, shape)) {
        CompositionLocalProvider(LocalContentColor provides cs.onSurface) { content() }
    }
}

@Composable
fun fieldColors(): TextFieldColors {
    val cs = MaterialTheme.colorScheme
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        focusedTextColor = cs.onSurface,
        unfocusedTextColor = cs.onSurface,
        focusedLabelColor = cs.primary,
        unfocusedLabelColor = cs.onSurfaceVariant,
        focusedBorderColor = cs.primary,
        unfocusedBorderColor = cs.outline,
        cursorColor = cs.primary,
        focusedTrailingIconColor = cs.primary,
        unfocusedTrailingIconColor = cs.onSurfaceVariant
    )
}

@Composable
fun GTextField(
    index: Int,
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    singleLine: Boolean = true,
    minLines: Int = 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        minLines = minLines,
        keyboardOptions = keyboardOptions,
        visualTransformation = visualTransformation,
        trailingIcon = trailingIcon,
        shape = RoundedCornerShape(12.dp),
        colors = fieldColors(),
        modifier = modifier
    )
}

@Composable
fun GOutlinedButton(index: Int, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    JvOutlinedButton(onClick = onClick, modifier = modifier, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DropdownField(label: String, value: String, options: List<String>, index: Int = 0, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = RoundedCornerShape(12.dp),
            colors = fieldColors(),
            modifier = Modifier.menuAnchor().fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { o ->
                DropdownMenuItem(text = { Text(o) }, onClick = { onSelect(o); expanded = false })
            }
        }
    }
}

/** Upload box with a three-dot menu: Open, Replace, Download, Remove. */
@Composable
fun AttachRow(
    index: Int,
    label: String,
    uploadText: String,
    name: String,
    file: String,
    onPick: () -> Unit = {},
    onRemove: () -> Unit = {},
    readOnly: Boolean = false
) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val hasFile = file.isNotEmpty()

    val saver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(Store.mimeOf(file.ifEmpty { "x.pdf" }))
    ) { uri ->
        if (uri != null && hasFile) {
            try {
                val src = File(Store.pdfDir(ctx), file)
                ctx.contentResolver.openOutputStream(uri)?.use { out -> src.inputStream().use { it.copyTo(out) } }
                Toast.makeText(ctx, "Downloaded", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(ctx, "Could not save the file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    GBox(index, Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 14.dp, top = 4.dp, bottom = 12.dp, end = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontWeight = FontWeight.SemiBold, color = tileText, modifier = Modifier.weight(1f))
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Options", tint = tileText)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Open") }, enabled = hasFile,
                            onClick = { menu = false; openFile(ctx, file) })
                        if (!readOnly) DropdownMenuItem(text = { Text(if (hasFile) "Replace" else "Upload") },
                            onClick = { menu = false; onPick() })
                        DropdownMenuItem(text = { Text("Download") }, enabled = hasFile,
                            onClick = { menu = false; saver.launch(name.ifBlank { file }) })
                        if (!readOnly) DropdownMenuItem(text = { Text("Remove") }, enabled = hasFile,
                            onClick = { menu = false; onRemove() })
                    }
                }
            }
            if (!hasFile) {
                if (readOnly) {
                    Text("Not uploaded", fontSize = 13.sp, color = tileSub, modifier = Modifier.padding(bottom = 4.dp))
                } else {
                    JvOutlinedButton(onClick = onPick, modifier = Modifier.padding(end = 10.dp)) { Text(uploadText) }
                }
            } else {
                Text(
                    name, fontSize = 13.sp, color = tileSub, maxLines = 1,
                    modifier = Modifier.padding(end = 10.dp, bottom = 4.dp).clickable { openFile(ctx, file) }
                )
                if (Store.isImage(file)) {
                    val bmp = remember(file) { Store.preview(ctx, file) }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier.fillMaxWidth().height(150.dp).padding(end = 10.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(onDate: (String) -> Unit, onDismiss: () -> Unit) {
    val st = rememberDatePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                st.selectedDateMillis?.let { ms ->
                    onDate(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString())
                }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    ) { DatePicker(state = st) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(initial: String, onTime: (String) -> Unit, onDismiss: () -> Unit) {
    val parts = initial.split(":")
    val st = rememberTimePickerState(
        initialHour = parts.getOrNull(0)?.toIntOrNull() ?: 23,
        initialMinute = parts.getOrNull(1)?.toIntOrNull() ?: 59,
        is24Hour = false
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onTime("%02d:%02d".format(st.hour, st.minute)); onDismiss() }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        text = { TimePicker(state = st) }
    )
}

/** Alarm-clock style Early Alert: pick a date, then type or dial the hour and minute. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmDialog(
    initialDate: String,
    initialTime: String,
    onSet: (String, String) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    var date by remember { mutableStateOf(initialDate) }
    var typing by remember { mutableStateOf(true) }
    var showDate by remember { mutableStateOf(false) }
    val parts = initialTime.split(":")
    val st = rememberTimePickerState(
        initialHour = parts.getOrNull(0)?.toIntOrNull() ?: 9,
        initialMinute = parts.getOrNull(1)?.toIntOrNull() ?: 0,
        is24Hour = false
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Early Alert") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                GOutlinedButton(3, onClick = { showDate = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (date.isEmpty()) "Select alert date" else "Date: " + Alerts.fmtDate(date))
                }
                if (typing) TimeInput(state = st) else TimePicker(state = st)
                TextButton(onClick = { typing = !typing }) { Text(if (typing) "Use clock" else "Type the time") }
                TextButton(onClick = onRemove) { Text("Remove alert", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (date.isEmpty()) Toast.makeText(ctx, "Select an alert date", Toast.LENGTH_SHORT).show()
                else onSet(date, "%02d:%02d".format(st.hour, st.minute))
            }) { Text("Set") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
    if (showDate) DateDialog(onDate = { date = it }, onDismiss = { showDate = false })
}


/** Text with an optional very thin strikethrough line (0.7dp), drawn at x-height on every line. */
@Composable
fun ThinStrikeText(
    text: String,
    strike: Boolean,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val lineColor = if (color != Color.Unspecified) color else LocalContentColor.current
    Text(
        text, color = color, fontSize = fontSize, fontWeight = fontWeight,
        onTextLayout = { layout = it },
        modifier = modifier.drawWithContent {
            drawContent()
            val l = layout
            if (strike && l != null) {
                val w = 0.7.dp.toPx()
                for (i in 0 until l.lineCount) {
                    val top = l.getLineTop(i)
                    val base = l.getLineBaseline(i)
                    val y = base - (base - top) * 0.32f
                    drawLine(lineColor, Offset(l.getLineLeft(i), y), Offset(l.getLineRight(i), y), strokeWidth = w)
                }
            }
        }
    )
}

/** Pay Grade: choice list only (Grade-1 .. Grade-20) with a visible scroll indicator in the menu. */
@Composable
fun PayGradeField(value: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val thumb = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
    Box(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text("Pay Grade") },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose grade") },
            shape = RoundedCornerShape(12.dp),
            colors = fieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
        Box(Modifier.matchParentSize().clip(RoundedCornerShape(12.dp)).clickable { expanded = true })
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            scrollState = scroll,
            modifier = Modifier
                .widthIn(min = 180.dp)
                .heightIn(max = 240.dp)
                .drawWithContent {
                    drawContent()
                    val max = scroll.maxValue
                    if (max > 0 && max < Int.MAX_VALUE) {
                        val viewH = size.height
                        val totalH = viewH + max
                        val thumbH = (viewH * viewH / totalH).coerceAtLeast(24.dp.toPx())
                        val y = (viewH - thumbH) * (scroll.value.toFloat() / max)
                        val w = 3.dp.toPx()
                        drawRoundRect(
                            thumb,
                            topLeft = Offset(size.width - w - 3.dp.toPx(), y),
                            size = Size(w, thumbH),
                            cornerRadius = CornerRadius(w / 2, w / 2)
                        )
                    }
                }
        ) {
            (1..20).forEach { n ->
                val g = "Grade-$n"
                DropdownMenuItem(
                    text = {
                        Text(
                            g,
                            fontWeight = if (g == value) FontWeight.Bold else FontWeight.Normal,
                            color = if (g == value) MaterialTheme.colorScheme.primary else Color.Unspecified
                        )
                    },
                    onClick = { onSelect(g); expanded = false }
                )
            }
        }
    }
}
