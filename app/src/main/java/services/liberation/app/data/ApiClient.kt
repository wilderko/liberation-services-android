package services.liberation.app.data

import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import services.liberation.app.BuildConfig
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApiException(val statusCode: Int, message: String) : IOException(message)

class ApiClient(
    private val baseUrl: String = BuildConfig.API_BASE_URL,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun deviceLabel(): String =
        "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(120).ifEmpty { "Android App" }

    private suspend fun get(path: String, token: String? = null): JSONObject = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url("${baseUrl.trimEnd('/')}$path")
            .header("Accept", "application/json")
            .get()
        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $token")
        }
        execute(builder.build())
    }

    private suspend fun post(path: String, body: JSONObject, token: String? = null): JSONObject =
        withContext(Dispatchers.IO) {
            val builder = Request.Builder()
                .url("${baseUrl.trimEnd('/')}$path")
                .header("Accept", "application/json")
                .post(body.toString().toRequestBody(jsonMediaType))
            if (!token.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $token")
            }
            execute(builder.build())
        }

    private fun execute(request: Request): JSONObject {
        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            val parsed = try {
                if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
            } catch (_: Exception) {
                JSONObject()
            }
            if (!resp.isSuccessful) {
                val msg = parsed.optString("error").ifBlank { "Server returned HTTP ${resp.code}" }
                throw ApiException(resp.code, msg)
            }
            return parsed
        }
    }

    suspend fun getConfig(): AppConfig {
        val json = get("/config/")
        val q = json.getJSONObject("qrpay")
        val fees = json.getJSONObject("fees")
        return AppConfig(
            qrPay = QrPayConfig(
                enabled = q.optBoolean("enabled", true),
                zcashEnabled = q.optBoolean("zcash_enabled", false),
                commissionPct = q.optString("commission_pct", "3.90"),
                minPyg = q.optLong("min_pyg", 1000L),
                maxPyg = q.optLong("max_pyg", 5_000_000L),
                dailyLimitPyg = q.optLong("daily_limit_pyg", 10_000_000L),
                invoiceExpirySeconds = q.optInt("invoice_expiry_seconds", 600),
            ),
            billPayFeePct = fees.optString("billpay_pct", "7.37"),
            setPayFeePct = fees.optString("setpay_pct", "7.37"),
        )
    }

    suspend fun login(email: String, password: String): LoginResult {
        val payload = JSONObject()
            .put("email", email.trim())
            .put("password", password)
            .put("device_name", deviceLabel())
        val json = post("/auth/login/", payload)
        if (json.optBoolean("mfa_required", false)) {
            val primaryType = json.optString("mfa_type", "totp")
            val typesArr = json.optJSONArray("mfa_types")
            val mfaTypes = if (typesArr != null && typesArr.length() > 0) {
                List(typesArr.length()) { i -> typesArr.optString(i) }.filter { it.isNotBlank() }
            } else {
                listOf(primaryType)
            }
            return LoginResult.MfaRequired(
                mfaType = primaryType,
                mfaTypes = mfaTypes,
                mfaToken = json.getString("mfa_token"),
            )
        }
        return LoginResult.Success(
            token = json.getString("token"),
            expiresAt = json.optString("expires_at", ""),
            user = parseUser(json.getJSONObject("user")),
        )
    }

    suspend fun beginPasskeyAuth(mfaToken: String? = null): PasskeyChallenge {
        val payload = JSONObject()
        if (!mfaToken.isNullOrBlank()) {
            payload.put("mfa_token", mfaToken)
        }
        val json = post("/auth/passkey/begin/", payload)
        return PasskeyChallenge(
            challengeId = json.getString("challenge_id"),
            publicKeyJson = json.getJSONObject("publicKey").toString(),
        )
    }

    suspend fun completePasskeyAuth(challengeId: String, assertionJson: String): LoginResult.Success {
        val payload = JSONObject()
            .put("challenge_id", challengeId)
            .put("credential", JSONObject(assertionJson))
            .put("device_name", deviceLabel())
        val json = post("/auth/passkey/complete/", payload)
        return LoginResult.Success(
            token = json.getString("token"),
            expiresAt = json.optString("expires_at", ""),
            user = parseUser(json.getJSONObject("user")),
        )
    }

    fun buildBrowserAuthorizeUrl(codeChallenge: String, state: String): String {
        return Uri.parse("${baseUrl.trimEnd('/')}/auth/browser/authorize/")
            .buildUpon()
            .appendQueryParameter("code_challenge", codeChallenge)
            .appendQueryParameter("state", state)
            .appendQueryParameter("device_name", deviceLabel())
            .build()
            .toString()
    }

    suspend fun exchangeBrowserAuthCode(code: String, codeVerifier: String): LoginResult.Success {
        val payload = JSONObject()
            .put("code", code)
            .put("code_verifier", codeVerifier)
            .put("device_name", deviceLabel())
        val json = post("/auth/browser/exchange/", payload)
        return LoginResult.Success(
            token = json.getString("token"),
            expiresAt = json.optString("expires_at", ""),
            user = parseUser(json.getJSONObject("user")),
        )
    }

    suspend fun verifyMfa(mfaToken: String, code: String): LoginResult.Success {
        val payload = JSONObject()
            .put("mfa_token", mfaToken)
            .put("code", code.trim())
            .put("device_name", deviceLabel())
        val json = post("/auth/mfa/verify/", payload)
        return LoginResult.Success(
            token = json.getString("token"),
            expiresAt = json.optString("expires_at", ""),
            user = parseUser(json.getJSONObject("user")),
        )
    }

    suspend fun getMe(token: String): UserProfile =
        parseUser(get("/auth/me/", token = token).getJSONObject("user"))

    suspend fun logout(token: String) {
        try {
            post("/auth/logout/", JSONObject(), token = token)
        } catch (_: Exception) {
            // Best-effort remote revoke; local token is always wiped.
        }
    }

    suspend fun parseQr(token: String, qrPayload: String, amountPyg: Long? = null): QrParseResponse {
        val payload = JSONObject().put("qr_payload", qrPayload)
        if (amountPyg != null) payload.put("amount_pyg", amountPyg)
        val json = post("/qr-pay/parse/", payload, token = token)
        val q = json.getJSONObject("qr")
        val limits = json.getJSONObject("limits")
        val quoteObj = json.optJSONObject("quote")
        return QrParseResponse(
            qr = ParsedQr(
                rawPayload = q.getString("raw_payload"),
                qrType = q.optString("qr_type", "dynamic"),
                merchantName = q.optString("merchant_name", ""),
                merchantCity = q.optString("merchant_city", ""),
                network = q.optString("network", "Paraguay QR"),
                reference = q.optString("reference", ""),
                isAmountFixed = q.optBoolean("is_amount_fixed", false),
                amountPyg = if (q.isNull("amount_pyg")) null else q.optLong("amount_pyg"),
            ),
            quote = quoteObj?.let {
                QrQuote(
                    pygAmount = it.getLong("pyg_amount"),
                    pygEurRate = it.optString("pyg_eur_rate", ""),
                    eurBase = it.optString("eur_base", ""),
                    commissionPct = it.optString("commission_pct", "3.90"),
                    commissionEur = it.optString("commission_eur", ""),
                    totalEur = it.optString("total_eur", ""),
                    btcEurRate = it.optString("btc_eur_rate", ""),
                    amountSats = it.getLong("amount_sats"),
                    zcashEnabled = it.optBoolean("zcash_enabled", false),
                    zecEurRate = if (it.isNull("zec_eur_rate")) null else it.optString("zec_eur_rate", "").ifBlank { null },
                    amountZec = if (it.isNull("amount_zec")) null else it.optString("amount_zec", "").ifBlank { null },
                )
            },
            quoteError = json.optString("quote_error", ""),
            minPyg = limits.optLong("min_pyg", 1000L),
            maxPyg = limits.optLong("max_pyg", 5_000_000L),
        )
    }

    suspend fun createQrPayment(
        token: String,
        qrPayload: String,
        amountPyg: Long? = null,
        paymentMethod: String = "lightning",
    ): QrPaymentDto {
        val payload = JSONObject()
            .put("qr_payload", qrPayload)
            .put("payment_method", paymentMethod)
        if (amountPyg != null) payload.put("amount_pyg", amountPyg)
        val json = post("/qr-pay/create/", payload, token = token)
        return parseQrPayment(json.getJSONObject("payment"))
    }

    suspend fun listQrPayments(token: String): List<QrPaymentDto> {
        val arr = get("/qr-pay/", token = token).getJSONArray("payments")
        return List(arr.length()) { i -> parseQrPayment(arr.getJSONObject(i)) }
    }

    suspend fun getQrPayment(token: String, id: Int): QrPaymentDto =
        parseQrPayment(get("/qr-pay/$id/", token = token).getJSONObject("payment"))

    suspend fun getServices(): CatalogResponse {
        val json = get("/services/")
        val svcs = json.getJSONArray("services")
        val utils = json.getJSONArray("utilities")
        return CatalogResponse(
            services = List(svcs.length()) { i ->
                val s = svcs.getJSONObject(i)
                ServiceItem(
                    id = s.getInt("id"),
                    serviceType = s.optString("service_type", ""),
                    name = s.optString("name", ""),
                    description = s.optString("description", ""),
                    priceEur = s.optString("price_eur", ""),
                    currency = s.optString("currency", "EUR"),
                    webUrl = s.optString("web_url", ""),
                )
            },
            utilities = List(utils.length()) { i ->
                val u = utils.getJSONObject(i)
                UtilityItem(
                    slug = u.optString("slug", ""),
                    name = u.optString("name", ""),
                    description = u.optString("description", ""),
                    feePct = u.optString("fee_pct", ""),
                    nativeSupported = u.optBoolean("native_supported", false),
                    webUrl = u.optString("web_url", ""),
                )
            },
        )
    }

    suspend fun listOrders(token: String): List<OrderItem> {
        val arr = get("/orders/", token = token).getJSONArray("orders")
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            OrderItem(
                id = o.getInt("id"),
                serviceName = o.optString("service_name", ""),
                status = o.optString("status", ""),
                statusLabel = o.optString("status_label", ""),
                priceEur = o.optString("price_eur", ""),
                createdAt = o.optString("created_at", ""),
                webUrl = o.optString("web_url", ""),
            )
        }
    }

    suspend fun listBillPayments(token: String): List<BillPaymentItem> {
        val arr = get("/bill-pay/", token = token).getJSONArray("bill_payments")
        return List(arr.length()) { i ->
            val b = arr.getJSONObject(i)
            BillPaymentItem(
                id = b.getInt("id"),
                searchType = b.optString("search_type", ""),
                searchValue = b.optString("search_value", ""),
                pygAmount = if (b.isNull("pyg_amount")) null else b.optLong("pyg_amount"),
                totalEur = if (b.isNull("total_eur")) null else b.optString("total_eur"),
                status = b.optString("status", ""),
                statusLabel = b.optString("status_label", ""),
                createdAt = b.optString("created_at", ""),
            )
        }
    }

    suspend fun listSetPayments(token: String): List<SetPaymentItem> {
        val arr = get("/set-pay/", token = token).getJSONArray("set_payments")
        return List(arr.length()) { i ->
            val s = arr.getJSONObject(i)
            SetPaymentItem(
                id = s.getInt("id"),
                ruc = s.optString("ruc", ""),
                obligationName = s.optString("obligation_name", ""),
                pygAmount = if (s.isNull("pyg_amount")) null else s.optLong("pyg_amount"),
                totalEur = if (s.isNull("total_eur")) null else s.optString("total_eur"),
                status = s.optString("status", ""),
                statusLabel = s.optString("status_label", ""),
                createdAt = s.optString("created_at", ""),
            )
        }
    }

    companion object {
        fun parseUser(u: JSONObject): UserProfile = UserProfile(
            id = u.getInt("id"),
            email = u.optString("email", ""),
            fullName = u.optString("full_name", ""),
            preferredLanguage = u.optString("preferred_language", "en"),
            hasMfa = u.optBoolean("has_mfa", false),
        )

        fun parseQrPayment(p: JSONObject): QrPaymentDto {
            val rec = p.optJSONObject("bank_receipt")
            val receipt = if (rec != null && (rec.has("operation") || rec.has("support"))) {
                BankReceipt(
                    operation = rec.optString("operation", ""),
                    support = rec.optString("support", ""),
                    timestamp = rec.optString("timestamp", ""),
                )
            } else {
                null
            }
            val qObj = p.optJSONObject("queue")
            val queue = qObj?.let {
                QrQueueInfo(
                    state = it.optString("state", ""),
                    position = if (it.isNull("position")) null else it.optInt("position"),
                    aheadCount = it.optInt("ahead_count", 0),
                    totalInQueue = it.optInt("total_in_queue", 0),
                    etaSeconds = it.optInt("eta_seconds", 0),
                    etaStartSeconds = it.optInt("eta_start_seconds", 0),
                    etaDisplay = it.optString("eta_display", ""),
                    elapsedSeconds = it.optInt("elapsed_seconds", 0),
                    progressPct = it.optInt("progress_pct", 0),
                    stageLabel = it.optString("stage_label", ""),
                )
            }
            return QrPaymentDto(
                id = p.getInt("id"),
                paymentMethod = p.optString("payment_method", "lightning"),
                paymentMethodLabel = p.optString("payment_method_label", "Bitcoin Lightning"),
                status = p.optString("status", ""),
                statusLabel = p.optString("status_label", ""),
                isTerminal = p.optBoolean("is_terminal", false),
                qrType = p.optString("qr_type", "dynamic"),
                merchantName = p.optString("merchant_name", ""),
                merchantCity = p.optString("merchant_city", ""),
                network = p.optString("network", ""),
                reference = p.optString("reference", ""),
                amountFromQr = p.optBoolean("amount_from_qr", false),
                pygAmount = p.optLong("pyg_amount", 0L),
                eurBase = p.optString("eur_base", ""),
                commissionPct = p.optString("commission_pct", "3.90"),
                commissionEur = p.optString("commission_eur", ""),
                totalEur = p.optString("total_eur", ""),
                amountSats = p.optLong("amount_sats", 0L),
                bolt11 = p.optString("bolt11", ""),
                paymentHash = p.optString("payment_hash", ""),
                amountZec = if (p.isNull("amount_zec")) null else p.optString("amount_zec", "").ifBlank { null },
                zecEurRate = if (p.isNull("zec_eur_rate")) null else p.optString("zec_eur_rate", "").ifBlank { null },
                btcpayInvoiceId = p.optString("btcpay_invoice_id", ""),
                zcashAddress = p.optString("zcash_address", ""),
                zcashPaymentUri = p.optString("zcash_payment_uri", ""),
                zcashCheckoutUrl = p.optString("zcash_checkout_url", ""),
                zcashTxSeen = p.optBoolean("zcash_tx_seen", false),
                invoiceExpiresAt = if (p.isNull("invoice_expires_at")) null else p.optString("invoice_expires_at"),
                paidAt = if (p.isNull("paid_at")) null else p.optString("paid_at"),
                bankReceipt = receipt,
                errorMessage = p.optString("error_message", ""),
                queue = queue,
                createdAt = p.optString("created_at", ""),
            )
        }
    }
}
