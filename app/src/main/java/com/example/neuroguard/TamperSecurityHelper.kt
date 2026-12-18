package com.example.neuroguard

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.text.InputType
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog

object TamperSecurityHelper {

    private const val CAREGIVER_PIN = "1234"

    fun authenticateCaregiver(context: Context, onAuthenticated: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val bm = context.getSystemService(BiometricManager::class.java)
                val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
                if (bm != null && bm.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS) {
                    val prompt = BiometricPrompt.Builder(context)
                        .setTitle("Caregiver Security Unlock")
                        .setSubtitle("Verify fingerprint or device lock to clear Tamper Alert")
                        .setAllowedAuthenticators(authenticators)
                        .build()

                    prompt.authenticate(
                        CancellationSignal(),
                        context.mainExecutor,
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                onAuthenticated()
                            }

                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                                showPinDialog(context, onAuthenticated)
                            }
                        }
                    )
                    return
                }
            } catch (_: Exception) {
            }
        }
        showPinDialog(context, onAuthenticated)
    }

    fun showPinDialog(context: Context, onAuthenticated: () -> Unit) {
        val input = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "Caregiver PIN (1234)"
        }
        AlertDialog.Builder(context)
            .setTitle("Caregiver Tamper Unlock")
            .setMessage("Enter Caregiver PIN to reset lock to SECURED:")
            .setView(input)
            .setPositiveButton("Unlock") { _, _ ->
                if (input.text.toString().trim() == CAREGIVER_PIN) {
                    onAuthenticated()
                } else {
                    Toast.makeText(context, "Invalid Caregiver PIN", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}