package com.ldrwidget.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.ldrwidget.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import kotlin.math.max
import kotlin.math.roundToInt

object ImageUtils {

    private const val MAX_UPLOAD_DIMENSION = 800
    private const val UPLOAD_JPEG_QUALITY = 78
    const val MAX_WIDGET_DIMENSION = 450
    private const val MAX_WIDGET_DOWNLOAD_BYTES = 5 * 1024 * 1024 // 5 MB safety cap
    private const val WIDGET_CACHE_DIR = "widget_cache"
    private val GENERIC_CLOUDINARY_PATH = Regex("^/[a-zA-Z0-9_-]{1,64}/image/upload/.+")

    /**
     * Allowlists only HTTPS Cloudinary image URLs for the configured cloud name so background
     * workers never fetch arbitrary third-party hosts or tracking pixels.
     */
    fun isAllowedCloudinaryUrl(imageUrl: String): Boolean {
        if (imageUrl.isBlank() || imageUrl.length > 1000) return false
        return try {
            val uri = URI(imageUrl)
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            if (!uri.host.equals("res.cloudinary.com", ignoreCase = true)) return false
            if (uri.userInfo != null || uri.port != -1) return false
            val path = uri.path ?: return false
            if (path.contains("..")) return false
            val cloudName = BuildConfig.CLOUDINARY_CLOUD_NAME.trim()
            if (cloudName.isNotBlank()) {
                path.startsWith("/$cloudName/image/upload/")
            } else {
                GENERIC_CLOUDINARY_PATH.matches(path)
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Compresses an image Uri from Gallery or Camera to max ~800px JPEG (78% quality),
     * automatically correcting EXIF orientation before uploading to Cloudinary.
     */
    suspend fun compressUriForUpload(
        context: Context,
        uri: Uri,
        maxDimension: Int = MAX_UPLOAD_DIMENSION,
        quality: Int = UPLOAD_JPEG_QUALITY,
    ): ByteArray = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: error("Gagal membaca file gambar")

        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val rawBitmap = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: error("Gagal decode gambar")

        val rotated = applyExifRotation(context, uri, rawBitmap)
        if (rotated !== rawBitmap) rawBitmap.recycle()

        val scaled = scaleDownBitmap(rotated, maxDimension)
        if (scaled !== rotated) rotated.recycle()

        try {
            ByteArrayOutputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                out.toByteArray()
            }
        } finally {
            scaled.recycle()
        }
    }

    /**
     * Compresses a Bitmap (e.g., exported from DoodleCanvasScreen) to max ~800px JPEG.
     */
    suspend fun compressBitmapForUpload(
        bitmap: Bitmap,
        maxDimension: Int = MAX_UPLOAD_DIMENSION,
        quality: Int = UPLOAD_JPEG_QUALITY,
    ): ByteArray = withContext(Dispatchers.IO) {
        val scaled = scaleDownBitmap(bitmap, maxDimension)
        try {
            ByteArrayOutputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                out.toByteArray()
            }
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    /**
     * Downloads an image URL, downscales it strictly to <= 450px for safe RemoteViews/Glance
     * rendering (prevents TransactionTooLargeException), and saves to internal cache.
     */
    suspend fun downloadAndSaveWidgetBitmap(
        context: Context,
        okHttpClient: OkHttpClient,
        imageUrl: String,
        maxDimension: Int = MAX_WIDGET_DIMENSION,
    ): String? = withContext(Dispatchers.IO) {
        if (!isAllowedCloudinaryUrl(imageUrl)) return@withContext null

        val request = Request.Builder().url(imageUrl).get().build()
        val bytes = okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext null
            val body = response.body ?: return@withContext null
            readBoundedBytes(body, MAX_WIDGET_DOWNLOAD_BYTES)
        } ?: return@withContext null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
            ?: return@withContext null

        val scaled = scaleDownBitmap(decoded, maxDimension)
        if (scaled !== decoded) decoded.recycle()

        val cacheDir = File(context.filesDir, WIDGET_CACHE_DIR).apply { mkdirs() }
        val targetFile = File(cacheDir, "widget_${System.currentTimeMillis()}.jpg")

        try {
            FileOutputStream(targetFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, fos)
            }
            // Clean up previous cached widget images so internal storage stays tiny
            cacheDir.listFiles()?.forEach { file ->
                if (file.absolutePath != targetFile.absolutePath) {
                    file.delete()
                }
            }
            targetFile.absolutePath
        } finally {
            scaled.recycle()
        }
    }

    /**
     * Loads a downscaled RGB_565 bitmap (<= 450px) directly from internal cache for Glance Widget.
     */
    fun loadSafeWidgetBitmap(localPath: String, maxDimension: Int = MAX_WIDGET_DIMENSION): Bitmap? {
        if (localPath.isBlank()) return null
        val file = File(localPath)
        if (!file.exists() || !file.isFile) return null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val scaled = scaleDownBitmap(decoded, maxDimension)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    fun clearWidgetCache(context: Context) {
        val cacheDir = File(context.filesDir, WIDGET_CACHE_DIR)
        cacheDir.listFiles()?.forEach { it.delete() }
    }

    private fun readBoundedBytes(body: ResponseBody, maxBytes: Int): ByteArray? {
        val declaredLength = body.contentLength()
        if (declaredLength > maxBytes) return null

        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var totalRead = 0
        body.byteStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                totalRead += read
                if (totalRead > maxBytes) return null
                out.write(buffer, 0, read)
            }
        }
        return out.toByteArray()
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        val longest = max(width, height)
        while (longest / (inSampleSize * 2) >= maxDim) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun scaleDownBitmap(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val newW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val newH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun applyExifRotation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }

        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
