package dev.adi.stash.capture

import dev.adi.stash.DebugLog
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.util.Log
import dev.adi.stash.App
import dev.adi.stash.data.Clip
import kotlinx.coroutines.launch

/** Stores clipboard contents. Android only allows reading them while one of our windows has focus. */
object Clips {
    fun readNow(context: Context, method: String, sourceApp: String? = null) {
        val app = context.applicationContext as App
        if (!app.prefs.logClipboard) return
        val manager = context.getSystemService(ClipboardManager::class.java)
        if (sourceApp != null && sourceApp in app.prefs.clipIgnored) {
            val stamp = runCatching { manager.primaryClipDescription?.timestamp }.getOrNull() ?: return
            app.io.launch { app.prefs.lastClipStamp = stamp }
            DebugLog.log("clipboard") { "copy from blacklisted $sourceApp, not saved" }
            return
        }
        val data = runCatching { manager.primaryClip }.getOrNull()
        Log.i(ClipReader.TAG, if (data == null) "clipboard read: nothing returned" else "clipboard read: ok")
        DebugLog.log("clipboard") {
            val d = data?.description ?: return@log "read ($method): nothing returned"
            val hidden = d.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true
            "read ($method, from $sourceApp): $d" + if (hidden) " content hidden (sensitive)" else " items=${(0 until data.itemCount).map { i -> data.getItemAt(i).let { it.text ?: it.uri ?: it.htmlText ?: it.intent } }}"
        }
        if (data == null) return
        save(app, data, method, sourceApp)
    }

    private fun save(app: App, data: ClipData, method: String, sourceApp: String?) {
        if (data.itemCount == 0) return
        val item = data.getItemAt(0)
        val description = data.description
        if (description.label == "Stash") return
        val uri = item.uri
        if (uri != null && uri.scheme == ContentResolver.SCHEME_CONTENT) {
            val type = runCatching { app.contentResolver.getType(uri) }.getOrNull()
                ?: (0 until description.mimeTypeCount).map { description.getMimeType(it) }.firstOrNull { it.startsWith("image/") }
            if (type?.startsWith("image/") == true) {
                storeImage(app, uri, type, data, method, sourceApp)
                return
            }
        }
        val text = item.text?.toString() ?: item.uri?.toString() ?: item.htmlText ?: item.intent?.toUri(0) ?: return
        val mime = (0 until description.mimeTypeCount).joinToString { description.getMimeType(it) }
        store(
            app, text, mime, description.label?.toString().orEmpty(), item.htmlText, item.uri?.toString(),
            description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true,
            sourceApp, method, description.timestamp,
        )
    }

    private fun storeImage(app: App, uri: Uri, mime: String, data: ClipData, method: String, sourceApp: String?) {
        val description = data.description
        val stamp = description.timestamp
        val label = description.label?.toString().orEmpty()
        val sensitive = description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true
        app.write {
            if (stamp != 0L && stamp == app.prefs.lastClipStamp) return@write
            val saved = ClipImages.save(app, uri, mime) ?: return@write
            app.prefs.lastClipStamp = stamp
            val dao = app.db.clips()
            val now = System.currentTimeMillis()
            val old = dao.byImage(saved.path)
            if (old == null) {
                dao.insert(
                    listOf(
                        Clip(
                            text = saved.description, type = "Image", mime = mime, label = label, html = null,
                            uri = uri.toString(), sensitive = sensitive, sourceApp = sourceApp, method = method,
                            clipStamp = stamp, copiedAt = now, imagePath = saved.path,
                        )
                    )
                )
            } else {
                dao.update(
                    old.copy(
                        copiedAt = now, clipStamp = stamp, times = old.times + 1, sourceApp = sourceApp ?: old.sourceApp,
                        sensitive = old.sensitive || sensitive,
                    )
                )
            }
            Log.i(ClipReader.TAG, "picture saved")
            DebugLog.log("clipboard") { "picture saved: ${saved.description}" }
        }
    }

    fun store(
        app: App, text: String, mime: String, label: String, html: String?, uri: String?,
        sensitive: Boolean, sourceApp: String?, method: String, stamp: Long,
    ) {
        if (text.isBlank()) return
        app.write {
            if (stamp != 0L && stamp == app.prefs.lastClipStamp) {
                Log.i(ClipReader.TAG, "clip already saved")
                DebugLog.log("clipboard") { "already saved, skipped" }
                return@write
            }
            // Shared text has no stamp and must not forget which clipboard content was handled.
            if (stamp != 0L) app.prefs.lastClipStamp = stamp
            Log.i(ClipReader.TAG, "clip saved")
            DebugLog.log("clipboard") { "saved, ${text.length} characters" }
            val dao = app.db.clips()
            val now = System.currentTimeMillis()
            val old = dao.byText(text)
            when {
                old == null -> dao.insert(
                    listOf(
                        Clip(
                            text = text, type = typeOf(text), mime = mime, label = label, html = html, uri = uri,
                            sensitive = sensitive, sourceApp = sourceApp, method = method,
                            clipStamp = stamp, copiedAt = now,
                        )
                    )
                )
                else -> dao.update(
                    old.copy(
                        copiedAt = now, clipStamp = stamp, times = old.times + 1, sourceApp = sourceApp ?: old.sourceApp,
                        sensitive = old.sensitive || sensitive,
                    )
                )
            }
        }
    }

    fun typeOf(text: String): String {
        val t = text.trim()
        return when {
            Regex("""(?i)^(https?://|www\.)\S+$""").matches(t) -> "Link"
            Regex("""^[\w.+-]+@[\w-]+\.[\w.-]+$""").matches(t) -> "Email"
            Regex("""^\+?[\d\s().-]{3,}$""").matches(t) -> "Number"
            else -> "Text"
        }
    }
}
