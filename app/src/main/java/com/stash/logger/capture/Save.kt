package com.stash.logger.capture

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.TileService
import android.widget.Toast
import com.stash.logger.App

/** Manual save: from the Share menu, or from the quick settings tile. */
class SaveActivity : Activity() {
    private var done = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.action != Intent.ACTION_SEND) return
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        if (text != null) {
            val now = System.currentTimeMillis()
            Clips.store(application as App, text, intent.type ?: "text/plain", "", null, null, false, null, "Shared", now)
        }
        finishWith(if (text != null) "Saved to Stash" else "Nothing to save")
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || done || intent.action == Intent.ACTION_SEND) return
        Clips.readNow(this, "Quick tile")
        finishWith("Clipboard saved to Stash")
    }

    private fun finishWith(message: String) {
        done = true
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        finish()
    }
}

class SaveTile : TileService() {
    @Suppress("DEPRECATION")
    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val intent = Intent(this, SaveActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            startActivityAndCollapse(intent)
        }
    }
}
