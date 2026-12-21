package services.liberation.app.data

data class UserProfile(
    val id: Int,
    val email: String,
    val fullName: String,
    val preferredLanguage: String,
    val hasMfa: Boolean,
)

sealed class LoginResult {
    data class Success(val token: String, val expiresAt: String, val user: UserProfile) : LoginResult()
    data class MfaRequired(
        val mfaType: String,
        val mfaTypes: List<String>,
        val mfaToken: String,
    ) : LoginResult()
}

data class PasskeyChallenge(
    val challengeId: String,
    val publicKeyJson: String,
)

data class BrowserAuthCallback(
    val code: String,
    val state: String,
)

data class QrPayConfig(
    val enabled: Boolean,
    val zcashEnabled: Boolean = false,
    val commissionPct: String,
    val minPyg: Long,
    val maxPyg: Long,
    val dailyLimitPyg: Long,
    val invoiceExpirySeconds: Int,
)

data class AppConfig(
    val qrPay: QrPayConfig,
    val billPayFeePct: String,
    val setPayFeePct: String,
)

data class ParsedQr(
    val rawPayload: String,
    val qrType: String,
    val merchantName: String,
    val merchantCity: String,
    val network: String,
    val reference: String,
    val isAmountFixed: Boolean,
    val amountPyg: Long?,
)

data class QrQuote(
    val pygAmount: Long,
    val pygEurRate: String,
    val eurBase: String,
    val commissionPct: String,
    val commissionEur: String,
    val totalEur: String,
    val btcEurRate: String,
    val amountSats: Long,
    val zcashEnabled: Boolean = false,
    val zecEurRate: String? = null,
    val amountZec: String? = null,
)

data class QrParseResponse(
    val qr: ParsedQr,
    val quote: QrQuote?,
    val quoteError: String,
    val minPyg: Long,
    val maxPyg: Long,
)

data class BankReceipt(
    val operation: String,
    val support: String,
    val timestamp: String,
)

data class QrQueueInfo(
    val state: String,
    val position: Int?,
    val aheadCount: Int,
    val totalInQueue: Int,
    val etaSeconds: Int,
    val etaStartSeconds: Int,
    val etaDisplay: String,
    val elapsedSeconds: Int,
    val progressPct: Int,
    val stageLabel: String,
)

data class QrPaymentDto(
    val id: Int,
    val paymentMethod: String = "lightning",
    val paymentMethodLabel: String = "Bitcoin Lightning",
    val status: String,
    val statusLabel: String,
    val isTerminal: Boolean,
    val qrType: String,
    val merchantName: String,
    val merchantCity: String,
    val network: String,
    val reference: String,
    val amountFromQr: Boolean,
    val pygAmount: Long,
    val eurBase: String,
    val commissionPct: String,
    val commissionEur: String,
    val totalEur: String,
    val amountSats: Long,
    val bolt11: String,
    val paymentHash: String,
    val amountZec: String? = null,
    val zecEurRate: String? = null,
    val btcpayInvoiceId: String = "",
    val zcashAddress: String = "",
    val zcashPaymentUri: String = "",
    val zcashCheckoutUrl: String = "",
    val zcashTxSeen: Boolean = false,
    val invoiceExpiresAt: String?,
    val paidAt: String?,
    val bankReceipt: BankReceipt?,
    val errorMessage: String,
    val queue: QrQueueInfo? = null,
    val createdAt: String,
) {
    val isZcash: Boolean get() = paymentMethod == "zcash"
}

data class ServiceItem(
    val id: Int,
    val serviceType: String,
    val name: String,
    val description: String,
    val priceEur: String,
    val currency: String,
    val webUrl: String,
)

data class UtilityItem(
    val slug: String,
    val name: String,
    val description: String,
    val feePct: String,
    val nativeSupported: Boolean,
    val webUrl: String,
)

data class CatalogResponse(
    val services: List<ServiceItem>,
    val utilities: List<UtilityItem>,
)

data class OrderItem(
    val id: Int,
    val serviceName: String,
    val status: String,
    val statusLabel: String,
    val priceEur: String,
    val createdAt: String,
    val webUrl: String,
)

data class BillPaymentItem(
    val id: Int,
    val searchType: String,
    val searchValue: String,
    val pygAmount: Long?,
    val totalEur: String?,
    val status: String,
    val statusLabel: String,
    val createdAt: String,
)

data class SetPaymentItem(
    val id: Int,
    val ruc: String,
    val obligationName: String,
    val pygAmount: Long?,
    val totalEur: String?,
    val status: String,
    val statusLabel: String,
    val createdAt: String,
)
