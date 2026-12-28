package com.stash.logger.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private fun dot(index: Int, side: Float) = Offset((index % 3 + 0.5f) * side / 3, (index / 3 + 0.5f) * side / 3)

/** A 3×3 grid to draw on. [onDrawn] gets the dots in order, as digits, when the finger lifts. */
@Composable
fun PatternPad(enabled: Boolean = true, size: Dp = 260.dp, onDrawn: (String) -> Unit) {
    var path by remember { mutableStateOf(listOf<Int>()) }
    var finger by remember { mutableStateOf<Offset?>(null) }
    val done by rememberUpdatedState(onDrawn)
    val colors = MaterialTheme.colorScheme

    Canvas(
        Modifier.size(size).pointerInput(enabled) {
            if (!enabled) return@pointerInput
            fun visit(position: Offset) {
                val side = this.size.width.toFloat()
                val hit = (0..8).firstOrNull { (dot(it, side) - position).getDistance() < side / 9 } ?: return
                if (hit in path) return
                // A straight line over a dot counts that dot too, as on the Android lock screen.
                path.lastOrNull()?.let { last ->
                    val rows = last / 3 + hit / 3
                    val columns = last % 3 + hit % 3
                    val straight = abs(last / 3 - hit / 3) != 1 && abs(last % 3 - hit % 3) != 1
                    if (straight && rows % 2 == 0 && columns % 2 == 0) {
                        val middle = rows / 2 * 3 + columns / 2
                        if (middle !in path) path = path + middle
                    }
                }
                path = path + hit
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                path = emptyList()
                finger = down.position
                visit(down.position)
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) break
                    finger = change.position
                    visit(change.position)
                }
                finger = null
                val drawn = path.joinToString("")
                path = emptyList()
                if (drawn.isNotEmpty()) done(drawn)
            }
        }
    ) {
        val side = this.size.width
        val stroke = 6.dp.toPx()
        path.zipWithNext { a, b -> drawLine(colors.primary, dot(a, side), dot(b, side), stroke, StrokeCap.Round) }
        val end = finger
        if (end != null && path.isNotEmpty()) drawLine(colors.primary.copy(alpha = 0.5f), dot(path.last(), side), end, stroke, StrokeCap.Round)
        for (i in 0..8) {
            val on = i in path
            if (on) drawCircle(colors.primary.copy(alpha = 0.2f), 24.dp.toPx(), dot(i, side))
            drawCircle(if (on) colors.primary else colors.onSurfaceVariant, 8.dp.toPx(), dot(i, side))
        }
    }
}

/** Draw a new pattern twice. */
@Composable
fun PatternDialog(onDismiss: () -> Unit, onSet: (String) -> Unit) {
    var first by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("Draw a pattern through at least 4 dots.") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set a pattern") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(message)
                PatternPad(size = 240.dp) { drawn ->
                    when {
                        first.isEmpty() && drawn.length < 4 -> message = "Too short. Use at least 4 dots."
                        first.isEmpty() -> { first = drawn; message = "Draw it again to confirm." }
                        drawn == first -> { onSet(drawn); onDismiss() }
                        else -> { first = ""; message = "They did not match. Start again." }
                    }
                }
                Text("If you forget it, clearing the app's data is the only way back in.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
