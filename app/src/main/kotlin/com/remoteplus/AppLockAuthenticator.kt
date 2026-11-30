package com.remoteplus

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.coroutineScope
import com.remoteplus.core.database.AppPreferencesRepository
import com.remoteplus.core.designsystem.RemotePlusLayout as Layout
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class PendingPinPrompt(
    val reason: String,
    val onVerified: () -> Unit,
)

class AppLockCoordinator(
    private val activity: FragmentActivity,
    private val preferencesRepo: AppPreferencesRepository,
) {
    fun requestAuth(
        reason: String,
        onShowPinDialog: (PendingPinPrompt) -> Unit,
        onVerified: () -> Unit,
    ) {
        activity.lifecycle.coroutineScope.launch {
            val prefs = preferencesRepo.preferences.first()
            if (prefs.biometricLockEnabled) {
                val bm = BiometricManager.from(activity)
                val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
                if (bm.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS) {
                    val executor = ContextCompat.getMainExecutor(activity)
                    val prompt = BiometricPrompt(
                        activity,
                        executor,
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                onVerified()
                            }

                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                                if (prefs.appLockPinConfigured) {
                                    onShowPinDialog(PendingPinPrompt(reason, onVerified))
                                }
                            }
                        },
                    )
                    val info = BiometricPrompt.PromptInfo.Builder()
                        .setTitle("Child Lock Verification")
                        .setSubtitle(reason)
                        .setAllowedAuthenticators(authenticators)
                        .build()
                    prompt.authenticate(info)
                    return@launch
                }
            }
            if (prefs.appLockPinConfigured) {
                onShowPinDialog(PendingPinPrompt(reason, onVerified))
            } else {
                // Neither Biometric nor PIN configured yet -> require user to configure PIN or allow manual UI confirmation
                onShowPinDialog(PendingPinPrompt("$reason (no PIN set yet — configure a Child Lock PIN in Settings, or confirm below)", onVerified))
            }
        }
    }
}

@Composable
fun ChildLockPinDialog(
    prompt: PendingPinPrompt?,
    preferencesRepo: AppPreferencesRepository,
    hasPinConfigured: Boolean,
    onDismiss: () -> Unit,
) {
    if (prompt == null) return
    var pinInput by remember(prompt) { mutableStateOf("") }
    var errorMsg by remember(prompt) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Child Lock Protected") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Layout.space8)) {
                Text(prompt.reason, style = MaterialTheme.typography.bodyMedium)
                if (hasPinConfigured) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it.filter { c -> c.isDigit() }.take(12) },
                        label = { Text("Enter Child Lock PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    errorMsg?.let { msg ->
                        Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    Text(
                        text = "Tip: Set a dedicated Child Lock PIN or enable Biometric in Settings -> Child Lock Security.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (!hasPinConfigured) {
                        val cb = prompt.onVerified
                        onDismiss()
                        cb()
                    } else {
                        scope.launch {
                            if (preferencesRepo.verifyAppLockPin(pinInput)) {
                                val cb = prompt.onVerified
                                onDismiss()
                                cb()
                            } else {
                                errorMsg = "Incorrect PIN. Try again."
                            }
                        }
                    }
                },
                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
            ) {
                Text(if (hasPinConfigured) "Unlock" else "Confirm Unlock")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = Layout.minTouch),
            ) {
                Text("Cancel")
            }
        },
    )
}
