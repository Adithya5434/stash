package com.stash.logger.capture

import com.stash.logger.DebugLog
import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.stash.logger.App
import com.stash.logger.ui.MainActivity

/**
 * Notices likely copy actions, then borrows focus for a moment ([ClipReader]) to read the
 * clipboard, because Android only lets the app in use read it.
 * The log lines never include clipboard contents or screen text.
 */
class ClipService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var source: String? = null
    private var lastSelectionAt = 0L
    private var lastReadAt = 0L
    private var lastApp: String? = null
    private var reader: ClipReader? = null

    /** "Copy", "Cut" and "copied" messages in the phone's own language. */
    private var copyLabels = emptyList<String>()
    private var copiedMessages = emptyList<String>()

    private val read = Runnable { openReader() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        reader = ClipReader(this)
        loadWords()
        Log.i(ClipReader.TAG, "copy detection on, ${copiedMessages.size} translated messages")
        DebugLog.log("clipboard") { "accessibility service on; labels=$copyLabels messages=$copiedMessages" }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        DebugLog.log("event") {
            "${AccessibilityEvent.eventTypeToString(event.eventType)} ${event.packageName} ${event.className} " +
                if (event.isPassword) "(password field)" else if (event.packageName == packageName) "(Stash's own screen)" else if (blacklisted(event.packageName)) "(blacklisted app)" else "text=${event.text} desc=${event.contentDescription} sel=${event.fromIndex}..${event.toIndex}"
        }
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || !(application as App).prefs.logClipboard) return
        val systemUi = pkg == "com.android.systemui" || pkg == "android"
        if (!systemUi) lastApp = pkg

        val words = (event.text.joinToString(" ") + " " + (event.contentDescription ?: "")).trim().lowercase()
        val reason = when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED, AccessibilityEvent.TYPE_VIEW_LONG_CLICKED -> when {
                words.length < 40 && (COPY_WORD.containsMatchIn(words) || copyLabels.any { it in words }) -> "copy button"
                // Selection menus do not always report their label.
                words.isEmpty() && SystemClock.uptimeMillis() - lastSelectionAt < 8000 -> "tap after selecting"
                else -> null
            }
            AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED, AccessibilityEvent.TYPE_ANNOUNCEMENT,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> "copied message".takeIf {
                words.length < 80 && (COPIED_WORD.containsMatchIn(words) || copiedMessages.any { it in words })
            }
            AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED -> {
                if (event.fromIndex != event.toIndex) lastSelectionAt = SystemClock.uptimeMillis()
                null
            }
            else -> null
        } ?: return

        Log.i(ClipReader.TAG, "copy noticed: $reason in $pkg")
        DebugLog.log("clipboard") { "copy noticed: $reason in $pkg" }
        lastSelectionAt = 0
        source = lastApp
        handler.removeCallbacks(read)
        handler.postDelayed(read, 350)
    }

    private fun blacklisted(pkg: CharSequence?): Boolean {
        val prefs = (application as App).prefs
        return pkg?.toString().let { it != null && (it in prefs.clipIgnored || it in prefs.ignored) }
    }

    private fun openReader() {
        // Stash reads its own copies itself; taking focus from it would only disturb its keyboard.
        if (MainActivity.inFront) return
        val now = SystemClock.uptimeMillis()
        // One copy often raises both a button event and a "copied" message.
        if (now - lastReadAt < 1000) return
        lastReadAt = now
        reader?.read(source)
    }

    @SuppressLint("DiscouragedApi")
    private fun loadWords() {
        fun named(owner: String, name: String) = runCatching {
            val res = packageManager.getResourcesForApplication(owner)
            val id = res.getIdentifier(name, "string", owner)
            if (id == 0) null else res.getString(id).trim().trimEnd('.').lowercase()
        }.getOrNull()?.takeIf { it.isNotEmpty() && '%' !in it }

        copyLabels = listOf(android.R.string.copy, android.R.string.cut)
            .map { getString(it).lowercase() }
        copiedMessages = listOfNotNull(
            named("android", "text_copied"),
            named("com.android.systemui", "clipboard_overlay_text_copied"),
        )
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        DebugLog.log("clipboard") { "accessibility service stopped" }
        handler.removeCallbacksAndMessages(null)
        reader?.close()
        super.onDestroy()
    }

    private companion object {
        val COPY_WORD = Regex("""\b(copy|cut)\b""")
        val COPIED_WORD = Regex("""\bcopied\b""")
    }
}
