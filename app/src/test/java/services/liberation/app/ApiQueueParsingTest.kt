package services.liberation.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import services.liberation.app.data.ApiClient

class ApiQueueParsingTest {
    @Test
    fun parsesQueueProgressAndEtaFromPaymentJson() {
        val raw = JSONObject(
            """
            {
              "id": 7,
              "status": "lightning_confirmed",
              "status_label": "Lightning confirmed",
              "is_terminal": false,
              "qr_type": "static",
              "merchant_name": "SUPERSEIS",
              "merchant_city": "Asuncion",
              "network": "Bancard / Infonet",
              "reference": "REF1",
              "amount_from_qr": false,
              "pyg_amount": 50000,
              "eur_base": "6.25",
              "commission_pct": "3.90",
              "commission_eur": "0.24",
              "total_eur": "6.49",
              "amount_sats": 6490,
              "bolt11": "",
              "payment_hash": "abcd",
              "invoice_expires_at": null,
              "paid_at": null,
              "bank_receipt": {},
              "error_message": "",
              "queue": {
                "state": "queued",
                "position": 2,
                "ahead_count": 1,
                "total_in_queue": 3,
                "eta_seconds": 135,
                "eta_start_seconds": 70,
                "eta_display": "~2m 15s",
                "elapsed_seconds": 12,
                "progress_pct": 16,
                "stage_label": "In queue — 1 payment ahead of yours"
              },
              "created_at": "2026-12-21T04:00:00Z"
            }
            """.trimIndent(),
        )
        val dto = ApiClient.parseQrPayment(raw)
        assertNotNull(dto.queue)
        assertEquals("queued", dto.queue!!.state)
        assertEquals(2, dto.queue!!.position)
        assertEquals(1, dto.queue!!.aheadCount)
        assertEquals(3, dto.queue!!.totalInQueue)
        assertEquals(135, dto.queue!!.etaSeconds)
        assertEquals("~2m 15s", dto.queue!!.etaDisplay)
        assertEquals(16, dto.queue!!.progressPct)
        assertEquals("In queue — 1 payment ahead of yours", dto.queue!!.stageLabel)
    }

    @Test
    fun handlesPaymentJsonWithoutQueueField() {
        val raw = JSONObject(
            """
            {
              "id": 8,
              "status": "paid",
              "status_label": "Paid",
              "is_terminal": true,
              "merchant_name": "TEST",
              "pyg_amount": 5000,
              "amount_sats": 1829,
              "created_at": "2026-12-21T04:00:00Z"
            }
            """.trimIndent(),
        )
        val dto = ApiClient.parseQrPayment(raw)
        assertNull(dto.queue)
        assertEquals("lightning", dto.paymentMethod)
    }

    @Test
    fun parsesZcashShieldedPaymentJson() {
        val raw = JSONObject(
            """
            {
              "id": 9,
              "payment_method": "zcash",
              "payment_method_label": "Zcash (ZEC)",
              "status": "awaiting_lightning",
              "status_label": "Awaiting payment",
              "is_terminal": false,
              "merchant_name": "CAFE ASUNCION",
              "pyg_amount": 35000,
              "total_eur": "4.55",
              "amount_sats": 0,
              "amount_zec": "0.00755000",
              "zec_eur_rate": "602.65000",
              "btcpay_invoice_id": "BTCPAY999",
              "zcash_address": "u1shieldedtestaddress",
              "zcash_payment_uri": "zcash:u1shieldedtestaddress?amount=0.00755000",
              "zcash_tx_seen": true,
              "created_at": "2026-12-21T12:00:00Z"
            }
            """.trimIndent(),
        )
        val dto = ApiClient.parseQrPayment(raw)
        assertEquals(true, dto.isZcash)
        assertEquals("0.00755000", dto.amountZec)
        assertEquals("u1shieldedtestaddress", dto.zcashAddress)
        assertEquals("zcash:u1shieldedtestaddress?amount=0.00755000", dto.zcashPaymentUri)
        assertEquals(true, dto.zcashTxSeen)
    }
}
