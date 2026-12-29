package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object ImageUtils {
    private const val DATA_URI_PREFIX = "data:image/jpeg;base64,"
    private const val MAX_DIMENSION = 520
    private const val MAX_DATA_URI_CHARS = 220_000

    private val bitmapCache = object : LruCache<Int, ImageBitmap>(24) {}

    suspend fun encodeUriToCompactDataUri(context: Context, uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    return@withContext Result.failure(IllegalArgumentException("Could not read selected image."))
                }

                var sampleSize = 1
                val largest = max(bounds.outWidth, bounds.outHeight)
                while (largest / sampleSize > MAX_DIMENSION * 2) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = resolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                } ?: return@withContext Result.failure(IllegalArgumentException("Failed to decode image."))

                val scale = minOf(1f, MAX_DIMENSION.toFloat() / max(decoded.width, decoded.height))
                val targetW = (decoded.width * scale).roundToInt().coerceAtLeast(1)
                val targetH = (decoded.height * scale).roundToInt().coerceAtLeast(1)
                val scaled = if (scale < 1f) {
                    Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                        if (it != decoded) decoded.recycle()
                    }
                } else {
                    decoded
                }

                val out = ByteArrayOutputStream()
                var quality = 78
                var encoded: String
                do {
                    out.reset()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    encoded = "$DATA_URI_PREFIX$b64"
                    quality -= 12
                } while (encoded.length > MAX_DATA_URI_CHARS && quality >= 28)

                scaled.recycle()

                if (encoded.length > 245_000) {
                    Result.failure(IllegalArgumentException("Image is too large. Please pick a smaller photo."))
                } else {
                    Result.success(encoded)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun decodeDataUri(dataUri: String): ImageBitmap? {
        if (!dataUri.startsWith("data:image/")) return null
        val key = dataUri.hashCode()
        bitmapCache.get(key)?.let { return it }
        val commaIndex = dataUri.indexOf(',')
        if (commaIndex < 0) return null
        return try {
            val base64Part = dataUri.substring(commaIndex + 1)
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            bmp.asImageBitmap().also { bitmapCache.put(key, it) }
        } catch (_: Exception) {
            null
        }
    }
}
