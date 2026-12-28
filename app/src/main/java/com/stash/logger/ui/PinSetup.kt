package com.stash.logger.ui

import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat

private const val SHORTEST = 4
private const val LONGEST = 8

/** A full screen for choosing a PIN: enter it, then enter it again. */
@Composable
fun PinDialog(onDismiss: () -> Unit, onSet: (String) -> Unit) {
    var first by remember { mutableStateOf("") }
    var entry by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val confirming = first.isNotEmpty()
    val colors = MaterialTheme.colorScheme

    fun next() {
        when {
            !confirming -> { first = entry; entry = "" }
            entry == first -> { onSet(entry); onDismiss() }
            else -> { first = ""; entry = ""; error = "The PINs did not match. Start again." }
        }
    }

    SetupDialog(onDismiss) {
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(64.dp).background(colors.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Ic.Lock, null, Modifier.size(28.dp), tint = colors.onPrimaryContainer)
                }
                Spacer(Modifier.height(16.dp))
                Text(if (confirming) "Confirm your PIN" else "Create a PIN", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(8.dp))
                Text(
                    error.ifEmpty { if (confirming) "Enter the same PIN again" else "Use $SHORTEST to $LONGEST digits" },
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                    color = if (error.isEmpty()) colors.onSurfaceVariant else colors.error,
                )
                Spacer(Modifier.height(24.dp))
                // Empty places show the shortest length; more appear as a longer PIN is typed.
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    repeat(maxOf(SHORTEST, if (confirming) first.length else entry.length)) { i ->
                        Box(Modifier.size(16.dp).background(if (i < entry.length) colors.primary else colors.outlineVariant, CircleShape))
                    }
                }
                Spacer(Modifier.weight(1f))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "del")).forEach { keys ->
                        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            keys.forEach { key ->
                                when (key) {
                                    "" -> Spacer(Modifier.size(72.dp))
                                    "del" -> Key(Color.Transparent, { entry = entry.dropLast(1) }) {
                                        Icon(Ic.Backspace, "Delete digit")
                                    }
                                    else -> Key(colors.surfaceVariant, {
                                        if (entry.length < (if (confirming) first.length else LONGEST)) { entry += key; error = "" }
                                    }) { Text(key, style = MaterialTheme.typography.headlineSmall) }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    ::next, Modifier.fillMaxWidth().height(52.dp),
                    enabled = entry.length >= if (confirming) first.length else SHORTEST,
                ) { Text(if (confirming) "Save PIN" else "Continue") }
                Text(
                    "If you forget it, clearing the app's data is the only way back in.",
                    Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
                )
    }
}

/** A full screen with a close button, used to choose a PIN or a pattern. */
@Composable
fun SetupDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // A dialog has its own window: keep the clock and battery icons readable on it.
        val view = LocalView.current
        val light = colors.background.luminance() > 0.5f
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            }
        }
        Surface(Modifier.fillMaxSize(), color = colors.background) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    IconButton(onDismiss) { Icon(Ic.Close, "Cancel") }
                }
                content()
            }
        }
    }
}

@Composable
private fun Key(color: Color, onClick: () -> Unit, content: @Composable () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = color, modifier = Modifier.size(72.dp)) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}
