package dev.adi.stash.ui

import androidx.compose.material3.MaterialTheme
import android.content.ClipboardManager
import android.content.SharedPreferences
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import dev.adi.stash.App
import dev.adi.stash.capture.Clips
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    companion object {
        /** True while Stash is the app on screen; the copy watcher leaves it alone then. */
        @Volatile var inFront = false
    }

    private val app get() = application as App
    private var locked by mutableStateOf(false)
    private var theme by mutableStateOf("Midnight")
    private var leftAt = 0L
    private var hasLock by mutableStateOf(false)
    /** After locking by hand the fingerprint prompt waits to be asked for, or it would reopen at once. */
    private var promptAtOnce = true
    private val lockChanges = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> hasLock = app.prefs.hasLock }

    /** A copy made inside Stash, such as from the search box, needs no borrowed focus. */
    private val copied = ClipboardManager.OnPrimaryClipChangedListener {
        Clips.readNow(this, "Inside Stash", packageName)
    }

    override fun onResume() {
        super.onResume()
        inFront = true
        getSystemService(ClipboardManager::class.java).addPrimaryClipChangedListener(copied)
    }

    override fun onPause() {
        inFront = false
        getSystemService(ClipboardManager::class.java).removePrimaryClipChangedListener(copied)
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        theme = app.prefs.theme
        locked = app.prefs.hasLock
        hasLock = locked
        getSharedPreferences("stash", MODE_PRIVATE).registerOnSharedPreferenceChangeListener(lockChanges)
        applyScreenshotRule()
        setContent {
            val dark = paletteFor(theme).dark
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(style, style)
            }
            StashTheme(theme) {
                Surface(Modifier.fillMaxSize()) {
                    var setup by remember { mutableStateOf(!app.prefs.setupDone) }
                    // Keeps tab, search and filters while the lock screen covers them.
                    val holder = rememberSaveableStateHolder()
                    when {
                        locked -> LockScreen(app.prefs, this, promptAtOnce) { locked = false }
                        setup -> SetupScreen(app) { app.prefs.setupDone = true; setup = false }
                        else -> {
                            val quickLock: (() -> Unit)? = if (hasLock) ({ promptAtOnce = false; locked = true }) else null
                            CompositionLocalProvider(LocalQuickLock provides quickLock) {
                                holder.SaveableStateProvider("home") { Home() }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Home() {
        var tab by rememberSaveable { mutableIntStateOf(0) }
        var openNotif by rememberSaveable { mutableStateOf<Long?>(null) }
        var openClip by rememberSaveable { mutableStateOf<Long?>(null) }
        /** A settings page opened on top of the tabs. */
        var page by rememberSaveable { mutableStateOf("") }
        val snackbar = remember { SnackbarHostState() }
        val holder = rememberSaveableStateHolder()

        val notifId = openNotif
        val clipId = openClip
        if (notifId != null) {
            BackHandler { openNotif = null }
            NotifDetail(app, notifId) { openNotif = null }
            return
        }
        if (clipId != null) {
            BackHandler { openClip = null }
            ClipDetail(app, clipId) { openClip = null }
            return
        }
        if (page.isNotEmpty()) {
            val back = { page = if (page == "log") "developer" else "" }
            BackHandler(onBack = back)
            when (page) {
                "lock" -> AppLockPage(app, this, back)
                "theme" -> ThemePage(app, { theme = it }, back)
                "blockNotifications" -> BlacklistPage(
                    "Notification blacklist", "Notifications from ticked apps are not saved.",
                    app.prefs.ignored, { app.prefs.ignored = it }, back,
                )
                "blockClipboard" -> BlacklistPage(
                    "Clipboard blacklist", "Text and pictures copied in ticked apps are not saved.",
                    app.prefs.clipIgnored, { app.prefs.clipIgnored = it }, back,
                )
                "permissions" -> PermissionsPage(back)
                "downloads" -> DownloadsPage(app, back)
                "export" -> ExportPage(app, back)
                "erase" -> ErasePage(app, this, back)
                "developer" -> DeveloperPage(app, { page = "log" }, back)
                else -> LogPage(back)
            }
            return
        }
        BackHandler(enabled = tab != 0) { tab = 0 }

        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
                    listOf(
                        Triple("Notifications", Ic.Bell, Ic.BellOn),
                        Triple("Clipboard", Ic.Clipboard, Ic.ClipboardOn),
                        Triple("Settings", Ic.Settings, Ic.SettingsOn),
                    ).forEachIndexed { i, (label, outlined, filled) ->
                        NavigationBarItem(
                            selected = tab == i, onClick = { tab = i },
                            icon = { Icon(if (tab == i) filled else outlined, null) }, label = { Text(label) },
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                holder.SaveableStateProvider(tab) {
                    when (tab) {
                        0 -> NotifList(app, snackbar) { openNotif = it }
                        1 -> ClipList(app, snackbar) { openClip = it }
                        else -> SettingsScreen(app, ::applyScreenshotRule, onPage = { page = it })
                    }
                }
            }
        }
    }

    private fun applyScreenshotRule() {
        if (app.prefs.blockScreenshots) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onStop() {
        super.onStop()
        leftAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        app.io.launch { app.cleanUp() }
        if (app.prefs.hasLock && leftAt != 0L &&
            SystemClock.elapsedRealtime() - leftAt >= app.prefs.lockAfterSeconds * 1000L
        ) { promptAtOnce = true; locked = true }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Whatever was copied while we were away can be read now.
        if (hasFocus) Clips.readNow(this, "On opening Stash")
    }
}
