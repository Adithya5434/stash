package com.stash.logger.data

import android.util.Xml
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.io.Writer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Saved data as files. JSON, CSV and XML carry the same named fields, so each of them can be read
 * back in. Plain text is for reading only. Pictures are not part of any of them.
 */
enum class ExportFormat(val label: String, val extension: String, val mime: String, val hint: String) {
    JSON("JSON", "json", "application/json", "Everything, can be imported again"),
    CSV("CSV", "csv", "text/csv", "Opens in spreadsheets, can be imported again"),
    XML("XML", "xml", "text/xml", "Everything, can be imported again"),
    TEXT("Plain text", "txt", "text/plain", "Easy to read, cannot be imported"),
}

private typealias Fields = LinkedHashMap<String, String?>

private const val TIME = "d MMM yyyy, HH:mm:ss"
private fun readable(ms: Long): String = SimpleDateFormat(TIME, Locale.getDefault()).format(Date(ms))
private val PICTURE_TEXT = Regex("""Image \d+×\d+""")

private fun fields(n: Notif): Fields = linkedMapOf(
    "time" to readable(n.postedAt), "app" to n.appName, "package" to n.pkg, "title" to n.title, "text" to n.text,
    "postedAt" to n.postedAt.toString(), "updatedAt" to n.updatedAt.toString(), "removedAt" to n.removedAt?.toString(),
    "removeReason" to n.removeReason, "category" to n.category, "importance" to n.importance.toString(),
    "ongoing" to n.ongoing.toString(), "hasActions" to n.hasActions.toString(), "key" to n.sbnKey,
    "details" to n.details, "history" to n.history, "rawExtras" to n.rawExtras,
)

private fun fields(c: Clip): Fields = linkedMapOf(
    "time" to readable(c.copiedAt), "sourceApp" to c.sourceApp, "text" to c.text, "type" to c.type, "mime" to c.mime,
    "label" to c.label, "html" to c.html, "uri" to c.uri, "method" to c.method, "copiedAt" to c.copiedAt.toString(),
    "times" to c.times.toString(), "pinned" to c.pinned.toString(), "sensitive" to c.sensitive.toString(),
)

fun writeExport(out: Writer, format: ExportFormat, notifications: List<Notif>, clips: List<Clip>) = when (format) {
    ExportFormat.JSON -> writeJson(out, notifications, clips)
    ExportFormat.CSV -> writeCsv(out, notifications, clips)
    ExportFormat.XML -> writeXml(out, notifications, clips)
    ExportFormat.TEXT -> writeText(out, notifications, clips)
}

private fun writeJson(out: Writer, notifications: List<Notif>, clips: List<Clip>) {
    fun json(f: Fields) = JSONObject().apply {
        f.forEach { (name, value) ->
            val nested = name == "details" || name == "history"
            put(name, if (nested && value != null) runCatching { JSONArray(value) }.getOrDefault(value) else value)
        }
    }.toString()
    fun list(rows: Sequence<Fields>) = rows.forEachIndexed { i, f ->
        out.write(if (i == 0) "\n" else ",\n")
        out.write(json(f))
    }
    out.write("{\"notifications\":[")
    list(notifications.asSequence().map(::fields))
    out.write("\n],\"clipboard\":[")
    list(clips.asSequence().map(::fields))
    out.write("\n]}\n")
}

/** A leading quote stops spreadsheet apps from running a cell as a formula. */
private fun risky(s: String) = s.trimStart('\'').firstOrNull() in listOf('=', '+', '-', '@')

private fun writeCsv(out: Writer, notifications: List<Notif>, clips: List<Clip>) {
    val columns = listOf(
        "kind", "time", "app", "sourceApp", "package", "title", "text", "type", "postedAt", "copiedAt", "updatedAt",
        "removedAt", "removeReason", "category", "importance", "ongoing", "hasActions", "key", "mime", "label", "html",
        "uri", "method", "times", "pinned", "sensitive", "details", "history", "rawExtras",
    )
    fun row(cells: List<String>) {
        out.write(cells.joinToString(",") { "\"" + (if (risky(it)) "'$it" else it).replace("\"", "\"\"") + "\"" })
        out.write("\r\n")
    }
    fun rows(kind: String, f: Fields) = row(columns.map { if (it == "kind") kind else f[it].orEmpty() })
    row(columns)
    notifications.forEach { rows("notification", fields(it)) }
    clips.forEach { rows("clipboard", fields(it)) }
}

/** XML cannot hold most control characters or half of an emoji, so those are dropped. */
private fun escape(s: String) = buildString {
    var i = 0
    while (i < s.length) {
        val c = s.codePointAt(i)
        i += Character.charCount(c)
        when {
            c == '&'.code -> append("&amp;")
            c == '<'.code -> append("&lt;")
            c == '>'.code -> append("&gt;")
            c == '\r'.code -> append("&#13;")
            c == 9 || c == 10 || c in 0x20..0xD7FF || c in 0xE000..0xFFFD || c >= 0x10000 -> appendCodePoint(c)
        }
    }
}

private fun writeXml(out: Writer, notifications: List<Notif>, clips: List<Clip>) {
    fun item(tag: String, f: Fields) {
        out.write("  <$tag>\n")
        f.forEach { (name, value) -> if (value != null) out.write("    <$name>${escape(value)}</$name>\n") }
        out.write("  </$tag>\n")
    }
    out.write("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<stash>\n")
    notifications.forEach { item("notification", fields(it)) }
    clips.forEach { item("clipboard", fields(it)) }
    out.write("</stash>\n")
}

private fun writeText(out: Writer, notifications: List<Notif>, clips: List<Clip>) {
    if (notifications.isNotEmpty()) out.write("NOTIFICATIONS (${notifications.size})\n\n")
    notifications.forEach {
        out.write("${readable(it.postedAt)}  ${it.appName}\n")
        listOf(it.title, it.text).filter { line -> line.isNotBlank() }.forEach { line -> out.write("$line\n") }
        out.write("\n")
    }
    if (clips.isNotEmpty()) out.write("CLIPBOARD (${clips.size})\n\n")
    clips.forEach { out.write("${readable(it.copiedAt)}  ${it.type}\n${it.text}\n\n") }
}

/** What a chosen file holds. [pictures] counts copied pictures, which cannot be restored. */
class Incoming(val notifications: List<Notif>, val clips: List<Clip>, val pictures: Int)

/** Reads JSON, CSV or XML, told apart by how the file starts rather than by its name. */
fun readImport(content: String): Incoming {
    val body = content.removePrefix("\uFEFF").trimStart()
    val records = when (body.firstOrNull()) {
        '{' -> fromJson(body)
        '<' -> fromXml(body)
        else -> fromCsv(body)
    }
    val notifications = mutableListOf<Notif>()
    val clips = mutableListOf<Clip>()
    var pictures = 0
    records.forEach { (isClip, f) ->
        if (!isClip) notification(f)?.let { notifications += it }
        else if (f["type"] == "Image" && PICTURE_TEXT.matches(f["text"].orEmpty())) pictures++
        else clip(f)?.let { clips += it }
    }
    require(notifications.isNotEmpty() || clips.isNotEmpty() || pictures > 0) { "No Stash data was found in this file" }
    return Incoming(notifications, clips, pictures)
}

private fun fromJson(body: String): List<Pair<Boolean, Fields>> {
    val root = JSONObject(body)
    fun list(name: String, isClip: Boolean): List<Pair<Boolean, Fields>> {
        val array = root.optJSONArray(name) ?: return emptyList()
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }.map { item ->
            val f = Fields()
            item.keys().forEach { key -> f[key] = if (item.isNull(key)) null else item.get(key).toString() }
            isClip to f
        }
    }
    return list("notifications", false) + list("clipboard", true)
}

private fun fromXml(body: String): List<Pair<Boolean, Fields>> {
    val parser = Xml.newPullParser()
    parser.setInput(StringReader(body))
    val records = mutableListOf<Pair<Boolean, Fields>>()
    var current: Fields? = null
    var name = ""
    val value = StringBuilder()
    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
            XmlPullParser.START_TAG ->
                if (parser.depth == 2) current = Fields().also { records += (parser.name == "clipboard") to it }
                else if (parser.depth == 3) { name = parser.name; value.clear() }
            XmlPullParser.TEXT, XmlPullParser.ENTITY_REF -> if (parser.depth == 3) value.append(parser.text.orEmpty())
            XmlPullParser.END_TAG -> if (parser.depth == 3) current?.put(name, value.toString())
        }
        event = parser.next()
    }
    return records
}

private fun fromCsv(body: String): List<Pair<Boolean, Fields>> {
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val cell = StringBuilder()
    var quoted = false
    var i = 0
    fun endCell() { row.add(cell.toString()); cell.clear() }
    fun endRow() { endCell(); if (row.size > 1) rows.add(row); row = mutableListOf() }
    while (i < body.length) {
        val c = body[i]
        when {
            quoted && c == '"' && body.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
            c == '"' -> quoted = !quoted
            !quoted && c == ',' -> endCell()
            !quoted && c == '\n' -> endRow()
            !quoted && c == '\r' -> Unit
            else -> cell.append(c)
        }
        i++
    }
    if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
    val header = rows.firstOrNull()?.map { it.trim() }.orEmpty()
    require("kind" in header) { "This is not a Stash export" }
    return rows.drop(1).map { cells ->
        val f = Fields()
        header.forEachIndexed { at, column ->
            val raw = cells.getOrNull(at).orEmpty()
            f[column] = if (raw.startsWith('\'') && risky(raw.drop(1))) raw.drop(1) else raw
        }
        val isClip = f["kind"] == "clipboard"
        // Older exports had one "app" column, and put a clip's type under "title".
        if (isClip && "sourceApp" !in header) { f["sourceApp"] = f["app"]; f["type"] = f["title"] }
        isClip to f
    }
}

private fun Fields.string(name: String) = this[name].orEmpty()
private fun Fields.filled(name: String) = this[name]?.takeIf { it.isNotEmpty() }
private fun Fields.moment(name: String): Long? =
    this[name]?.toLongOrNull() ?: runCatching { SimpleDateFormat(TIME, Locale.getDefault()).parse(string("time"))!!.time }.getOrNull()

/** Rebuilt piece by piece: the detail screen expects exactly this shape. */
private fun cleanDetails(json: String?): String = runCatching {
    val from = JSONArray(json)
    val to = JSONArray()
    for (i in 0 until from.length()) {
        val section = from.getJSONObject(i)
        val rows = section.getJSONArray("rows")
        val kept = JSONArray()
        for (r in 0 until rows.length()) rows.getJSONArray(r).let { kept.put(JSONArray().put(it.getString(0)).put(it.getString(1))) }
        to.put(JSONObject().put("name", section.getString("name")).put("rows", kept))
    }
    to.toString()
}.getOrDefault("[]")

private fun cleanHistory(json: String?): String = runCatching {
    val from = JSONArray(json)
    val to = JSONArray()
    for (i in 0 until from.length()) {
        val old = from.getJSONObject(i)
        // "at" goes first: the per-app message count looks for it there.
        to.put(JSONObject().put("at", old.getLong("at")).put("title", old.optString("title")).put("text", old.optString("text")))
    }
    to.toString()
}.getOrDefault("[]")

private fun notification(f: Fields): Notif? {
    val posted = f.moment("postedAt") ?: return null
    val app = f.filled("app") ?: f.filled("package") ?: return null
    val updated = f["updatedAt"]?.toLongOrNull() ?: posted
    val history = cleanHistory(f["history"])
    val pkg = f.filled("package").orEmpty()
    return Notif(
        // Marked so that a live notification never takes over an imported card.
        sbnKey = "import:" + f.string("key").removePrefix("import:"),
        pkg = pkg,
        appName = app,
        title = f.string("title"),
        text = f.string("text"),
        searchText = listOf(app, pkg, f.string("title"), f.string("text"), history).joinToString("\n"),
        category = f.string("category"),
        importance = f["importance"]?.toIntOrNull() ?: 3,
        ongoing = f["ongoing"].toBoolean(),
        hasImage = false,
        hasActions = f["hasActions"].toBoolean(),
        postedAt = posted,
        updatedAt = updated,
        removedAt = f["removedAt"]?.toLongOrNull() ?: updated,
        removeReason = f.filled("removeReason"),
        details = cleanDetails(f["details"]),
        rawExtras = f.string("rawExtras"),
        history = history,
    )
}

private fun clip(f: Fields): Clip? {
    val text = f.filled("text") ?: return null
    val copied = f.moment("copiedAt") ?: return null
    return Clip(
        text = text, type = f.filled("type") ?: "Text", mime = f.filled("mime") ?: "text/plain", label = f.string("label"),
        html = f.filled("html"), uri = f.filled("uri"), sensitive = f["sensitive"].toBoolean(),
        sourceApp = f.filled("sourceApp"), method = f.filled("method") ?: "Imported", clipStamp = 0, copiedAt = copied,
        times = f["times"]?.toIntOrNull() ?: 1, pinned = f["pinned"].toBoolean(),
    )
}

/**
 * Adds what is not saved yet and returns how many of each were added. Times are compared to the
 * second, which is all that older CSV files recorded.
 */
suspend fun addImport(db: StashDb, incoming: Incoming): Pair<Int, Int> {
    val existing = db.notifications().all()
    // Older CSV files name the app but not its package.
    val packages = existing.associate { it.appName to it.pkg }
    fun id(n: Notif) = listOf(n.appName, n.postedAt / 1000, n.title, n.text)
    val saved = existing.mapTo(HashSet()) { id(it) }
    val notifications = incoming.notifications.filter { saved.add(id(it)) }
        .map { if (it.pkg.isEmpty()) it.copy(pkg = packages[it.appName] ?: it.appName) else it }

    fun id(c: Clip) = c.text to c.copiedAt / 1000
    val copied = db.clips().all().mapTo(HashSet()) { id(it) }
    val clips = incoming.clips.filter { copied.add(id(it)) }

    notifications.chunked(200).forEach { db.notifications().insert(it) }
    clips.chunked(200).forEach { db.clips().insert(it) }
    return notifications.size to clips.size
}
