package services.liberation.app.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import services.liberation.app.data.ApiClient
import services.liberation.app.data.ApiException
import services.liberation.app.data.AppConfig
import services.liberation.app.data.QrParseResponse
import services.liberation.app.data.QrPaymentDto
import services.liberation.app.qr.QrCodec
import services.liberation.app.ui.theme.AccentOrange
import services.liberation.app.ui.theme.ErrorRed
import services.liberation.app.ui.theme.SuccessGreen
import services.liberation.app.ui.theme.SurfaceDark
import services.liberation.app.ui.theme.SurfaceVariantDark
import services.liberation.app.ui.theme.TextSecondary
import services.liberation.app.ui.theme.WarningYellow
import services.liberation.app.ui.theme.ZcashGold
import java.text.NumberFormat
import java.util.Locale

private fun formatPyg(amount: Long): String =
    "Gs. " + NumberFormat.getIntegerInstance(Locale.US).format(amount).replace(',', '.')

private fun formatSats(sats: Long): String =
    NumberFormat.getIntegerInstance(Locale.US).format(sats) + " sats"

@Composable
fun QrPayScreen(
    api: ApiClient,
    token: String,
    appConfig: AppConfig?,
    initialPayment: QrPaymentDto? = null,
    onAuthExpired: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var showScanner by remember { mutableStateOf(false) }
    var rawPayload by remember { mutableStateOf("") }
    var staticAmountInput by remember { mutableStateOf("") }
    var parseResult by remember { mutableStateOf<QrParseResponse?>(null) }
    var activePayment by remember(initialPayment?.id) { mutableStateOf(initialPayment) }
    var resumeTick by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    // Immediately re-check settlement when returning from the Lightning/Zcash wallet app.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun handleError(exc: Exception) {
        if (exc is ApiException && exc.statusCode == 401) {
            onAuthExpired()
        } else {
            error = exc.message ?: "Request failed."
        }
    }

    fun triggerParse(payload: String, customAmount: Long? = null) {
        error = null
        loading = true
        rawPayload = payload
        scope.launch {
            try {
                parseResult = api.parseQr(token, payload, customAmount)
            } catch (exc: Exception) {
                parseResult = null
                handleError(exc)
            } finally {
                loading = false
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            showScanner = true
        } else {
            error = "Camera permission denied. You can upload a QR image or paste the QR string."
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            @Suppress("DEPRECATION")
            val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val src = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }
            val decoded = QrCodec.decodeFromBitmap(bitmap)
            if (decoded.isNullOrBlank()) {
                error = "Could not detect a QR code in the selected image."
            } else {
                staticAmountInput = ""
                triggerParse(decoded.trim())
            }
        } catch (exc: Exception) {
            error = "Could not read selected image: ${exc.message}"
        }
    }

    // Adaptive live status polling: immediate check on app resume, 1s during active
    // bank settlement (~8-12s), 1.5s while awaiting Lightning, 2s while awaiting Zcash.
    LaunchedEffect(activePayment?.id, activePayment?.isTerminal, resumeTick) {
        val current = activePayment ?: return@LaunchedEffect
        if (current.isTerminal) return@LaunchedEffect
        var firstTick = resumeTick > 0
        while (true) {
            if (!firstTick) {
                val st = activePayment?.status ?: current.status
                val isZec = activePayment?.isZcash ?: current.isZcash
                val intervalMs = when {
                    st == "lightning_confirmed" || st == "paying_qr" -> 1000L
                    !isZec -> 1500L
                    else -> 2000L
                }
                delay(intervalMs)
            }
            firstTick = false
            try {
                val refreshed = api.getQrPayment(token, current.id)
                activePayment = refreshed
                if (refreshed.isTerminal) break
            } catch (exc: ApiException) {
                if (exc.statusCode == 401) {
                    onAuthExpired()
                    break
                }
            } catch (_: Exception) {
                // Transient network glitch; keep polling.
            }
        }
    }

    if (showScanner) {
        QrCameraScanner(
            onQrDetected = { decoded ->
                showScanner = false
                staticAmountInput = ""
                triggerParse(decoded)
            },
            onClose = { showScanner = false },
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        // Active Lightning / Bank Payment Status View
        val payment = activePayment
        if (payment != null) {
            ActiveQrPaymentCard(
                payment = payment,
                context = context,
                onStartNew = {
                    activePayment = null
                    parseResult = null
                    rawPayload = ""
                    staticAmountInput = ""
                    error = null
                },
            )
            return
        }

        // Header
        Text("Pay Paraguay QR", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        val feePct = appConfig?.qrPay?.commissionPct ?: "3.90"
        Text(
            "Bancard / Infonet / SIPAP / Bepsa • Lightning & Zcash • $feePct% fee",
            color = AccentOrange,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(16.dp))

        // Primary Scan + Gallery Actions
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Button(
                onClick = {
                    error = null
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.CAMERA,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        showScanner = true
                    } else {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(54.dp),
            ) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Scan QR", fontWeight = FontWeight.SemiBold)
            }

            OutlinedButton(
                onClick = {
                    error = null
                    imagePickerLauncher.launch("image/*")
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(54.dp),
            ) {
                Icon(Icons.Default.Image, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("From Gallery")
            }
        }

        Spacer(Modifier.height(14.dp))

        // Manual EMVCo QR Paste
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                OutlinedTextField(
                    value = rawPayload,
                    onValueChange = { rawPayload = it },
                    label = { Text("Or paste Paraguayan QR payload (000201...)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        staticAmountInput = ""
                        triggerParse(rawPayload.trim())
                    },
                    enabled = !loading && rawPayload.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Decode & Quote")
                }
            }
        }

        if (loading) {
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AccentOrange)
            }
        }

        if (!error.isNullOrBlank()) {
            Spacer(Modifier.height(14.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0x33FF6B6B)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(error!!, color = ErrorRed, modifier = Modifier.padding(14.dp), fontSize = 14.sp)
            }
        }

        // Decoded Merchant + Quote Card
        val parsed = parseResult
        if (parsed != null) {
            Spacer(Modifier.height(16.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(parsed.qr.merchantName, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${parsed.qr.network} • ${parsed.qr.merchantCity.ifBlank { "Paraguay" }} • ${parsed.qr.qrType.uppercase()} QR",
                        color = TextSecondary,
                        fontSize = 13.sp,
                    )
                    if (parsed.qr.reference.isNotBlank()) {
                        Text("Ref: ${parsed.qr.reference}", color = TextSecondary, fontSize = 12.sp)
                    }

                    if (!parsed.qr.isAmountFixed) {
                        Spacer(Modifier.height(14.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = staticAmountInput,
                                onValueChange = { staticAmountInput = it.filter(Char::isDigit).take(8) },
                                label = { Text("Amount in PYG (Gs.)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = {
                                    val amt = staticAmountInput.toLongOrNull()
                                    if (amt != null) {
                                        triggerParse(parsed.qr.rawPayload, amt)
                                    }
                                },
                                enabled = !loading && staticAmountInput.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                            ) {
                                Text("Quote")
                            }
                        }
                    }

                    if (parsed.quoteError.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(parsed.quoteError, color = ErrorRed, fontSize = 13.sp)
                    }

                    val quote = parsed.quote
                    if (quote != null) {
                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = SurfaceVariantDark)
                        Spacer(Modifier.height(12.dp))
                        QuoteRow("Merchant receives", formatPyg(quote.pygAmount), bold = true)
                        QuoteRow("Base (${quote.pygEurRate} PYG/EUR)", "${quote.eurBase} EUR")
                        QuoteRow("Service fee (${quote.commissionPct}%)", "${quote.commissionEur} EUR")
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = SurfaceVariantDark)
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Lightning", fontWeight = FontWeight.Bold, color = AccentOrange, fontSize = 15.sp)
                            Text(
                                "${formatSats(quote.amountSats)} (${quote.totalEur} EUR)",
                                fontWeight = FontWeight.Bold,
                                color = AccentOrange,
                                fontSize = 15.sp,
                            )
                        }
                        val showZcash = quote.zcashEnabled || (appConfig?.qrPay?.zcashEnabled == true)
                        if (showZcash) {
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Zcash (ZEC)", fontWeight = FontWeight.Bold, color = ZcashGold, fontSize = 15.sp)
                                val zecText = if (!quote.amountZec.isNullOrBlank()) {
                                    "~${quote.amountZec} ZEC (${quote.totalEur} EUR)"
                                } else {
                                    "${quote.totalEur} EUR"
                                }
                                Text(
                                    zecText,
                                    fontWeight = FontWeight.Bold,
                                    color = ZcashGold,
                                    fontSize = 15.sp,
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = {
                                error = null
                                loading = true
                                scope.launch {
                                    try {
                                        val amountArg = if (parsed.qr.isAmountFixed) null else quote.pygAmount
                                        activePayment = api.createQrPayment(
                                            token,
                                            parsed.qr.rawPayload,
                                            amountArg,
                                            paymentMethod = "lightning",
                                        )
                                    } catch (exc: Exception) {
                                        handleError(exc)
                                    } finally {
                                        loading = false
                                    }
                                }
                            },
                            enabled = !loading,
                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                        ) {
                            Icon(Icons.Default.Bolt, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Pay with Bitcoin Lightning", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                        if (showZcash) {
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    error = null
                                    loading = true
                                    scope.launch {
                                        try {
                                            val amountArg = if (parsed.qr.isAmountFixed) null else quote.pygAmount
                                            activePayment = api.createQrPayment(
                                                token,
                                                parsed.qr.rawPayload,
                                                amountArg,
                                                paymentMethod = "zcash",
                                            )
                                        } catch (exc: Exception) {
                                            handleError(exc)
                                        } finally {
                                            loading = false
                                        }
                                    }
                                },
                                enabled = !loading,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ZcashGold,
                                    contentColor = Color(0xFF111111),
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                            ) {
                                Icon(Icons.Default.Shield, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Pay with Zcash (ZEC)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Lightning settles in ~10s; Zcash requires 1 block confirmation (~1 min).",
                                color = TextSecondary,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuoteRow(label: String, value: String, bold: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = TextSecondary, fontSize = 14.sp)
        Text(value, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontSize = 14.sp)
    }
}

@Composable
private fun ActiveQrPaymentCard(
    payment: QrPaymentDto,
    context: Context,
    onStartNew: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (payment.status) {
                "awaiting_lightning" -> {
                    if (payment.isZcash) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = ZcashGold, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("Pay Zcash (ZEC) Invoice", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = ZcashGold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Send ${payment.amountZec ?: ""} ZEC → ${payment.merchantName} (${formatPyg(payment.pygAmount)})",
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                            fontSize = 14.sp,
                        )

                        if (payment.zcashTxSeen) {
                            Spacer(Modifier.height(12.dp))
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0x262ECC71)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    CircularProgressIndicator(
                                        color = SuccessGreen,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        "Zcash tx detected! Waiting for 1 block confirmation (~1 min)…",
                                        color = SuccessGreen,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }

                        if (payment.zcashPaymentUri.isNotBlank()) {
                            Spacer(Modifier.height(14.dp))
                            val qrBmp = remember(payment.zcashPaymentUri) {
                                QrCodec.encodeQrBitmap(payment.zcashPaymentUri, 560)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White)
                                    .padding(10.dp),
                            ) {
                                Image(
                                    bitmap = qrBmp.asImageBitmap(),
                                    contentDescription = "Zcash Shielded Payment QR",
                                    modifier = Modifier.size(220.dp),
                                )
                            }
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(payment.zcashPaymentUri))
                                    try {
                                        context.startActivity(intent)
                                    } catch (_: Exception) {
                                        Toast.makeText(
                                            context,
                                            "No Zcash wallet app found — copy the address and amount below.",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ZcashGold,
                                    contentColor = Color(0xFF111111),
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                            ) {
                                Icon(Icons.Default.Shield, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Open Zcash Wallet", fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Zcash Address", payment.zcashAddress))
                                        Toast.makeText(context, "ZEC address copied", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy Address", fontSize = 13.sp)
                                }
                                if (!payment.amountZec.isNullOrBlank()) {
                                    OutlinedButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("ZEC Amount", payment.amountZec))
                                            Toast.makeText(context, "ZEC amount copied", Toast.LENGTH_SHORT).show()
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copy Amount", fontSize = 13.sp)
                                    }
                                }
                            }
                            if (payment.zcashAddress.isNotBlank()) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    payment.zcashAddress.take(36) + "…",
                                    fontFamily = FontFamily.Monospace,
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("Checking Zcash settlement every 2s (1 block, ~1 min)…", color = TextSecondary, fontSize = 12.sp)
                    } else {
                        Icon(Icons.Default.Bolt, contentDescription = null, tint = AccentOrange, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("Pay Lightning Invoice", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${formatSats(payment.amountSats)} → ${payment.merchantName} (${formatPyg(payment.pygAmount)})",
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                            fontSize = 14.sp,
                        )

                        if (payment.bolt11.isNotBlank()) {
                            Spacer(Modifier.height(14.dp))
                            val qrBmp = remember(payment.bolt11) {
                                QrCodec.encodeQrBitmap("lightning:${payment.bolt11.uppercase()}", 560)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White)
                                    .padding(10.dp),
                            ) {
                                Image(
                                    bitmap = qrBmp.asImageBitmap(),
                                    contentDescription = "Lightning BOLT11 QR",
                                    modifier = Modifier.size(220.dp),
                                )
                            }
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("lightning:${payment.bolt11}"))
                                    try {
                                        context.startActivity(intent)
                                    } catch (_: Exception) {
                                        Toast.makeText(
                                            context,
                                            "No Lightning wallet app found — copy the invoice below.",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                            ) {
                                Icon(Icons.Default.Bolt, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Open Lightning Wallet", fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Lightning Invoice", payment.bolt11))
                                    Toast.makeText(context, "BOLT11 invoice copied", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy BOLT11 Invoice")
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                payment.bolt11.take(42) + "…",
                                fontFamily = FontFamily.Monospace,
                                color = TextSecondary,
                                fontSize = 11.sp,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("Checking Lightning settlement automatically…", color = TextSecondary, fontSize = 12.sp)
                    }
                    val qInfo = payment.queue
                    if (qInfo != null && qInfo.aheadCount > 0) {
                        Spacer(Modifier.height(10.dp))
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0x22F1C40F)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                "Sequential queue active: ${qInfo.aheadCount} payment(s) ahead (${qInfo.etaDisplay} est. after payment confirmation)",
                                color = WarningYellow,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(10.dp).fillMaxWidth(),
                            )
                        }
                    }
                }

                "lightning_confirmed", "paying_qr" -> {
                    val qInfo = payment.queue
                    val isQueuedBehind = qInfo != null && qInfo.state == "queued" && qInfo.aheadCount > 0
                    val targetProgress = ((qInfo?.progressPct ?: if (payment.status == "paying_qr") 40 else 15) / 100f)
                        .coerceIn(0.05f, 0.98f)
                    val animatedProgress by animateFloatAsState(targetValue = targetProgress, label = "qr_progress")

                    CircularProgressIndicator(color = AccentOrange, modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(12.dp))
                    val methodTitle = if (payment.isZcash) "Zcash Confirmed" else "Lightning Confirmed"
                    Text(
                        if (isQueuedBehind) "$methodTitle — In Queue" else "$methodTitle!",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentOrange,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0x2EF27A4B))
                            .padding(horizontal = 14.dp, vertical = 5.dp),
                    ) {
                        val badgeText = if (isQueuedBehind && qInfo != null) {
                            "Queue position #${qInfo.position ?: (qInfo.aheadCount + 1)} • ${qInfo.aheadCount} ahead"
                        } else {
                            "Processing now"
                        }
                        Text(badgeText, color = AccentOrange, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(14.dp))
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        color = AccentOrange,
                        trackColor = SurfaceVariantDark,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(999.dp)),
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "${qInfo?.progressPct ?: if (payment.status == "paying_qr") 40 else 15}%",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        val etaText = qInfo?.etaDisplay.orEmpty()
                        if (etaText.isNotBlank()) {
                            Text(
                                "ETA: $etaText",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    if (!qInfo?.stageLabel.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            qInfo!!.stageLabel,
                            color = TextSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Paying ${payment.merchantName} (${formatPyg(payment.pygAmount)})…",
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                        fontSize = 13.sp,
                    )
                }

                "paid" -> {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(56.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("Paid!", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = SuccessGreen)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${payment.merchantName} received ${formatPyg(payment.pygAmount)}",
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    payment.bankReceipt?.let { rec ->
                        Spacer(Modifier.height(14.dp))
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0x222ECC71)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Payment Receipt", fontWeight = FontWeight.Bold, color = SuccessGreen, fontSize = 14.sp)
                                if (rec.operation.isNotBlank()) QuoteRow("Operation #", rec.operation, bold = true)
                                if (rec.support.isNotBlank()) QuoteRow("Support #", rec.support, bold = true)
                                if (rec.timestamp.isNotBlank()) QuoteRow("Timestamp", rec.timestamp)
                            }
                        }
                    }
                }

                "needs_check" -> {
                    Icon(Icons.Default.Error, contentDescription = null, tint = WarningYellow, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("Awaiting Bank Confirmation", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = WarningYellow)
                    Spacer(Modifier.height(6.dp))
                    Text(payment.errorMessage, color = TextSecondary, textAlign = TextAlign.Center)
                }

                else -> {
                    Icon(Icons.Default.Error, contentDescription = null, tint = ErrorRed, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(payment.statusLabel, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = ErrorRed)
                    if (payment.errorMessage.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(payment.errorMessage, color = TextSecondary, textAlign = TextAlign.Center)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = SurfaceVariantDark)
            Spacer(Modifier.height(10.dp))
            QuoteRow("Payment ID", "#${payment.id}")
            QuoteRow("Method", payment.paymentMethodLabel)
            QuoteRow("Merchant", payment.merchantName)
            QuoteRow("PYG Amount", formatPyg(payment.pygAmount))
            if (payment.isZcash && !payment.amountZec.isNullOrBlank()) {
                QuoteRow("Zcash", "${payment.amountZec} ZEC (${payment.totalEur} EUR)")
            } else {
                QuoteRow("Lightning", "${formatSats(payment.amountSats)} (${payment.totalEur} EUR)")
            }
            QuoteRow("Service Fee", "${payment.commissionPct}% (${payment.commissionEur} EUR)")

            Spacer(Modifier.height(18.dp))
            OutlinedButton(
                onClick = onStartNew,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Scan Another QR")
            }
        }
    }
}
