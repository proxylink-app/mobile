package dev.proxylink.core

import android.content.Context
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import dev.proxylink.R

enum class AuthPurpose { SEND, RECEIVE_UNKNOWN, SECURITY_CHANGE }

enum class AuthAvailability { AVAILABLE, NOT_ENROLLED, UNAVAILABLE }

// verification before a sensitive action with the system BiometricPrompt: strong biometrics (fingerprint, face the system rates as
// strong), with the screen lock (PIN, pattern, password) as the backup in the same dialog. the app gets only "succeeded" or "not":
// it never sees, reads or stores biometric data and has no face or fingerprint scanning of its own. this is a presence check, not a
// cryptographic one (no key is bound to it), so it stops another person using the unlocked phone, not someone who modifies the app
object Biometrics {
    const val ALLOWED = BIOMETRIC_STRONG or DEVICE_CREDENTIAL

    // set when an action needed verification and the system cannot offer it; the dialog host of the app explains it
    var unavailableFor by mutableStateOf<AuthPurpose?>(null)

    fun required(p: AuthPurpose): Boolean = when (p) {
        AuthPurpose.SEND -> Link.prefs.authSend
        AuthPurpose.RECEIVE_UNKNOWN -> Link.prefs.authReceiveUnknown
        AuthPurpose.SECURITY_CHANGE -> Link.prefs.authSecurity
    }

    fun availability(ctx: Context): AuthAvailability = when (BiometricManager.from(ctx).canAuthenticate(ALLOWED)) {
        BiometricManager.BIOMETRIC_SUCCESS -> AuthAvailability.AVAILABLE
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> AuthAvailability.NOT_ENROLLED
        else -> AuthAvailability.UNAVAILABLE
    }

    // runs [action] only after a successful verification (or at once when this kind of action does not need one). when verification is
    // needed and cannot be offered the action is NOT done and the user is told why. [escapeIfUnavailable] is for the switches that turn
    // verification itself off: without any lock on the phone they must stay reachable, otherwise the user would be locked out of them
    fun guard(activity: FragmentActivity?, p: AuthPurpose, escapeIfUnavailable: Boolean = false, onUnavailable: () -> Unit = { unavailableFor = p }, onDenied: () -> Unit = {}, action: () -> Unit) {
        if (!required(p)) { action(); return }
        if (activity == null) { onUnavailable(); return }
        if (availability(activity) != AuthAvailability.AVAILABLE) {
            if (escapeIfUnavailable) action() else onUnavailable()
            return
        }
        val (title, sub) = when (p) {
            AuthPurpose.SEND -> R.string.auth_send_title to R.string.auth_send_sub
            AuthPurpose.RECEIVE_UNKNOWN -> R.string.auth_recv_title to R.string.auth_recv_sub
            AuthPurpose.SECURITY_CHANGE -> R.string.auth_sec_title to R.string.auth_sec_sub
        }
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { action() }
            override fun onAuthenticationError(code: Int, msg: CharSequence) {
                // the user closing the dialog is an answer, not an error; everything else (too many attempts, ...) is told once
                if (code != BiometricPrompt.ERROR_USER_CANCELED && code != BiometricPrompt.ERROR_NEGATIVE_BUTTON && code != BiometricPrompt.ERROR_CANCELED) {
                    Toast.makeText(activity, activity.getString(R.string.auth_failed, msg), Toast.LENGTH_LONG).show()
                }
                onDenied()
            }
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(activity.getString(title))
                .setSubtitle(activity.getString(sub))
                .setAllowedAuthenticators(ALLOWED)
                .build(),
        )
    }
}
