package services.liberation.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import services.liberation.app.data.ApiClient
import services.liberation.app.data.AppConfig
import services.liberation.app.data.BrowserAuthCallback
import services.liberation.app.data.QrPaymentDto
import services.liberation.app.data.TokenStore
import services.liberation.app.data.UserProfile
import services.liberation.app.ui.AccountScreen
import services.liberation.app.ui.HistoryScreen
import services.liberation.app.ui.LoginScreen
import services.liberation.app.ui.QrPayScreen
import services.liberation.app.ui.ServicesScreen
import services.liberation.app.ui.theme.AccentOrange
import services.liberation.app.ui.theme.BgDark
import services.liberation.app.ui.theme.LiberationTheme
import services.liberation.app.ui.theme.SurfaceDark

class MainActivity : ComponentActivity() {
    private val pendingAuthCallback = mutableStateOf<BrowserAuthCallback?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleAuthIntent(intent)
        val tokenStore = TokenStore(applicationContext)
        val api = ApiClient()

        setContent {
            LiberationTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = BgDark) {
                    LiberationApp(
                        api = api,
                        tokenStore = tokenStore,
                        browserCallback = pendingAuthCallback.value,
                        onBrowserCallbackConsumed = { pendingAuthCallback.value = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAuthIntent(intent)
    }

    private fun handleAuthIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "liberationservices" || uri.host != "auth-callback") return
        val code = uri.getQueryParameter("code").orEmpty().trim()
        val state = uri.getQueryParameter("state").orEmpty().trim()
        // Clear intent data so activity recreation does not replay the one-time code.
        intent.data = null
        if (code.isNotBlank() && state.isNotBlank()) {
            pendingAuthCallback.value = BrowserAuthCallback(code = code, state = state)
        }
    }
}

@Composable
private fun LiberationApp(
    api: ApiClient,
    tokenStore: TokenStore,
    browserCallback: BrowserAuthCallback?,
    onBrowserCallbackConsumed: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var bootstrapping by remember { mutableStateOf(true) }
    var exchangingCallback by remember { mutableStateOf(false) }
    var callbackError by remember { mutableStateOf<String?>(null) }
    var token by remember { mutableStateOf<String?>(null) }
    var user by remember { mutableStateOf<UserProfile?>(null) }
    var appConfig by remember { mutableStateOf<AppConfig?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedQrPayment by remember { mutableStateOf<QrPaymentDto?>(null) }

    fun signOutLocal() {
        val currentToken = token
        tokenStore.clear()
        token = null
        user = null
        selectedQrPayment = null
        callbackError = null
        if (!currentToken.isNullOrBlank()) {
            scope.launch { api.logout(currentToken) }
        }
    }

    LaunchedEffect(Unit) {
        try {
            appConfig = api.getConfig()
        } catch (_: Exception) {
            // App uses safe defaults until config loads.
        }
        val saved = tokenStore.readToken()
        if (!saved.isNullOrBlank()) {
            try {
                user = api.getMe(saved)
                token = saved
            } catch (_: Exception) {
                tokenStore.clear()
            }
        }
        bootstrapping = false
    }

    LaunchedEffect(browserCallback) {
        val cb = browserCallback ?: return@LaunchedEffect
        onBrowserCallbackConsumed()
        callbackError = null
        val pending = tokenStore.consumePendingPkce()
        if (pending == null || pending.state != cb.state) {
            callbackError = "Browser sign-in session expired or did not match. Please try again."
            return@LaunchedEffect
        }
        exchangingCallback = true
        try {
            val res = api.exchangeBrowserAuthCode(cb.code, pending.codeVerifier)
            tokenStore.saveToken(res.token)
            token = res.token
            user = res.user
            selectedTab = 0
        } catch (exc: Exception) {
            callbackError = exc.message ?: "Browser sign-in failed. Please try again."
        } finally {
            exchangingCallback = false
        }
    }

    if (bootstrapping) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AccentOrange)
        }
        return
    }

    val activeToken = token
    val activeUser = user
    if (activeToken == null || activeUser == null) {
        LoginScreen(
            api = api,
            tokenStore = tokenStore,
            externalError = callbackError,
            externalBusy = exchangingCallback,
            onSignedIn = { newToken, newUser ->
                callbackError = null
                tokenStore.saveToken(newToken)
                token = newToken
                user = newUser
                selectedTab = 0
            },
        )
        return
    }

    Scaffold(
        containerColor = BgDark,
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.QrCodeScanner, contentDescription = "Pay QR") },
                    label = { Text("Pay QR") },
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.History, contentDescription = "History") },
                    label = { Text("History") },
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Storefront, contentDescription = "Services") },
                    label = { Text("Services") },
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.AccountCircle, contentDescription = "Account") },
                    label = { Text("Account") },
                )
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (selectedTab) {
                0 -> QrPayScreen(
                    api = api,
                    token = activeToken,
                    appConfig = appConfig,
                    initialPayment = selectedQrPayment,
                    onAuthExpired = { signOutLocal() },
                )
                1 -> HistoryScreen(
                    api = api,
                    token = activeToken,
                    onOpenQrPayment = { qp ->
                        selectedQrPayment = qp
                        selectedTab = 0
                    },
                    onAuthExpired = { signOutLocal() },
                )
                2 -> ServicesScreen(
                    api = api,
                    onOpenQrTab = {
                        selectedQrPayment = null
                        selectedTab = 0
                    },
                )
                else -> AccountScreen(
                    user = activeUser,
                    onSignOut = { signOutLocal() },
                )
            }
        }
    }
}
