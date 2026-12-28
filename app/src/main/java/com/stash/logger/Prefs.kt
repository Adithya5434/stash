package com.stash.logger

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class Prefs(context: Context) {
    private val p = context.getSharedPreferences("stash", Context.MODE_PRIVATE)

    var theme: String
        get() = p.getString("theme", "Midnight")!!
        set(v) = p.edit().putString("theme", v).apply()
    var logNotifications: Boolean
        get() = p.getBoolean("logNotifications", true)
        set(v) = p.edit().putBoolean("logNotifications", v).apply()
    var logClipboard: Boolean
        get() = p.getBoolean("logClipboard", true)
        set(v) = p.edit().putBoolean("logClipboard", v).apply()
    var ignored: Set<String>
        get() = p.getStringSet("ignored", emptySet())!!.toSet()
        set(v) = p.edit().putStringSet("ignored", v).apply()
    /** 0 means keep forever. */
    var keepDays: Int
        get() = p.getInt("keepDays", 0)
        set(v) = p.edit().putInt("keepDays", v).apply()
    var lockAfterSeconds: Int
        get() = p.getInt("lockAfter", 0)
        set(v) = p.edit().putInt("lockAfter", v).apply()
    var biometric: Boolean
        get() = p.getBoolean("biometric", true)
        set(v) = p.edit().putBoolean("biometric", v).apply()
    var blockScreenshots: Boolean
        get() = p.getBoolean("secure", false)
        set(v) = p.edit().putBoolean("secure", v).apply()
    var setupDone: Boolean
        get() = p.getBoolean("setupDone", false)
        set(v) = p.edit().putBoolean("setupDone", v).apply()

    /** Identifies the clipboard content handled last, so re-reading it does nothing. */
    var lastClipStamp: Long
        get() = p.getLong("lastClipStamp", 0)
        set(v) = p.edit().putLong("lastClipStamp", v).apply()

    var pinLength: Int
        get() = p.getInt("pinLength", 4)
        private set(v) = p.edit().putInt("pinLength", v).apply()

    val hasPin: Boolean get() = p.contains("pinHash")

    fun setPin(pin: String?) {
        if (pin == null) {
            p.edit().remove("pinHash").remove("pinSalt").apply()
            return
        }
        pinLength = pin.length
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        p.edit()
            .putString("pinSalt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("pinHash", Base64.encodeToString(hash(pin, salt), Base64.NO_WRAP))
            .apply()
    }

    fun checkPin(pin: String): Boolean {
        val salt = Base64.decode(p.getString("pinSalt", null) ?: return false, Base64.NO_WRAP)
        val expected = Base64.decode(p.getString("pinHash", null) ?: return false, Base64.NO_WRAP)
        return MessageDigest.isEqual(expected, hash(pin, salt))
    }

    private fun hash(pin: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, 60_000, 256)).encoded
}
