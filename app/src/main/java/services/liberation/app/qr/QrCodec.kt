package services.liberation.app.qr

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter

/**
 * Pure-Kotlin/ZXing QR utilities — zero Google Play Services dependency.
 * Also provides local EMVCo PY + CRC16-CCITT pre-validation so the live
 * camera scanner ignores unrelated barcodes/URLs before hitting the API.
 */
object QrCodec {
    private val readerHints = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.TRY_HARDER to true,
    )

    fun crc16Ccitt(data: ByteArray): String {
        var crc = 0xFFFF
        for (b in data) {
            crc = crc xor ((b.toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if ((crc and 0x8000) != 0) {
                    ((crc shl 1) xor 0x1021) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return "%04X".format(crc)
    }

    /** Fast local check that a scanned string is a valid-CRC Paraguayan EMVCo QR. */
    fun isLikelyParaguayEmvcoQr(raw: String): Boolean {
        val payload = raw.trim()
        if (payload.length < 24 || payload.length > 512) return false
        if (!payload.startsWith("000201")) return false
        if (!payload.contains("5802PY") || !payload.contains("5303600")) return false
        val crcTagIndex = payload.length - 8
        if (crcTagIndex < 16 || payload.substring(crcTagIndex, crcTagIndex + 4) != "6304") return false
        val provided = payload.substring(payload.length - 4).uppercase()
        val expected = crc16Ccitt(payload.substring(0, payload.length - 4).toByteArray(Charsets.UTF_8))
        return provided == expected
    }

    fun decodeFromYuv(yData: ByteArray, width: Int, height: Int): String? {
        val reader = MultiFormatReader().apply { setHints(readerHints) }
        return try {
            val source = PlanarYUVLuminanceSource(
                yData, width, height, 0, 0, width, height, false,
            )
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
        } catch (_: Exception) {
            null
        } finally {
            reader.reset()
        }
    }

    fun decodeFromBitmap(bitmap: Bitmap): String? {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val reader = MultiFormatReader().apply { setHints(readerHints) }
        return try {
            val source = RGBLuminanceSource(w, h, pixels)
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
        } catch (_: Exception) {
            null
        } finally {
            reader.reset()
        }
    }

    fun encodeQrBitmap(content: String, sizePx: Int = 640): Bitmap {
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val rowOffset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[rowOffset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        }
    }
}
