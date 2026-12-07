package com.ldrwidget.app.data.remote

import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

data class NotifyPayloadDto(
    @SerializedName("imageUrl") val imageUrl: String? = null,
    @SerializedName("caption") val caption: String? = null,
    @SerializedName("mood") val mood: String? = null,
    @SerializedName("momentType") val momentType: String? = null,
)

data class NotifyRequestDto(
    @SerializedName("roomId") val roomId: String,
    @SerializedName("type") val type: String, // "MOMENT" | "MOOD" | "POKE"
    @SerializedName("payload") val payload: NotifyPayloadDto? = null,
)

data class NotifyResponseDto(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("delivered") val delivered: Boolean = false,
    @SerializedName("reason") val reason: String? = null,
    @SerializedName("error") val error: String? = null,
)

data class CloudinarySignRequestDto(
    @SerializedName("roomId") val roomId: String,
)

data class CloudinarySignResponseDto(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("cloudName") val cloudName: String = "",
    @SerializedName("apiKey") val apiKey: String = "",
    @SerializedName("timestamp") val timestamp: Long = 0L,
    @SerializedName("folder") val folder: String = "",
    @SerializedName("signature") val signature: String = "",
    @SerializedName("error") val error: String? = null,
)

interface WorkerApiService {
    @POST("notify")
    suspend fun notifyPartner(
        @Header("Authorization") bearerToken: String,
        @Body request: NotifyRequestDto,
    ): Response<NotifyResponseDto>

    @POST("cloudinary-sign")
    suspend fun getCloudinaryUploadSignature(
        @Header("Authorization") bearerToken: String,
        @Body request: CloudinarySignRequestDto,
    ): Response<CloudinarySignResponseDto>
}
