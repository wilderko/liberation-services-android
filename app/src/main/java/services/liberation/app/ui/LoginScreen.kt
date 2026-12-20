package services.liberation.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import services.liberation.app.data.ApiClient
import services.liberation.app.data.LoginResult
import services.liberation.app.data.UserProfile
import services.liberation.app.ui.theme.AccentOrange
import services.liberation.app.ui.theme.ErrorRed
import services.liberation.app.ui.theme.SurfaceDark
import services.liberation.app.ui.theme.TextSecondary

@Composable
fun LoginScreen(
    api: ApiClient,
    onSignedIn: (token: String, user: UserProfile) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var mfaToken by remember { mutableStateOf<String?>(null) }
    var totpCode by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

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
                } else {
                    Text("Two-Factor Authentication", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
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
                }

                if (!error.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(error!!, color = ErrorRed, fontSize = 13.sp)
                }

                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = {
                        error = null
                        loading = true
                        scope.launch {
                            try {
                                val pendingMfa = mfaToken
                                if (pendingMfa == null) {
                                    when (val res = api.login(email, password)) {
                                        is LoginResult.Success -> onSignedIn(res.token, res.user)
                                        is LoginResult.MfaRequired -> {
                                            mfaToken = res.mfaToken
                                            totpCode = ""
                                        }
                                    }
                                } else {
                                    val res = api.verifyMfa(pendingMfa, totpCode)
                                    onSignedIn(res.token, res.user)
                                }
                            } catch (exc: Exception) {
                                error = exc.message ?: "Sign in failed."
                            } finally {
                                loading = false
                            }
                        }
                    },
                    enabled = !loading && (if (mfaToken == null) email.isNotBlank() && password.isNotBlank() else totpCode.length == 6),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    if (loading) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    } else {
                        Text(if (mfaToken == null) "Sign In" else "Verify Code", fontWeight = FontWeight.SemiBold)
                    }
                }

                if (mfaToken != null) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = {
                            mfaToken = null
                            totpCode = ""
                            error = null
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
