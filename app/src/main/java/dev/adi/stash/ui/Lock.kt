package dev.adi.stash.ui

import dev.adi.stash.DebugLog
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import dev.adi.stash.Prefs
import kotlinx.coroutines.delay

private const val WAIT = 30_000L
private const val TOO_MANY = "Too many tries. Wait 30 seconds."
private const val WEAK = BiometricManager.Authenticators.BIOMETRIC_WEAK

@Composable
fun LockScreen(prefs: Prefs, activity: FragmentActivity, promptAtOnce: Boolean = true, title: String = "Stash is locked", onUnlock: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    val pattern = prefs.lockType == Prefs.PATTERN
    val ask = if (pattern) "Draw your pattern" else "Enter your PIN"
    var lockedUntil by remember { mutableStateOf(prefs.lockedUntil) }
    val waiting = lockedUntil != 0L
    var message by remember { mutableStateOf(if (waiting) TOO_MANY else ask) }
    val canUseBiometric = prefs.biometric && BiometricManager.from(activity).canAuthenticate(WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    fun unlock() {
        prefs.lockFailures = 0
        prefs.lockedUntil = 0
        onUnlock()
    }

    fun askBiometric() {
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = unlock()
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(if (title == "Stash is locked") "Unlock Stash" else title)
                .setNegativeButtonText(if (pattern) "Use pattern" else "Use PIN")
                .setAllowedAuthenticators(WEAK)
                .build()
        )
    }

    LaunchedEffect(Unit) { if (canUseBiometric && promptAtOnce) askBiometric() }
    // Slows down guessing after several wrong PINs.
    LaunchedEffect(lockedUntil) {
        if (lockedUntil != 0L) {
            // Capped, as the clock starts again from zero when the phone restarts.
            delay((lockedUntil - SystemClock.elapsedRealtime()).coerceIn(0, WAIT))
            prefs.lockedUntil = 0
            lockedUntil = 0
            message = ask
        }
    }

    fun attempt(secret: String) {
        if (prefs.checkPin(secret)) {
            DebugLog.log("lock") { "unlocked" }
            unlock()
            return
        }
        val failures = prefs.lockFailures + 1
        prefs.lockFailures = failures
        DebugLog.log("lock") { "wrong ${prefs.lockType}, $failures so far" }
        message = if (pattern) "Wrong pattern" else "Wrong PIN"
        if (failures % 3 == 0) {
            lockedUntil = SystemClock.elapsedRealtime() + WAIT
            prefs.lockedUntil = lockedUntil
            message = TOO_MANY
        }
    }

    fun type(digit: String) {
        if (waiting || pin.length >= prefs.pinLength) return
        pin += digit
        if (pin.length < prefs.pinLength) return
        val entered = pin
        pin = ""
        attempt(entered)
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Ic.Lock, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (pattern) {
            Spacer(Modifier.height(24.dp))
            PatternPad(enabled = !waiting) { attempt(it) }
            Spacer(Modifier.height(16.dp))
            if (canUseBiometric) FilledTonalIconButton({ askBiometric() }, Modifier.size(68.dp)) {
                Icon(Ic.Fingerprint, "Fingerprint")
            }
        } else {
            Spacer(Modifier.height(16.dp))
            Text("●".repeat(pin.length).ifEmpty { " " }, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(16.dp))
            listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("bio", "0", "del")).forEach { keys ->
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    keys.forEach { key ->
                        FilledTonalIconButton(
                            onClick = {
                                when (key) {
                                    "bio" -> if (canUseBiometric) askBiometric()
                                    "del" -> pin = pin.dropLast(1)
                                    else -> type(key)
                                }
                            },
                            modifier = Modifier.size(68.dp),
                        ) {
                            when (key) {
                                "bio" -> Icon(Ic.Fingerprint, "Fingerprint")
                                "del" -> Icon(Ic.Backspace, "Delete digit")
                                else -> Text(key, style = MaterialTheme.typography.headlineSmall)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}
