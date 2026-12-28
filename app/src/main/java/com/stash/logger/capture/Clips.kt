package com.stash.logger.capture

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.util.Log
import com.stash.logger.App
import com.stash.logger.data.Clip
import kotlinx.coroutines.launch

/** Stores clipboard contents. Android only allows reading them while one of our windows has focus. */
object Clips {
    fun readNow(context: Context, method: String, sourceApp: String? = null) {
        val app = context.applicationContext as App
        if (!app.prefs.logClipboard) return
        val manager = context.getSystemService(ClipboardManager::class.java)
        val data = runCatching { manager.primaryClip }.getOrNull()
        Log.i(ReadActivity.TAG, if (data == null) "clipboard read: nothing returned" else "clipboard read: ok")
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
        app.io.launch {
            if (stamp != 0L && stamp == app.prefs.lastClipStamp) return@launch
            val saved = ClipImages.save(app, uri, mime) ?: return@launch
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
                dao.update(old.copy(copiedAt = now, clipStamp = stamp, times = old.times + 1, sourceApp = sourceApp ?: old.sourceApp))
            }
            Log.i(ReadActivity.TAG, "picture saved")
        }
    }

    fun store(
        app: App, text: String, mime: String, label: String, html: String?, uri: String?,
        sensitive: Boolean, sourceApp: String?, method: String, stamp: Long,
    ) {
        if (text.isBlank()) return
        app.io.launch {
            if (stamp != 0L && stamp == app.prefs.lastClipStamp) {
                Log.i(ReadActivity.TAG, "clip already saved")
                return@launch
            }
            app.prefs.lastClipStamp = stamp
            Log.i(ReadActivity.TAG, "clip saved")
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
                    old.copy(copiedAt = now, clipStamp = stamp, times = old.times + 1, sourceApp = sourceApp ?: old.sourceApp)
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
