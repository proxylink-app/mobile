package dev.proxylink.ui.components

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.provider.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.FragmentActivity
import dev.proxylink.R
import dev.proxylink.core.AuthAvailability
import dev.proxylink.core.AuthPurpose
import dev.proxylink.core.Biometrics

tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

class AuthGuard(private val activity: FragmentActivity?) {
    // runs [action] after the verification the user set up for [purpose] (at once when that purpose needs none)
    // [onNotDone] runs when the action did not happen (the verification was closed or failed, or the system cannot offer it), so that a control that locked itself can unlock
    fun run(purpose: AuthPurpose, escapeIfUnavailable: Boolean = false, onNotDone: () -> Unit = {}, action: () -> Unit) =
        Biometrics.guard(activity, purpose, escapeIfUnavailable, onUnavailable = { Biometrics.unavailableFor = purpose; onNotDone() }, onDenied = onNotDone, action = action)
}

// usage: val guard = rememberAuthGuard(); guard.run(AuthPurpose.SEND) { ... }. the action runs after the verification the user set up for that purpose
@Composable
fun rememberAuthGuard(): AuthGuard {
    val activity = LocalContext.current.findFragmentActivity()
    return remember(activity) { AuthGuard(activity) }
}

// explains why an action was not done: verification was needed and the system cannot offer it. one host per window that uses guards
@Composable
fun AuthUnavailableDialog() {
    val ctx = LocalContext.current
    val purpose = Biometrics.unavailableFor ?: return
    val availability = Biometrics.availability(ctx)
    AppDialog(
        onDismissRequest = { Biometrics.unavailableFor = null },
        title = { Text(stringResource(R.string.auth_unavailable_title)) },
        text = {
            Text(
                stringResource(
                    when {
                        availability == AuthAvailability.NOT_ENROLLED -> R.string.auth_unavailable_none
                        else -> R.string.auth_unavailable_other
                    },
                ) + " " + stringResource(if (purpose == AuthPurpose.SECURITY_CHANGE) R.string.auth_not_done_security else R.string.auth_not_done),
            )
        },
        confirmButton = {
            if (availability == AuthAvailability.NOT_ENROLLED) {
                AppTextButton(onClick = {
                    Biometrics.unavailableFor = null
                    // the system screen to set a PIN, pattern, password or a biometric; the plain security settings where it does not exist
                    val enroll = Intent(Settings.ACTION_BIOMETRIC_ENROLL).putExtra(Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED, Biometrics.ALLOWED)
                    runCatching { ctx.startActivity(enroll) }.onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) } }
                }) { Text(stringResource(R.string.auth_open_settings)) }
            } else AppTextButton(onClick = { Biometrics.unavailableFor = null }) { Text(stringResource(R.string.close)) }
        },
        dismissButton = if (availability == AuthAvailability.NOT_ENROLLED) {
            { AppTextButton(onClick = { Biometrics.unavailableFor = null }) { Text(stringResource(R.string.close)) } }
        } else null,
    )
}
