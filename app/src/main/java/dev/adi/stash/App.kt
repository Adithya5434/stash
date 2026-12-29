package dev.adi.stash

import android.os.Bundle
import android.app.Activity
import android.app.Application
import dev.adi.stash.capture.ClipImages
import dev.adi.stash.data.StashDb
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import java.io.File

class App : Application() {
    val db by lazy { StashDb.create(this) }
    val prefs by lazy { Prefs(this) }

    /** Background work, started in the order it arrives. Use [write] for anything that reads and then saves. */
    val io = CoroutineScope(
        SupervisorJob() + Dispatchers.IO.limitedParallelism(1) +
            CoroutineExceptionHandler { _, e ->
                android.util.Log.e("Stash", "background task failed", e)
                DebugLog.log("error") { "background task failed\n" + android.util.Log.getStackTraceString(e) }
            }
    )

    private val writing = Mutex()

    /**
     * A single thread is not enough: a database call suspends, which lets the next task run in
     * between. This keeps each read-then-save whole, so two updates cannot both insert a row.
     */
    fun write(block: suspend () -> Unit) = io.launch { writing.withLock { block() } }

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
        // The process can live for days, so the retention setting is applied every hour.
        io.launch {
            while (true) {
                cleanUp()
                delay(3_600_000)
            }
        }
    }

    /** Applies the retention setting and removes images that no row points to any more. */
    suspend fun cleanUp() = writing.withLock {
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
