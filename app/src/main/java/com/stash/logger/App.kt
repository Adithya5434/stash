package com.stash.logger

import android.app.Application
import com.stash.logger.capture.ClipImages
import com.stash.logger.data.StashDb
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

class App : Application() {
    val db by lazy { StashDb.create(this) }
    val prefs by lazy { Prefs(this) }

    /** Single-threaded so that two quick updates of one notification cannot both insert a row. */
    val io = CoroutineScope(
        SupervisorJob() + Dispatchers.IO.limitedParallelism(1) +
            CoroutineExceptionHandler { _, e -> android.util.Log.e("Stash", "background task failed", e) }
    )

    override fun onCreate() {
        super.onCreate()
        io.launch { cleanUp() }
    }

    /** Applies the retention setting and removes images that no row points to any more. */
    suspend fun cleanUp() {
        db.clips().retypeCode()
        val days = prefs.keepDays
        if (days > 0) {
            val before = System.currentTimeMillis() - days * 86_400_000L
            db.notifications().deleteOlderThan(before)
            db.clips().deleteOlderThan(before)
        }
        // A picture being saved right now has no row yet, so very new files are left alone.
        val old = System.currentTimeMillis() - 60_000
        fun prune(folder: File, used: Set<String>) {
            folder.listFiles()?.filter { it.absolutePath !in used && it.lastModified() < old }?.forEach { it.delete() }
        }
        prune(File(filesDir, "img"), db.notifications().imagePaths().toHashSet())
        prune(ClipImages.dir(this), db.clips().imagePaths().toHashSet())
    }
}
