package com.ldrwidget.app.data.remote

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.ldrwidget.app.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class CloudinaryUploadResponse(
    @SerializedName("secure_url") val secureUrl: String?,
    @SerializedName("error") val error: CloudinaryError?,
)

data class CloudinaryError(
    @SerializedName("message") val message: String?,
)

class CloudinaryUploader(
    private val okHttpClient: OkHttpClient,
    private val gson: Gson = Gson(),
) {
    /**
     * Uploads pre-compressed JPEG bytes to Cloudinary using a short-lived SHA-1 signature
     * issued by Cloudflare Worker (`POST /cloudinary-sign`). No unsigned preset or API secret
     * is embedded in the Android APK.
     */
    suspend fun uploadSignedImage(
        jpegBytes: ByteArray,
        sign: CloudinarySignResponseDto,
        fileName: String = "moment_${System.currentTimeMillis()}.jpg",
    ): String = withContext(Dispatchers.IO) {
        require(
            sign.cloudName.isNotBlank() &&
                sign.apiKey.isNotBlank() &&
                sign.signature.isNotBlank() &&
                sign.folder.isNotBlank() &&
                sign.timestamp > 0L,
        ) {
            "Signature upload Cloudinary tidak valid."
        }

        val url = "https://api.cloudinary.com/v1_1/${sign.cloudName}/image/upload"
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("api_key", sign.apiKey)
            .addFormDataPart("timestamp", sign.timestamp.toString())
            .addFormDataPart("folder", sign.folder)
            .addFormDataPart("signature", sign.signature)
            .addFormDataPart(
                "file",
                fileName,
                jpegBytes.toRequestBody("image/jpeg".toMediaType()),
            )
            .build()

        val request = Request.Builder()
            .url(url)
            .post(requestBody)
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            val parsed = runCatching {
                gson.fromJson(rawBody, CloudinaryUploadResponse::class.java)
            }.getOrNull()

            if (!response.isSuccessful) {
                val errMsg = parsed?.error?.message ?: "HTTP ${response.code}"
                error("Gagal upload gambar ke Cloudinary: $errMsg")
            }

            parsed?.secureUrl?.takeIf { ImageUtils.isAllowedCloudinaryUrl(it) }
                ?: error("Cloudinary tidak mengembalikan secure_url yang valid")
        }
    }
}
