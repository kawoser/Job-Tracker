package com.jobtracker.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

class UndoMsg(val id: Long, val text: String, val onUndo: () -> Unit, val onCommit: () -> Unit)

/**
 * One temporary "Undo" toast for the whole app. The delete happens at once; the toast lets the user take it back
 * for a few seconds. Anything that must not be undone later (deleting a file) goes into [onCommit], which runs
 * when the toast times out, is replaced by a newer one, or the app goes to the background.
 */
object Undo {
    var current by mutableStateOf<UndoMsg?>(null)
        private set
    private var counter = 0L

    fun show(text: String, onUndo: () -> Unit, onCommit: () -> Unit = {}) {
        commit()
        current = UndoMsg(++counter, text, onUndo, onCommit)
    }

    fun undo() {
        val c = current ?: return
        current = null
        c.onUndo()
    }

    fun commit() {
        val c = current ?: return
        current = null
        c.onCommit()
    }

    fun expire(id: Long) {
        if (current?.id == id) commit()
    }
}

@Composable
fun UndoToastHost(modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val m = Undo.current
    var last by remember { mutableStateOf<UndoMsg?>(null) }
    LaunchedEffect(m?.id) {
        if (m != null) {
            last = m
            delay(5000)
            Undo.expire(m.id)
        }
    }
    Box(modifier) {
        AnimatedVisibility(
            visible = m != null,
            enter = fadeIn(tween(200)) + slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it / 2 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 2 }
        ) {
            val s = m ?: last
            if (s != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.inverseSurface, contentColor = cs.inverseOnSurface,
                    shadowElevation = 8.dp,
                    modifier = Modifier.widthIn(max = 280.dp)
                ) {
                    Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            s.text, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(vertical = 10.dp)
                        )
                        TextButton(onClick = { Undo.undo() }) {
                            Text("UNDO", color = cs.inversePrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}
