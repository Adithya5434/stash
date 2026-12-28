package com.stash.logger

import android.os.Bundle
import android.app.Activity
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
            CoroutineExceptionHandler { _, e ->
                android.util.Log.e("Stash", "background task failed", e)
                DebugLog.log("error") { "background task failed\n" + android.util.Log.getStackTraceString(e) }
            }
    )

    override fun onCreate() {
        super.onCreate()
        DebugLog.init(this, prefs.debugLog)
        DebugLog.log("app") { "process started" }
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private fun note(activity: Activity, event: String) = DebugLog.log("screen") { "${activity.javaClass.simpleName} $event" }
            override fun onActivityCreated(a: Activity, state: Bundle?) = note(a, "created")
            override fun onActivityStarted(a: Activity) = note(a, "started")
            override fun onActivityResumed(a: Activity) = note(a, "resumed")
            override fun onActivityPaused(a: Activity) = note(a, "paused")
            override fun onActivityStopped(a: Activity) = note(a, "stopped")
            override fun onActivitySaveInstanceState(a: Activity, out: Bundle) = Unit
            override fun onActivityDestroyed(a: Activity) = note(a, "destroyed")
        })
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
