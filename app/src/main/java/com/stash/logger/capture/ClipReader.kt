package com.stash.logger.capture

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.WindowManager
import com.stash.logger.DebugLog

/**
 * Android only lets an app with a focused window read the clipboard. This borrows focus with a
 * one-pixel window of the accessibility service. Unlike opening a screen, the app underneath is
 * not paused or redrawn, and FLAG_ALT_FOCUSABLE_IM leaves its keyboard where it is.
 */
class ClipReader(private val service: AccessibilityService) {
    private val handler = Handler(Looper.getMainLooper())
    private val windows = service.getSystemService(WindowManager::class.java)
    private var window: View? = null
    private val giveUp = Runnable {
        Log.i(TAG, "reading window never got focus")
        DebugLog.log("clipboard") { "reading window never got focus" }
        close()
    }

    fun read(source: String?) {
        if (window != null) return
        val view = object : View(service) {
            override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
                super.onWindowFocusChanged(hasWindowFocus)
                if (!hasWindowFocus || window !== this) return
                Clips.readNow(service, "Automatic", source)
                // Not removed from inside its own focus callback.
                handler.post { close() }
            }
        }
        val params = WindowManager.LayoutParams(
            1, 1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,
            PixelFormat.TRANSLUCENT,
        ).apply { windowAnimations = 0 }
        window = view
        runCatching { windows.addView(view, params) }
            .onSuccess { handler.postDelayed(giveUp, 800) }
            .onFailure {
                window = null
                Log.w(TAG, "could not open the reading window", it)
                DebugLog.log("error") { "could not open the reading window: $it" }
            }
    }

    fun close() {
        handler.removeCallbacks(giveUp)
        val view = window ?: return
        window = null
        runCatching { windows.removeViewImmediate(view) }
    }

    companion object {
        const val TAG = "Stash"
    }
}
