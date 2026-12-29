package dev.adi.stash

import android.content.SharedPreferences
import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class Prefs(context: Context) {
    private val p = context.getSharedPreferences("stash", Context.MODE_PRIVATE)

    var theme: String
        get() = p.getString("theme", "Midnight")!!.let { if (it == "System") "Light" else it }
        set(v) = p.edit().putString("theme", v).apply()
    /** Notification cards show only app, time, title and text. */
    var simpleNotifs: Boolean
        get() = p.getBoolean("simpleNotifs", true)
        set(v) = p.edit().putBoolean("simpleNotifs", v).apply()
    var logNotifications: Boolean
        get() = p.getBoolean("logNotifications", true)
        set(v) = p.edit().putBoolean("logNotifications", v).apply()
    var logClipboard: Boolean
        get() = p.getBoolean("logClipboard", true)
        set(v) = p.edit().putBoolean("logClipboard", v).apply()
    /** Apps whose copies are not saved. */
    var clipIgnored: Set<String>
        get() = p.getStringSet("clipIgnored", emptySet())!!.toSet()
        set(v) = p.edit().putStringSet("clipIgnored", v).apply()
    /** Apps whose notifications are not saved. */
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
    /** Wrong PINs or patterns since the last unlock. */
    var lockFailures: Int
        get() = p.getInt("lockFailures", 0)
        set(v) = p.edit().putInt("lockFailures", v).apply()
    /** When guessing is allowed again, in time since the phone started; 0 when not waiting. */
    var lockedUntil: Long
        get() = p.getLong("lockedUntil", 0)
        set(v) = p.edit().putLong("lockedUntil", v).apply()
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

    var debugLog: Boolean
        get() = p.getBoolean("debugLog", false)
        set(v) = p.edit().putBoolean("debugLog", v).apply()
    /** "pictures", "dcim", "downloads", "custom" or "ask". */
    var downloadTo: String
        get() = p.getString("downloadTo", "pictures")!!
        set(v) = p.edit().putString("downloadTo", v).apply()
    var downloadFolder: String
        get() = p.getString("downloadFolder", "")!!
        set(v) = p.edit().putString("downloadFolder", v).apply()
    var downloadPrefix: String
        get() = p.getString("downloadPrefix", "Stash")!!
        set(v) = p.edit().putString("downloadPrefix", v).apply()

    var pinLength: Int
        get() = p.getInt("pinLength", 4)
        private set(v) = p.edit().putInt("pinLength", v).apply()

    /** The PIN and the pattern share one stored secret; this says which it is. */
    var lockType: String
        get() = p.getString("lockType", PIN)!!
        private set(v) = p.edit().putString("lockType", v).apply()

    val hasLock: Boolean get() = p.contains("pinHash")

    fun setLock(type: String, secret: String?) {
        if (secret != null) lockType = type
        setPin(secret)
    }

    // Held in a field: Android only keeps a weak reference to listeners.
    private val changes = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
        val private = key == null || key.startsWith("pinHash") || key.startsWith("pinSalt")
        if (!private) DebugLog.log("setting") { "$key = ${prefs.all[key]}" }
    }

    init {
        p.registerOnSharedPreferenceChangeListener(changes)
    }

    private fun setPin(pin: String?) {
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

    companion object {
        const val PIN = "pin"
        const val PATTERN = "pattern"
    }
}
