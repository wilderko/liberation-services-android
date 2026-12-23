package services.liberation.app

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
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
    fun validParaguayanBcpSipapQrWithCrcExcluding6304PassesPrecheck() {
        val bodyNo6304 =
            "00020101021226860013PY.GOV.BCP.QR1065https://qr.bcp.gov.py/1/m/BCP/BSU233a42d3c57d4cdeb02061cab6b6ad9d51240013py.com.psp.qr0103SUD520457005303600540450005802PY5913Test Merchant6008ASUNCION"
        val bcpCrc = QrCodec.crc16Ccitt(bodyNo6304.toByteArray(Charsets.UTF_8))
        assertTrue(QrCodec.isLikelyParaguayEmvcoQr(bodyNo6304 + "6304" + bcpCrc))
    }

    @Test
    fun decodesColoredTightCroppedAndBannerEmbeddedQrs() {
        val samplePayload =
            "00020101021226380014py.com.bancard0116TESTMERCHANT00015204541153036005405100005802PY5912TEST COMERCIO6008ASUNCION63048999"
        val matrix = QRCodeWriter().encode(samplePayload, BarcodeFormat.QR_CODE, 220, 220)
        // Find tight bounding box of dark modules (zero quiet zone, colored EKO blue #1032A8)
        var minX = matrix.width
        var minY = matrix.height
        var maxX = 0
        var maxY = 0
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (matrix.get(x, y)) {
                    if (x < minX) minX = x
                    if (y < minY) minY = y
                    if (x > maxX) maxX = x
                    if (y > maxY) maxY = y
                }
            }
        }
        val tw = maxX - minX + 1
        val th = maxY - minY + 1
        val tightBlue = IntArray(tw * th) { 0xFFFFFFFF.toInt() }
        for (y in 0 until th) {
            for (x in 0 until tw) {
                if (matrix.get(minX + x, minY + y)) {
                    tightBlue[y * tw + x] = 0xFF1032A8.toInt()
                }
            }
        }
        assertEquals(samplePayload, QrCodec.decodeFromArgbPixels(tightBlue, tw, th))

        // Embed the blue QR inside the left half of a wide banner (like EKO screenshot)
        val bannerW = tw * 3
        val bannerH = th + 40
        val banner = IntArray(bannerW * bannerH) { 0xFFFFFFFF.toInt() }
        for (y in 0 until th) {
            for (x in 0 until tw) {
                banner[(y + 20) * bannerW + (x + 20)] = tightBlue[y * tw + x]
            }
        }
        assertEquals(samplePayload, QrCodec.decodeFromArgbPixels(banner, bannerW, bannerH))
    }

    @Test
    fun decodesYuvWithPaddedRowStride() {
        val samplePayload = "0002010102115802PY53036006304ABCD"
        val size = 240
        val rowStride = 256 // 16-byte row alignment padding typical of Android CameraX
        val matrix = QRCodeWriter().encode(samplePayload, BarcodeFormat.QR_CODE, size, size)
        val yData = ByteArray(rowStride * size) { 0xFF.toByte() }
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (matrix.get(x, y)) {
                    yData[y * rowStride + x] = 0x10.toByte()
                }
            }
        }
        assertEquals(samplePayload, QrCodec.decodeFromYuv(yData, rowStride, size, size, size))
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
