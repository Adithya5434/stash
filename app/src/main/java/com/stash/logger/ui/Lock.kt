package com.stash.logger.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.stash.logger.Prefs
import kotlinx.coroutines.delay

private const val WEAK = BiometricManager.Authenticators.BIOMETRIC_WEAK

@Composable
fun LockScreen(prefs: Prefs, activity: FragmentActivity, onUnlock: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("Enter your PIN") }
    var failures by rememberSaveable { mutableStateOf(0) }
    var waiting by remember { mutableStateOf(false) }
    val canUseBiometric = prefs.biometric && BiometricManager.from(activity).canAuthenticate(WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    fun askBiometric() {
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onUnlock()
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Stash")
                .setNegativeButtonText("Use PIN")
                .setAllowedAuthenticators(WEAK)
                .build()
        )
    }

    LaunchedEffect(Unit) { if (canUseBiometric) askBiometric() }
    // Slows down guessing after several wrong PINs.
    LaunchedEffect(waiting) {
        if (waiting) {
            delay(30_000)
            waiting = false
            message = "Enter your PIN"
        }
    }

    fun type(digit: String) {
        if (waiting || pin.length >= prefs.pinLength) return
        pin += digit
        if (pin.length < prefs.pinLength) return
        if (prefs.checkPin(pin)) {
            onUnlock()
            return
        }
        pin = ""
        failures++
        message = "Wrong PIN"
        if (failures % 3 == 0) { waiting = true; message = "Too many tries. Wait 30 seconds." }
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Outlined.Lock, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
        Text("Stash is locked", style = MaterialTheme.typography.titleLarge)
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            "bio" -> Icon(Icons.Outlined.Fingerprint, "Fingerprint")
                            "del" -> Icon(Icons.AutoMirrored.Outlined.Backspace, "Delete digit")
                            else -> Text(key, style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
fun PinDialog(onDismiss: () -> Unit, onSet: (String) -> Unit) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    @Composable
    fun field(value: String, label: String, change: (String) -> Unit) = OutlinedTextField(
        value, { v -> change(v.filter(Char::isDigit).take(8)); error = "" },
        label = { Text(label) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set a PIN") },
        text = {
            Column {
                field(first, "PIN (4 to 8 digits)") { first = it }
                field(second, "Repeat PIN") { second = it }
                Text("If you forget it, clearing the app's data is the only way back in.", style = MaterialTheme.typography.bodySmall)
                if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton({
                when {
                    first.length < 4 -> error = "Use at least 4 digits."
                    first != second -> error = "The PINs do not match."
                    else -> { onSet(first); onDismiss() }
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
