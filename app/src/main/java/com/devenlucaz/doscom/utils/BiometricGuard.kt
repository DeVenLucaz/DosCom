package com.devenlucaz.doscom.utils

import android.os.Build
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat

/**
 * Optional native `BiometricPrompt` lock (0 KB native code, zero camera permission)
 * protecting backup exports, imports, and destructive mind resets via Android's
 * system fingerprint / face unlock / PIN / pattern credential prompt.
 */
object BiometricGuard {

    private fun allowedAuthenticators(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }
    }

    fun canAuthenticate(activity: AppCompatActivity): Boolean {
        val mgr = BiometricManager.from(activity)
        return mgr.canAuthenticate(allowedAuthenticators()) == BiometricManager.BIOMETRIC_SUCCESS
    }

    /**
     * Runs [onAuthorized] immediately when [lockEnabled] is false or no lock screen credential
     * is configured; otherwise prompts the user with Android's system [BiometricPrompt].
     */
    fun authorizeIfEnabled(
        activity: AppCompatActivity,
        lockEnabled: Boolean,
        title: String,
        subtitle: String,
        onAuthorized: () -> Unit
    ) {
        if (!lockEnabled) {
            onAuthorized()
            return
        }
        val authenticators = allowedAuthenticators()
        val status = BiometricManager.from(activity).canAuthenticate(authenticators)
        if (status != BiometricManager.BIOMETRIC_SUCCESS) {
            Toast.makeText(
                activity,
                "Device screen lock not set — continuing safely.",
                Toast.LENGTH_SHORT
            ).show()
            onAuthorized()
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onAuthorized()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_CANCELED
                    ) {
                        Toast.makeText(activity, errString, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )

        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(authenticators)
            .build()

        prompt.authenticate(info)
    }
}
