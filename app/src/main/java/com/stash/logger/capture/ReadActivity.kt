package com.stash.logger.capture

import com.stash.logger.DebugLog
import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * An invisible screen that exists only to read the clipboard: Android lets the app in use read it.
 * It closes as soon as it has focus and has read.
 */
class ReadActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val giveUp = Runnable {
        Log.i(TAG, "reading screen never got focus")
        DebugLog.log("clipboard") { "reading screen never got focus" }
        close()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.i(TAG, "reading screen opened")
        handler.postDelayed(giveUp, 1500)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || isFinishing) return
        Clips.readNow(this, "Automatic", intent.getStringExtra(EXTRA_SOURCE))
        close()
    }

    override fun onDestroy() {
        handler.removeCallbacks(giveUp)
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun close() {
        handler.removeCallbacks(giveUp)
        finish()
        overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_SOURCE = "source"
        const val TAG = "Stash"
    }
}
