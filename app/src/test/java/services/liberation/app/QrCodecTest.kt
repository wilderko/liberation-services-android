package services.liberation.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import services.liberation.app.data.ApiClient
import services.liberation.app.qr.QrCodec

class QrCodecTest {
    @Test
    fun validParaguayanEmvcoQrPassesCrcAndPrecheck() {
        val body =
            "00020101021226380014py.com.bancard0116TESTMERCHANT00015204541153036005405100005802PY5912TEST COMERCIO6008ASUNCION6304"
        val crc = QrCodec.crc16Ccitt(body.toByteArray(Charsets.UTF_8))
        assertEquals("8999", crc)
        assertTrue(QrCodec.isLikelyParaguayEmvcoQr(body + crc))
    }

    @Test
    fun tamperedCrcOrNonParaguayQrIsRejected() {
        val body =
            "00020101021226380014py.com.bancard0116TESTMERCHANT00015204541153036005405100005802PY5912TEST COMERCIO6008ASUNCION6304"
        assertFalse(QrCodec.isLikelyParaguayEmvcoQr(body + "0000"))
        assertFalse(QrCodec.isLikelyParaguayEmvcoQr("https://example.com"))
    }

    @Test
    fun parsesQrPaymentJsonCleanly() {
        val json = JSONObject(
            """
            {
              "id": 42,
              "status": "paid",
              "status_label": "Paid",
              "is_terminal": true,
              "qr_type": "dynamic",
              "merchant_name": "SUPERSEIS",
              "merchant_city": "ASUNCION",
              "network": "Bancard / Infonet",
              "reference": "INV-1",
              "amount_from_qr": true,
              "pyg_amount": 100000,
              "eur_base": "12.50",
              "commission_pct": "3.90",
              "commission_eur": "0.49",
              "total_eur": "12.99",
              "amount_sats": 12990,
              "bolt11": "",
              "payment_hash": "abcd",
              "bank_receipt": {"operation": "201226/001", "support": "999", "timestamp": "20/12/2026"},
              "error_message": "",
              "created_at": "2026-12-20T15:00:00Z"
            }
            """.trimIndent(),
        )
        val dto = ApiClient.parseQrPayment(json)
        assertEquals(42, dto.id)
        assertEquals("3.90", dto.commissionPct)
        assertEquals(100000L, dto.pygAmount)
        assertEquals("201226/001", dto.bankReceipt?.operation)
    }
}
