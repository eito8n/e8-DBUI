package com.example.ui

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import java.net.URLEncoder
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt

object QrUtils {
    private val qrDecodeHints: Map<DecodeHintType, Any> = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.TRY_HARDER to true
    )

    fun generateQrCode(text: String, size: Int = 400): Bitmap? {
        return try {
            val writer = QRCodeWriter()
            val bitMatrix = writer.encode(text, BarcodeFormat.QR_CODE, size, size)
            val width = bitMatrix.width
            val height = bitMatrix.height
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            for (x in 0 until width) {
                for (y in 0 until height) {
                    bitmap.setPixel(
                        x,
                        y,
                        if (bitMatrix.get(x, y)) AndroidColor.BLACK else AndroidColor.WHITE
                    )
                }
            }
            bitmap
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Decodes a QR code from the Y-plane buffer of a CameraX YUV_420_888 frame.
     * Handles arbitrary rowStride/pixelStride and supports inverted/screen QR codes.
     */
    fun decodeQrFromYPlane(
        yBuffer: ByteBuffer,
        width: Int,
        height: Int,
        rowStride: Int,
        pixelStride: Int
    ): String? {
        if (width <= 0 || height <= 0) return null
        val yBytes = extractCompactYPlane(yBuffer, width, height, rowStride, pixelStride)
        val source = PlanarYUVLuminanceSource(
            yBytes,
            width,
            height,
            0,
            0,
            width,
            height,
            false
        )
        return decodeFromLuminanceSource(source)
    }

    /**
     * Decodes a QR code from a Bitmap (e.g., picked from device gallery/screenshots).
     */
    fun decodeQrFromBitmap(bitmap: Bitmap): String? {
        val maxDim = 1280
        val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            val scale = maxDim.toFloat() / max(bitmap.width, bitmap.height).toFloat()
            val targetW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        } else {
            bitmap
        }
        val argbBitmap = if (scaled.config != Bitmap.Config.ARGB_8888) {
            scaled.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            scaled
        } ?: return null

        return try {
            val w = argbBitmap.width
            val h = argbBitmap.height
            val pixels = IntArray(w * h)
            argbBitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            val source = RGBLuminanceSource(w, h, pixels)
            decodeFromLuminanceSource(source)
        } catch (_: Exception) {
            null
        } finally {
            if (argbBitmap !== scaled && argbBitmap !== bitmap) {
                argbBitmap.recycle()
            }
            if (scaled !== bitmap) {
                scaled.recycle()
            }
        }
    }

    private fun extractCompactYPlane(
        buffer: ByteBuffer,
        width: Int,
        height: Int,
        rowStride: Int,
        pixelStride: Int
    ): ByteArray {
        val dup = buffer.duplicate()
        dup.rewind()
        val data = ByteArray(width * height)
        if (pixelStride == 1 && rowStride == width && dup.remaining() >= data.size) {
            dup.get(data)
            return data
        }

        val totalRemaining = dup.remaining()
        val rowBuffer = ByteArray(rowStride.coerceAtLeast(width))
        for (row in 0 until height) {
            val rowStart = row * rowStride
            if (rowStart >= totalRemaining) break
            dup.position(rowStart)
            val toRead = minOf(rowStride, dup.remaining())
            dup.get(rowBuffer, 0, toRead)
            val destOffset = row * width
            if (pixelStride == 1) {
                val copyLen = minOf(width, toRead)
                System.arraycopy(rowBuffer, 0, data, destOffset, copyLen)
            } else {
                for (col in 0 until width) {
                    val srcIdx = col * pixelStride
                    if (srcIdx < toRead) {
                        data[destOffset + col] = rowBuffer[srcIdx]
                    }
                }
            }
        }
        return data
    }

    private fun decodeFromLuminanceSource(source: LuminanceSource): String? {
        val reader = MultiFormatReader().apply { setHints(qrDecodeHints) }
        val candidates = listOf(
            BinaryBitmap(HybridBinarizer(source)),
            BinaryBitmap(GlobalHistogramBinarizer(source)),
            BinaryBitmap(HybridBinarizer(source.invert()))
        )
        for (candidate in candidates) {
            try {
                val result = reader.decodeWithState(candidate)
                if (!result.text.isNullOrBlank()) {
                    return result.text.trim()
                }
            } catch (_: NotFoundException) {
                // Try next binarizer/polarity
            } catch (_: Exception) {
                // Ignore transient decode failure
            } finally {
                reader.reset()
            }
        }
        return null
    }

    fun getSearchUrl(query: String): String {
        if (query.startsWith("http://") || query.startsWith("https://")) {
            return query
        }
        return try {
            "https://www.google.com/search?q=" + URLEncoder.encode(query, "UTF-8")
        } catch (e: Exception) {
            "https://www.google.com/search?q=" + query
        }
    }
}
