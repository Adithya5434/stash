package com.stash.logger.capture

import com.stash.logger.DebugLog
import android.app.Notification
import android.app.NotificationChannel
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import com.stash.logger.App
import com.stash.logger.data.Notif
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NotifService : NotificationListenerService() {
    private val app get() = application as App

    override fun onListenerDisconnected() {
        DebugLog.log("notification") { "listener disconnected" }
    }

    override fun onListenerConnected() {
        DebugLog.log("notification") { "listener connected" }
        // Pick up whatever is already showing.
        val current = runCatching { activeNotifications?.toList() }.getOrNull() ?: return
        val showing = current.map { it.key }
        app.io.launch { app.db.notifications().closeMissing(showing, System.currentTimeMillis()) }
        current.forEach { capture(it, currentRanking) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) = capture(sbn, rankingMap)

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap, reason: Int) {
        val at = System.currentTimeMillis()
        DebugLog.log("notification") { "removed ${sbn.key}: ${reasonName(reason)}" }
        app.io.launch {
            val dao = app.db.notifications()
            val row = dao.active(sbn.key) ?: return@launch
            dao.update(row.copy(removedAt = at, removeReason = reasonName(reason)))
        }
    }

    private fun capture(sbn: StatusBarNotification, map: RankingMap) {
        DebugLog.log("notification") {
            val n = sbn.notification
            val skipped = !app.prefs.logNotifications || sbn.packageName == packageName || sbn.packageName in app.prefs.ignored
            "posted ${sbn.key}${if (skipped) " (not saved by your settings)" else ""} channel=${n.channelId} category=${n.category} flags=${n.flags}" +
                if (skipped) "" else "\n" + dump(n.extras, "    ")
        }
        if (!app.prefs.logNotifications || sbn.packageName == packageName || sbn.packageName in app.prefs.ignored) return
        val ranking = Ranking().takeIf { map.getRanking(sbn.key, it) }
        app.io.launch {
            try {
                save(sbn, ranking)
            } catch (e: Exception) {
                Log.e("Stash", "could not store a notification from ${sbn.packageName}", e)
                DebugLog.log("error") { "could not store ${sbn.key}\n" + Log.getStackTraceString(e) }
            }
        }
    }

    private suspend fun save(sbn: StatusBarNotification, ranking: Ranking?) {
        val n = sbn.notification
        val x = n.extras
        fun str(key: String) = x.getCharSequence(key)?.toString().orEmpty()

        val appName = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrDefault(sbn.packageName)
        val title = str(Notification.EXTRA_TITLE).ifEmpty { str(Notification.EXTRA_TITLE_BIG) }
        val lines = x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n").orEmpty()
        val messages = messages(x, Notification.EXTRA_MESSAGES)
        val historic = messages(x, Notification.EXTRA_HISTORIC_MESSAGES)
        val bigText = str(Notification.EXTRA_BIG_TEXT)
        val text = str(Notification.EXTRA_TEXT).ifEmpty { bigText }.ifEmpty { lines }
            .ifEmpty { messages.lastOrNull()?.second.orEmpty() }

        val largeIcon = saveImage(runCatching { n.getLargeIcon()?.bitmap() }.getOrNull())
        @Suppress("DEPRECATION")
        val picture = saveImage(
            runCatching {
                (x.getParcelable<Bitmap>(Notification.EXTRA_PICTURE))
                    ?: x.getParcelable<Icon>(Notification.EXTRA_PICTURE_ICON)?.bitmap()
            }.getOrNull()
        ) ?: saveImage(messageImage(x))

        val channel: NotificationChannel? = ranking?.channel
        val importance = ranking?.importance ?: 3
        val actions = n.actions.orEmpty()

        val sections = JSONArray()
        fun section(name: String, vararg rows: Pair<String, Any?>) {
            val array = JSONArray()
            rows.forEach { (label, value) ->
                val s = value?.toString().orEmpty()
                if (s.isNotEmpty()) array.put(JSONArray().put(label).put(s))
            }
            if (array.length() > 0) sections.put(JSONObject().put("name", name).put("rows", array))
        }

        section(
            "Content",
            "Title" to title,
            "Title (expanded)" to str(Notification.EXTRA_TITLE_BIG),
            "Text" to str(Notification.EXTRA_TEXT),
            "Big text" to bigText,
            "Text lines" to lines,
            "Sub text" to str(Notification.EXTRA_SUB_TEXT),
            "Info text" to str(Notification.EXTRA_INFO_TEXT),
            "Summary" to str(Notification.EXTRA_SUMMARY_TEXT),
            "Ticker" to n.tickerText,
            "Progress" to x.getInt(Notification.EXTRA_PROGRESS_MAX, 0).let { max ->
                if (max > 0) "${x.getInt(Notification.EXTRA_PROGRESS, 0)} / $max" else null
            },
            "Indeterminate progress" to yes(x.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)),
            "Public version title" to n.publicVersion?.extras?.getCharSequence(Notification.EXTRA_TITLE),
            "Public version text" to n.publicVersion?.extras?.getCharSequence(Notification.EXTRA_TEXT),
        )
        section(
            "Conversation",
            "Conversation title" to str(Notification.EXTRA_CONVERSATION_TITLE),
            "Group chat" to yes(x.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION)),
            *historic.toTypedArray(),
            *messages.toTypedArray(),
        )
        section(
            "Actions",
            *actions.mapIndexed { i, a ->
                val extra = buildList {
                    a.remoteInputs?.forEach { add("reply field: ${it.label}") }
                    if (a.semanticAction != Notification.Action.SEMANTIC_ACTION_NONE) add("semantic ${a.semanticAction}")
                    if (a.isContextual) add("contextual")
                }.joinToString()
                "Action ${i + 1}" to (a.title?.toString().orEmpty() + if (extra.isEmpty()) "" else " ($extra)")
            }.toTypedArray(),
            "Tap opens" to n.contentIntent?.describe(),
            "Swipe sends" to n.deleteIntent?.describe(),
            "Full screen" to n.fullScreenIntent?.describe(),
            "Suggested replies" to ranking?.smartReplies?.joinToString(),
            "Suggested actions" to ranking?.smartActions?.joinToString { it.title.toString() },
        )
        section(
            "Timing",
            "Posted" to time(sbn.postTime),
            "App timestamp" to n.`when`.takeIf { it > 0 }?.let(::time),
            "Times out after" to n.timeoutAfter.takeIf { it > 0 }?.let { "$it ms" },
            "Last made a sound" to ranking?.lastAudiblyAlertedMillis?.takeIf { it > 0 }?.let(::time),
        )
        section(
            "System",
            "Package" to sbn.packageName,
            "Posting package" to sbn.opPkg,
            "UID" to sbn.uid,
            "User" to sbn.user,
            "ID" to sbn.id,
            "Tag" to sbn.tag,
            "Key" to sbn.key,
            "Group" to n.group,
            "Group key" to sbn.groupKey,
            "Sort key" to n.sortKey,
            "Template" to str(Notification.EXTRA_TEMPLATE).substringAfterLast('$'),
            "Category" to n.category,
            "Flags" to flagNames(n.flags),
            "Visibility" to when (n.visibility) {
                Notification.VISIBILITY_PUBLIC -> "Public"
                Notification.VISIBILITY_SECRET -> "Secret"
                else -> "Private"
            },
            "Ongoing" to yes(sbn.isOngoing),
            "Clearable" to yes(sbn.isClearable),
            "Number" to n.number.takeIf { it > 0 },
            "Color" to n.color.takeIf { it != 0 }?.let { String.format("#%08X", it) },
            "Shortcut ID" to n.shortcutId,
            "Locus ID" to n.locusId?.id,
            "Bubble" to yes(n.bubbleMetadata != null),
            "Settings text" to n.settingsText,
        )
        section(
            "Channel",
            "Name" to channel?.name,
            "ID" to n.channelId,
            "Description" to channel?.description,
            "Channel group" to channel?.group,
            "Importance" to importanceName(importance),
            "Sound" to channel?.sound,
            "Vibration" to channel?.let { if (it.shouldVibrate()) "On" else "Off" },
            "Lights" to channel?.let { if (it.shouldShowLights()) "On" else "Off" },
            "Shows badge" to channel?.let { if (it.canShowBadge()) "Yes" else "No" },
            "Conversation ID" to channel?.conversationId,
        )
        section(
            "Ranking",
            "Position" to ranking?.rank,
            "Ambient" to yes(ranking?.isAmbient == true),
            "Conversation" to yes(ranking?.isConversation == true),
            "Suspended app" to yes(ranking?.isSuspended == true),
            "Passes Do Not Disturb" to yes(ranking?.matchesInterruptionFilter() == true),
        )

        val now = System.currentTimeMillis()
        val row = Notif(
            sbnKey = sbn.key,
            pkg = sbn.packageName,
            appName = appName,
            title = title,
            text = text,
            searchText = listOf(appName, sbn.packageName, title, text, bigText, lines,
                str(Notification.EXTRA_SUB_TEXT), messages.joinToString("\n") { "${it.first} ${it.second}" })
                .joinToString("\n"),
            category = n.category.orEmpty(),
            importance = importance,
            ongoing = sbn.isOngoing,
            hasImage = largeIcon != null || picture != null,
            hasActions = actions.isNotEmpty(),
            postedAt = sbn.postTime,
            updatedAt = now,
            iconPath = largeIcon,
            picturePath = picture,
            details = sections.toString(),
            rawExtras = dump(x),
        )

        val dao = app.db.notifications()
        val old = dao.active(sbn.key)
        if (old == null) {
            dao.insert(listOf(row))
            return
        }
        // Same notification posted again: keep one card and remember what it said before.
        val history = JSONArray(old.history)
        if (old.title != row.title || old.text != row.text) {
            history.put(JSONObject().put("at", old.updatedAt).put("title", old.title).put("text", old.text))
            while (history.length() > 50) history.remove(0)
        }
        dao.update(
            row.copy(
                id = old.id,
                history = history.toString(),
                iconPath = row.iconPath ?: old.iconPath,
                picturePath = row.picturePath ?: old.picturePath,
                hasImage = row.hasImage || old.hasImage,
            )
        )
    }

    private fun messages(x: Bundle, key: String): List<Pair<String, String>> {
        @Suppress("DEPRECATION")
        val array = x.getParcelableArray(key) ?: return emptyList()
        return array.filterIsInstance<Bundle>().map {
            val sender = it.getCharSequence("sender")?.toString() ?: "Me"
            val body = it.getCharSequence("text")?.toString().orEmpty()
            val type = it.getString("type")?.let { t -> " [$t]" }.orEmpty()
            sender to body + type
        }
    }

    /**
     * Chat apps attach a photo to the message itself, as an address we are allowed to read
     * while the notification is showing. Returns the newest one that can be read.
     */
    private fun messageImage(x: Bundle): Bitmap? {
        @Suppress("DEPRECATION")
        val messages = x.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return null
        return messages.filterIsInstance<Bundle>().asReversed().firstNotNullOfOrNull {
            if (it.getString("type")?.startsWith("image/") != true) return@firstNotNullOfOrNull null
            @Suppress("DEPRECATION")
            val uri = it.getParcelable<Uri>("uri")?.takeIf { u -> u.scheme == ContentResolver.SCHEME_CONTENT }
                ?: return@firstNotNullOfOrNull null
            runCatching { ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri), ::shrink) }
                .onFailure { e ->
                    Log.w("Stash", "could not read a message picture: ${e.javaClass.simpleName}")
                    DebugLog.log("error") { "could not read a message picture $uri: $e" }
                }
                .getOrNull()
        }
    }

    private fun shrink(decoder: ImageDecoder, info: ImageDecoder.ImageInfo, source: ImageDecoder.Source) {
        // Hardware bitmaps cannot be compressed to a file.
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val largest = maxOf(info.size.width, info.size.height)
        if (largest > 1280) {
            decoder.setTargetSize(
                maxOf(1, info.size.width * 1280 / largest), maxOf(1, info.size.height * 1280 / largest),
            )
        }
    }

    private fun Icon.bitmap(): Bitmap? = loadDrawable(this@NotifService)?.toBitmap()

    /** Images are named after their content, so repeated updates do not store copies. */
    private fun saveImage(bitmap: Bitmap?): String? {
        if (bitmap == null) return null
        val scale = minOf(1f, 1280f / maxOf(bitmap.width, bitmap.height))
        val sized = if (scale < 1f) {
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
        } else bitmap
        val bytes = java.io.ByteArrayOutputStream().also { sized.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val name = MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }
        val file = File(File(filesDir, "img").apply { mkdirs() }, "$name.png")
        // A reused file counts as new, so the tidy-up does not take it before its row is stored.
        if (!file.exists()) file.writeBytes(bytes) else file.setLastModified(System.currentTimeMillis())
        return file.absolutePath
    }

    private fun PendingIntent.describe(): String {
        val kind = when {
            isActivity -> "screen"
            isBroadcast -> "broadcast"
            isForegroundService -> "foreground service"
            isService -> "service"
            else -> "intent"
        }
        return "$kind of $creatorPackage"
    }

    private fun dump(bundle: Bundle, indent: String = ""): String = buildString {
        for (key in bundle.keySet().sorted()) {
            @Suppress("DEPRECATION")
            val value = runCatching { bundle.get(key) }.getOrElse { "(unreadable)" }
            append(indent).append(key).append(" = ")
            append(describe(value, "$indent  ")).append('\n')
        }
    }

    private fun describe(value: Any?, indent: String): String = when (value) {
        null -> "null"
        is Bundle -> "\n" + dump(value, indent).trimEnd()
        is Array<*> -> value.joinToString(prefix = "[", postfix = "]") { describe(it, indent) }
        is Iterable<*> -> value.joinToString(prefix = "[", postfix = "]") { describe(it, indent) }
        is IntArray -> value.contentToString()
        is LongArray -> value.contentToString()
        is Bitmap -> "Bitmap ${value.width}x${value.height}"
        else -> value.toString()
    }

    private fun yes(b: Boolean) = if (b) "Yes" else null

    private fun time(ms: Long) = SimpleDateFormat("d MMM yyyy, HH:mm:ss.SSS", Locale.getDefault()).format(Date(ms))

    private fun flagNames(flags: Int) = listOf(
        Notification.FLAG_ONGOING_EVENT to "ongoing",
        Notification.FLAG_INSISTENT to "insistent",
        Notification.FLAG_ONLY_ALERT_ONCE to "alert once",
        Notification.FLAG_AUTO_CANCEL to "auto cancel",
        Notification.FLAG_NO_CLEAR to "no clear",
        Notification.FLAG_FOREGROUND_SERVICE to "foreground service",
        Notification.FLAG_LOCAL_ONLY to "local only",
        Notification.FLAG_GROUP_SUMMARY to "group summary",
        Notification.FLAG_BUBBLE to "bubble",
    ).filter { flags and it.first != 0 }.joinToString { it.second } + " (0x${Integer.toHexString(flags)})"

    private fun importanceName(i: Int) = when (i) {
        0 -> "None"
        1 -> "Minimum"
        2 -> "Low"
        3 -> "Default"
        4 -> "High"
        5 -> "Maximum"
        else -> "Unspecified"
    }

    private fun reasonName(reason: Int) = when (reason) {
        REASON_CLICK -> "Tapped"
        REASON_CANCEL -> "Swiped away"
        REASON_CANCEL_ALL -> "Cleared all"
        REASON_APP_CANCEL, REASON_APP_CANCEL_ALL -> "Removed by the app"
        REASON_LISTENER_CANCEL, REASON_LISTENER_CANCEL_ALL -> "Removed by another listener"
        REASON_TIMEOUT -> "Timed out"
        REASON_SNOOZED -> "Snoozed"
        REASON_GROUP_SUMMARY_CANCELED -> "Group removed"
        REASON_PACKAGE_BANNED -> "Notifications blocked"
        REASON_CHANNEL_BANNED -> "Channel blocked"
        else -> "Reason $reason"
    }
}
