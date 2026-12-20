package services.liberation.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import services.liberation.app.auth.PasskeyAuthHelper
import services.liberation.app.auth.PasskeySignInOutcome
import services.liberation.app.data.ApiClient
import services.liberation.app.data.LoginResult
import services.liberation.app.data.TokenStore
import services.liberation.app.data.UserProfile
import services.liberation.app.ui.theme.AccentOrange
import services.liberation.app.ui.theme.ErrorRed
import services.liberation.app.ui.theme.SurfaceDark
import services.liberation.app.ui.theme.TextPrimary
import services.liberation.app.ui.theme.TextSecondary

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun LoginScreen(
    api: ApiClient,
    tokenStore: TokenStore,
    externalError: String? = null,
    externalBusy: Boolean = false,
    onSignedIn: (token: String, user: UserProfile) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var mfaToken by remember { mutableStateOf<String?>(null) }
    var mfaTypes by remember { mutableStateOf<List<String>>(emptyList()) }
    var activeMfaMethod by remember { mutableStateOf("totp") }
    var totpCode by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var suggestBrowserFallback by remember { mutableStateOf(false) }

    val busy = loading || externalBusy

    fun launchBrowserSignIn() {
        error = null
        suggestBrowserFallback = false
        try {
            val pkce = PasskeyAuthHelper.generatePkceRequest()
            tokenStore.savePendingPkce(pkce.codeVerifier, pkce.state)
            val url = api.buildBrowserAuthorizeUrl(pkce.codeChallenge, pkce.state)
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        } catch (exc: Exception) {
            error = exc.message ?: "Could not open browser for sign-in."
        }
    }

    fun runNativePasskeySignIn(forMfaToken: String? = null) {
        val activity = context.findActivity()
        if (activity == null) {
            error = "Unable to launch passkey prompt. Try 'Sign in via Browser'."
            suggestBrowserFallback = true
            return
        }
        error = null
        suggestBrowserFallback = false
        loading = true
        scope.launch {
            try {
                val challenge = api.beginPasskeyAuth(mfaToken = forMfaToken)
                when (val outcome = PasskeyAuthHelper.requestNativePasskey(activity, challenge.publicKeyJson)) {
                    is PasskeySignInOutcome.Success -> {
                        val res = api.completePasskeyAuth(challenge.challengeId, outcome.assertionJson)
                        onSignedIn(res.token, res.user)
                    }
                    PasskeySignInOutcome.Cancelled -> {
                        // User cancelled the system prompt — stay quietly on screen.
                    }
                    is PasskeySignInOutcome.NoProviderOrNoCredential -> {
                        error = outcome.reason
                        suggestBrowserFallback = true
                    }
                    is PasskeySignInOutcome.Error -> {
                        error = outcome.message
                        suggestBrowserFallback = true
                    }
                }
            } catch (exc: Exception) {
                error = exc.message ?: "Passkey sign-in failed."
            } finally {
                loading = false
            }
        }
    }

    // Automatically launch native Passkey prompt when password login requires WebAuthn MFA.
    LaunchedEffect(mfaToken, activeMfaMethod) {
        val pending = mfaToken
        if (pending != null && activeMfaMethod == "webauthn") {
            runNativePasskeySignIn(forMfaToken = pending)
        }
    }

    val shownError = error ?: externalError

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Default.Bolt,
            contentDescription = null,
            tint = AccentOrange,
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Liberation.Services",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Pay Paraguay QR with Bitcoin Lightning & manage your services",
            color = TextSecondary,
            fontSize = 14.sp,
        )
        Spacer(Modifier.height(28.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                if (mfaToken == null) {
                    Text("Sign In", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(16.dp))

                    // Direct 1-tap passwordless Passkey button
                    Button(
                        onClick = { runNativePasskeySignIn(forMfaToken = null) },
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) {
                        if (busy) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Sign in with a Passkey", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { launchBrowserSignIn() },
                        enabled = !busy,
                        border = BorderStroke(1.dp, TextSecondary.copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Icon(
                            Icons.Default.OpenInBrowser,
                            contentDescription = null,
                            tint = TextPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Sign in via Browser (Passkey / Security Key)",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = TextSecondary.copy(alpha = 0.25f))
                        Text(
                            "  or email & password  ",
                            color = TextSecondary,
                            fontSize = 12.sp,
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f), color = TextSecondary.copy(alpha = 0.25f))
                    }
                    Spacer(Modifier.height(16.dp))

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (!shownError.isNullOrBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(shownError, color = ErrorRed, fontSize = 13.sp)
                        if (suggestBrowserFallback) {
                            Spacer(Modifier.height(8.dp))
                            TextButton(
                                onClick = { launchBrowserSignIn() },
                                enabled = !busy,
                            ) {
                                Text("Continue with Passkey in Browser →", color = AccentOrange)
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = {
                            error = null
                            suggestBrowserFallback = false
                            loading = true
                            scope.launch {
                                try {
                                    when (val res = api.login(email, password)) {
                                        is LoginResult.Success -> onSignedIn(res.token, res.user)
                                        is LoginResult.MfaRequired -> {
                                            mfaTypes = res.mfaTypes
                                            activeMfaMethod = if ("webauthn" in res.mfaTypes) {
                                                "webauthn"
                                            } else {
                                                res.mfaType
                                            }
                                            mfaToken = res.mfaToken
                                            totpCode = ""
                                        }
                                    }
                                } catch (exc: Exception) {
                                    error = exc.message ?: "Sign in failed."
                                } finally {
                                    loading = false
                                }
                            }
                        },
                        enabled = !busy && email.isNotBlank() && password.isNotBlank(),
                        border = BorderStroke(1.dp, AccentOrange.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text("Sign In with Password", color = AccentOrange, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Text("Two-Factor Authentication", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))

                    if (activeMfaMethod == "webauthn") {
                        Text(
                            "Verify your identity using your registered passkey or security key.",
                            color = TextSecondary,
                            fontSize = 13.sp,
                        )
                        if (!shownError.isNullOrBlank()) {
                            Spacer(Modifier.height(12.dp))
                            Text(shownError, color = ErrorRed, fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(20.dp))
                        Button(
                            onClick = { runNativePasskeySignIn(forMfaToken = mfaToken) },
                            enabled = !busy,
                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                        ) {
                            if (busy) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Verify with Passkey", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { launchBrowserSignIn() },
                            enabled = !busy,
                            border = BorderStroke(1.dp, TextSecondary.copy(alpha = 0.4f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, tint = TextPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Sign in via Browser instead", color = TextPrimary, fontSize = 13.sp)
                        }
                        if ("totp" in mfaTypes) {
                            Spacer(Modifier.height(6.dp))
                            TextButton(
                                onClick = {
                                    error = null
                                    suggestBrowserFallback = false
                                    activeMfaMethod = "totp"
                                },
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            ) {
                                Text("Use 6-digit authenticator code instead", color = AccentOrange)
                            }
                        }
                    } else {
                        Text(
                            "Enter the 6-digit code from your authenticator app.",
                            color = TextSecondary,
                            fontSize = 13.sp,
                        )
                        Spacer(Modifier.height(16.dp))
                        OutlinedTextField(
                            value = totpCode,
                            onValueChange = { totpCode = it.filter(Char::isDigit).take(6) },
                            label = { Text("6-digit code") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (!shownError.isNullOrBlank()) {
                            Spacer(Modifier.height(12.dp))
                            Text(shownError, color = ErrorRed, fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(20.dp))
                        Button(
                            onClick = {
                                error = null
                                loading = true
                                scope.launch {
                                    try {
                                        val res = api.verifyMfa(mfaToken!!, totpCode)
                                        onSignedIn(res.token, res.user)
                                    } catch (exc: Exception) {
                                        error = exc.message ?: "Verification failed."
                                    } finally {
                                        loading = false
                                    }
                                }
                            },
                            enabled = !busy && totpCode.length == 6,
                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                        ) {
                            if (busy) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Verify Code", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if ("webauthn" in mfaTypes) {
                            Spacer(Modifier.height(6.dp))
                            TextButton(
                                onClick = {
                                    error = null
                                    suggestBrowserFallback = false
                                    activeMfaMethod = "webauthn"
                                },
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            ) {
                                Text("Use Passkey instead", color = AccentOrange)
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = {
                            mfaToken = null
                            mfaTypes = emptyList()
                            totpCode = ""
                            error = null
                            suggestBrowserFallback = false
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text("Back to Sign In", color = TextSecondary)
                    }
                }
            }
        }
    }
}
