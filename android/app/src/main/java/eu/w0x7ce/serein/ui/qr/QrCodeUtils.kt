package eu.w0x7ce.serein.ui.qr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.nio.ByteBuffer

/**
 * Pure open-source Apache-2.0 ZXing QR utility:
 * - Zero Google Play Services / telemetry dependency (works offline on every Android ROM).
 * - Generates high-resolution QR bitmaps for sharing nodes & subscriptions.
 * - Decodes QR codes from live CameraX frames AND gallery images.
 */
object QrCodeUtils {

    private val decodeHints = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.CHARACTER_SET to "UTF-8"
    )

    fun generateQrBitmap(
        content: String,
        sizePx: Int = 560,
        foregroundColor: Int = Color.parseColor("#1D1D1F"),
        backgroundColor: Int = Color.WHITE
    ): Bitmap? {
        if (content.isBlank()) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 2,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val w = matrix.width
            val h = matrix.height
            val pixels = IntArray(w * h)
            for (y in 0 until h) {
                val offset = y * w
                for (x in 0 until w) {
                    pixels[offset + x] = if (matrix.get(x, y)) foregroundColor else backgroundColor
                }
            }
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, w, 0, 0, w, h)
            }
        }.getOrNull()
    }

    fun decodeFromImageProxy(imageProxy: ImageProxy): String? {
        val plane = imageProxy.planes.firstOrNull() ?: return null
        val buffer: ByteBuffer = plane.buffer
        val data = ByteArray(buffer.remaining())
        buffer.get(data)
        val width = imageProxy.width
        val height = imageProxy.height
        val rowStride = plane.rowStride

        // Copy packed Y luminance plane if rowStride has padding
        val yData = if (rowStride == width) {
            data
        } else {
            ByteArray(width * height).also { out ->
                for (y in 0 until height) {
                    val srcOffset = y * rowStride
                    val dstOffset = y * width
                    if (srcOffset + width <= data.size) {
                        System.arraycopy(data, srcOffset, out, dstOffset, width)
                    }
                }
            }
        }

        val source = PlanarYUVLuminanceSource(
            yData, width, height, 0, 0, width, height, false
        )
        return decodeLuminanceSource(source)
    }

    fun decodeFromUri(context: Context, uri: Uri): String? {
        val bitmap = runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
            var sampleSize = 1
            val maxDim = 1400
            while (opts.outWidth / sampleSize > maxDim || opts.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }.getOrNull() ?: return null

        return try {
            decodeFromBitmap(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    fun decodeFromBitmap(bitmap: Bitmap): String? {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = RGBLuminanceSource(w, h, pixels)
        return decodeLuminanceSource(source)
    }

    private fun decodeLuminanceSource(source: LuminanceSource): String? {
        // Try standard contrast, dark-mode inverted QR, then global histogram fallback
        decodeSource(BinaryBitmap(HybridBinarizer(source)))?.let { return it }
        decodeSource(BinaryBitmap(HybridBinarizer(source.invert())))?.let { return it }
        return decodeSource(BinaryBitmap(GlobalHistogramBinarizer(source)))
    }

    private fun decodeSource(bitmap: BinaryBitmap): String? {
        val reader = MultiFormatReader().apply { setHints(decodeHints) }
        return runCatching { reader.decodeWithState(bitmap)?.text }
            .also { reader.reset() }
            .getOrNull()
    }
}
