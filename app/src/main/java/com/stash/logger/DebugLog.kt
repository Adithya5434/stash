package com.stash.logger

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * The developer log: what Stash sees and does, kept in a private file while the option is on.
 * It holds notification and clipboard contents, so it only leaves the phone if the user shares it.
 */
object DebugLog {
    private const val MAX_BYTES = 4L * 1024 * 1024
    private val writer = Executors.newSingleThreadExecutor()
    private lateinit var folder: File

    @Volatile
    var on = false

    fun init(context: Context, enabled: Boolean) {
        folder = File(context.filesDir, "debug")
        on = enabled
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // Written directly: the process is about to end.
            if (on) runCatching { append(line("CRASH", "on ${thread.name}\n${Log.getStackTraceString(error)}")) }
            previous?.uncaughtException(thread, error)
        }
    }

    /** The message is only built when logging is on. */
    fun log(area: String, message: () -> String) {
        if (!on) return
        val text = line(area, message())
        writer.execute { runCatching { append(text) } }
    }

    fun header() = log("app") { "logging started on ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}" }

    private fun line(area: String, message: String) =
        "${SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(Date())} [$area] $message\n"

    @Synchronized
    private fun append(text: String) {
        folder.mkdirs()
        val current = current()
        if (current.length() > MAX_BYTES) {
            val old = File(folder, "stash-debug-old.log")
            old.delete()
            current.renameTo(old)
        }
        current().appendText(text)
    }

    fun current() = File(folder, "stash-debug.log")

    fun size(): Long = folder.listFiles()?.sumOf { it.length() } ?: 0

    /** Older entries first. */
    fun readAll(): String = listOf(File(folder, "stash-debug-old.log"), current()).filter { it.exists() }.joinToString("") { it.readText() }

    /** One file holding everything, for sharing. */
    fun combined(): File {
        folder.mkdirs()
        return File(folder, "stash-debug-export.txt").apply { delete(); writeText(readAll()) }
    }

    fun clear() {
        folder.listFiles()?.forEach { it.delete() }
    }
}
