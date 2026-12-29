package com.stash.logger.ui

import androidx.compose.material3.TextButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.AlertDialog
import com.stash.logger.Prefs
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.stash.logger.App
import kotlinx.coroutines.launch

private val KEEP = listOf(0 to "Forever", 7 to "7 days", 30 to "30 days", 90 to "90 days", 180 to "180 days", 365 to "1 year")

private fun keepLabel(days: Int) = KEEP.firstOrNull { it.first == days }?.second ?: "$days days"

@Composable
fun SettingsScreen(app: App, onSecure: () -> Unit, onPage: (String) -> Unit) {
    val prefs = app.prefs
    val context = LocalContext.current
    // Prefs are plain storage; bumping this redraws the screen after a change.
    var version by remember { mutableStateOf(0) }
    fun changed(action: () -> Unit) { action(); version++ }

    var pickKeep by remember { mutableStateOf(false) }
    /** A shorter history waiting for a yes; 0 when there is none. */
    var shorten by remember { mutableStateOf(0) }

    fun keepFor(days: Int) {
        changed { prefs.keepDays = days }
        // Applied straight away, not only the next time Stash starts.
        app.io.launch { app.cleanUp() }
    }

    val pickImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) Transfer.read(app, uri)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Settings", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            LockButton()
        }
        SectionTitle("Security and privacy")
        Group {
            val lock = when {
                !prefs.hasLock -> "Off"
                prefs.lockType == Prefs.PATTERN -> "Pattern"
                else -> "PIN"
            }
            Item(Ic.Lock, "App lock", lock) { onPage("lock") }
        }
        Group {
            val missing = missingPermissions(context)
            Item(Ic.Shield, "Permissions", if (missing == 0) "All allowed" else "$missing needed") { onPage("permissions") }
        }
        key(version) {
            Group {
                Toggle(Ic.EyeOff, "Block screenshots", prefs.blockScreenshots) { changed { prefs.blockScreenshots = it; onSecure() } }
            }
            SectionTitle("Appearance")
            Group { Item(Ic.Palette, "Theme", prefs.theme) { onPage("theme") } }
            SectionTitle("Logging")
            Group {
                Toggle(Ic.Bell, "Log notifications", prefs.logNotifications) { changed { prefs.logNotifications = it } }
                Toggle(Ic.Clipboard, "Log clipboard", prefs.logClipboard) { changed { prefs.logClipboard = it } }
                Item(Ic.BellOff, "Blacklist apps: notifications", "${prefs.ignored.size}") { onPage("blockNotifications") }
                Item(Ic.Ban, "Blacklist apps: clipboard", "${prefs.clipIgnored.size}") { onPage("blockClipboard") }
                Item(Ic.History, "Keep history", keepLabel(prefs.keepDays)) { pickKeep = true }
            }
        }
        SectionTitle("Data")
        val saveTo = when (prefs.downloadTo) {
            "dcim" -> "DCIM"
            "downloads" -> "Download"
            "custom" -> "Own folder"
            "ask" -> "Ask"
            else -> "Pictures"
        }
        Group { Item(Ic.Download, "Save downloads to", saveTo) { onPage("downloads") } }
        Group { Item(Ic.Share, "Export data", "") { onPage("export") } }
        // Any type is offered: phones label CSV and XML files in too many ways to filter on.
        Group { Item(Ic.File, "Import data", "JSON, CSV, XML") { pickImport.launch(arrayOf("*/*")) } }
        Group { Item(Ic.TrashAll, "Delete all data", "", danger = true) { onPage("erase") } }
        SectionTitle("Advanced")
        Group { Item(Ic.Code, "Developer options", if (prefs.debugLog) "Logging" else "") { onPage("developer") } }
    }

    if (pickKeep) AlertDialog(
        onDismissRequest = { pickKeep = false },
        title = { Text("Keep history") },
        text = {
            Column {
                KEEP.forEach { (days, label) ->
                    fun choose() {
                        pickKeep = false
                        val current = prefs.keepDays
                        // Only a shorter time removes anything, so only that needs a yes.
                        if (days > 0 && (current == 0 || days < current)) shorten = days else keepFor(days)
                    }
                    Row(Modifier.fillMaxWidth().clickable { choose() }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(prefs.keepDays == days, { choose() })
                        Spacer(Modifier.width(8.dp))
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton({ pickKeep = false }) { Text("Cancel") } },
    )
    if (shorten > 0) {
        val chosen = shorten
        val age = keepLabel(chosen)
        ConfirmDialog(
            "Delete older history?",
            "Are you sure? Saved notifications and clipboard items older than $age will be permanently deleted, " +
                "now and from here on. Pinned clipboard items are kept.",
            "Delete", { shorten = 0 },
        ) { keepFor(chosen) }
    }
    ImportDialog(app)
}

@Composable
private fun key(value: Int, content: @Composable () -> Unit) = androidx.compose.runtime.key(value) { content() }

@Composable
fun Group(content: @Composable () -> Unit) {
    CardBox { Column(Modifier.padding(vertical = 4.dp)) { content() } }
}

@Composable
fun Item(icon: ImageVector, label: String, value: String, danger: Boolean = false, onClick: () -> Unit) {
    val tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, tint)
        Spacer(Modifier.width(16.dp))
        Text(label, Modifier.weight(1f), color = if (danger) tint else MaterialTheme.colorScheme.onSurface)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun Toggle(icon: ImageVector, label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon)
        Spacer(Modifier.width(16.dp))
        Text(label, Modifier.weight(1f))
        Switch(on, onChange)
    }
}
