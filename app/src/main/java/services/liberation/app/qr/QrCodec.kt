package services.liberation.app.qr

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin/ZXing QR utilities — zero Google Play Services dependency.
 * Also provides local EMVCo PY + CRC16-CCITT pre-validation and multi-pass
 * decoding for colored, tightly-cropped, or banner-embedded QR screenshots.
 */
object QrCodec {
    private val readerHints = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.ALSO_INVERTED to true,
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
        val expectedBcp = crc16Ccitt(payload.substring(0, payload.length - 8).toByteArray(Charsets.UTF_8))
        return provided == expected || provided == expectedBcp
    }

    private fun decodeSource(source: LuminanceSource): String? {
        val reader = MultiFormatReader().apply { setHints(readerHints) }
        try {
            return reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
        } catch (_: Exception) {
            // Fall back to GlobalHistogramBinarizer for high-density / low-contrast QRs.
        } finally {
            reader.reset()
        }
        return try {
            reader.decodeWithState(BinaryBitmap(GlobalHistogramBinarizer(source))).text
        } catch (_: Exception) {
            null
        } finally {
            reader.reset()
        }
    }

    fun decodeFromYuv(
        yData: ByteArray,
        rowStride: Int,
        height: Int,
        cropWidth: Int = rowStride,
        cropHeight: Int = height,
    ): String? {
        val safeW = min(cropWidth, rowStride)
        val safeH = min(cropHeight, height)
        if (safeW <= 0 || safeH <= 0 || yData.size < rowStride * (safeH - 1) + safeW) {
            return null
        }
        val source = PlanarYUVLuminanceSource(
            yData, rowStride, height, 0, 0, safeW, safeH, false,
        )
        return decodeSource(source)
    }

    fun decodeFromBitmap(bitmap: Bitmap): String? {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return null
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        return decodeFromArgbPixels(pixels, w, h)
    }

    /**
     * Multi-pass QR decoder over ARGB pixels (pure JVM, testable without Android runtime):
     * 1. Fast path on raw pixels (Hybrid + GlobalHistogram, normal + inverted).
     * 2. White quiet-zone padding + min(R,G,B) monochrome projection so colored QRs
     *    (blue EKO, green ueno, orange Itaú, red Sudameris) become crisp black-on-white.
     * 3. Scale normalization (downscale huge phone screenshots; upscale small QRs 2x).
     * 4. Region crops (left/right/top/bottom halves + center) for banner screenshots.
     */
    fun decodeFromArgbPixels(pixels: IntArray, width: Int, height: Int): String? {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return null

        // Pass 1: fast path on raw pixels
        decodeSource(RGBLuminanceSource(width, height, pixels))?.let { return it }

        val maxDim = max(width, height)
        val baseScale = when {
            maxDim > 1400 -> 1200f / maxDim
            maxDim < 650 -> 2f
            else -> 1f
        }
        val basePad = max(24, (min(width, height) * baseScale * 0.08f).roundToInt())

        // Pass 2: scaled + white quiet-zone + min(R,G,B) high-contrast channel
        tryCropScalePad(pixels, width, height, 0, 0, width, height, baseScale, basePad, highContrast = true)
            ?.let { return it }
        if (baseScale != 1f) {
            val pad1 = max(24, (min(width, height) * 0.08f).roundToInt())
            tryCropScalePad(pixels, width, height, 0, 0, width, height, 1f, pad1, highContrast = true)
                ?.let { return it }
        }
        if (maxDim <= 1000 && baseScale < 2f) {
            tryCropScalePad(pixels, width, height, 0, 0, width, height, 2f, 40, highContrast = true)
                ?.let { return it }
        }

        // Pass 3: region crops for banner / full-screen screenshots
        if (width > height * 1.25f) {
            val halfW = (width * 0.55f).roundToInt()
            val s = min(3f, max(1.5f, 700f / max(halfW, height)))
            tryCropScalePad(pixels, width, height, 0, 0, halfW, height, s, 36, highContrast = true)
                ?.let { return it }
            tryCropScalePad(pixels, width, height, width - halfW, 0, halfW, height, s, 36, highContrast = true)
                ?.let { return it }
        } else if (height > width * 1.25f) {
            val halfH = (height * 0.55f).roundToInt()
            val s = min(3f, max(1.5f, 700f / max(width, halfH)))
            tryCropScalePad(pixels, width, height, 0, 0, width, halfH, s, 36, highContrast = true)
                ?.let { return it }
            tryCropScalePad(pixels, width, height, 0, height - halfH, width, halfH, s, 36, highContrast = true)
                ?.let { return it }
            tryCropScalePad(
                pixels, width, height,
                0, (height * 0.2f).roundToInt(), width, (height * 0.6f).roundToInt(),
                s, 36, highContrast = true,
            )?.let { return it }
        } else {
            val cw = (width * 0.75f).roundToInt()
            val ch = (height * 0.75f).roundToInt()
            tryCropScalePad(
                pixels, width, height,
                (width - cw) / 2, (height - ch) / 2, cw, ch,
                2f, 36, highContrast = true,
            )?.let { return it }
        }
        return null
    }

    private fun tryCropScalePad(
        src: IntArray,
        srcW: Int,
        srcH: Int,
        cropX: Int,
        cropY: Int,
        cropW: Int,
        cropH: Int,
        scale: Float,
        pad: Int,
        highContrast: Boolean,
    ): String? {
        val sx0 = cropX.coerceIn(0, srcW - 1)
        val sy0 = cropY.coerceIn(0, srcH - 1)
        val sw = cropW.coerceIn(1, srcW - sx0)
        val sh = cropH.coerceIn(1, srcH - sy0)
        val dw = max(1, (sw * scale).roundToInt())
        val dh = max(1, (sh * scale).roundToInt())
        val outW = dw + pad * 2
        val outH = dh + pad * 2
        val out = IntArray(outW * outH) { 0xFFFFFFFF.toInt() }

        val invScale = 1f / scale
        for (y in 0 until dh) {
            val sy = min(sy0 + (y * invScale).toInt(), srcH - 1)
            val srcRow = sy * srcW
            val dstRow = (y + pad) * outW + pad
            for (x in 0 until dw) {
                val sx = min(sx0 + (x * invScale).toInt(), srcW - 1)
                val px = src[srcRow + sx]
                if (!highContrast) {
                    out[dstRow + x] = px
                } else {
                    val a = (px ushr 24) and 0xFF
                    if (a < 128) {
                        out[dstRow + x] = 0xFFFFFFFF.toInt()
                    } else {
                        val r = (px ushr 16) and 0xFF
                        val g = (px ushr 8) and 0xFF
                        val b = px and 0xFF
                        val v = min(r, min(g, b))
                        out[dstRow + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
                    }
                }
            }
        }
        return decodeSource(RGBLuminanceSource(outW, outH, out))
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
