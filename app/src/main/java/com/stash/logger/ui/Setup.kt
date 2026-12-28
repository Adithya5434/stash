package com.stash.logger.ui

import com.stash.logger.Prefs
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.BatteryFull
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Notifications
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.stash.logger.App

private fun enabled(context: Context, setting: String) =
    Settings.Secure.getString(context.contentResolver, setting).orEmpty().contains(context.packageName + "/")

/** How many of the permissions Stash needs are still to be granted. */
fun missingPermissions(context: Context): Int = listOf(
    enabled(context, "enabled_notification_listeners"),
    enabled(context, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
    context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName),
).count { !it }

/** The permission rows, shared by first-run setup and Settings. */
@SuppressLint("BatteryLife")
@Composable
fun PermissionRows() {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    // Re-check after the user comes back from system settings.
    androidx.compose.runtime.DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val notifications = remember(tick) { enabled(context, "enabled_notification_listeners") }
    val accessibility = remember(tick) { enabled(context, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) }
    val battery = remember(tick) { context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName) }

    PermissionRow(Icons.Outlined.Notifications, "Notification access", "Needed to log notifications", notifications) {
        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }
    PermissionRow(Icons.Outlined.ContentPaste, "Clipboard capture (accessibility)", "Turn on \"Stash clipboard capture\"", accessibility) {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }
    PermissionRow(Icons.Outlined.BatteryFull, "Run without battery limits", "Stops the phone from closing Stash", battery) {
        context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")))
    }
    PermissionRow(Icons.Outlined.Info, "Greyed out or \"restricted\"?", "Open App info, tap the three dots, then Allow restricted settings", null) {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
    }
}

@Composable
private fun PermissionRow(icon: ImageVector, title: String, note: String, done: Boolean?, onClick: () -> Unit) {
    CardBox {
        Row(Modifier.clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Tag(
                when (done) { true -> "Allowed"; false -> "Set up"; null -> "Open" },
                if (done == true) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
fun SetupScreen(app: App, onDone: () -> Unit) {
    var setPin by remember { mutableStateOf(false) }
    var hasPin by remember { mutableStateOf(app.prefs.hasLock) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Set up logging", style = MaterialTheme.typography.headlineSmall)
        Text("Everything stays on this phone.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        PermissionRows()
        PermissionRow(Icons.Outlined.Lock, "App lock (optional)", "Protect your history with a PIN", if (hasPin) true else false) { setPin = true }
        Button(onDone, Modifier.fillMaxWidth().padding(top = 16.dp)) { Text("Continue") }
    }
    if (setPin) PinDialog({ setPin = false }) { app.prefs.setLock(Prefs.PIN, it); hasPin = true }
}
