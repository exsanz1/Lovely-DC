package com.ldrwidget.app.di

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import com.ldrwidget.app.BuildConfig
import com.ldrwidget.app.data.local.WidgetDataStore
import com.ldrwidget.app.data.remote.CloudinaryUploader
import com.ldrwidget.app.data.remote.WorkerApiService
import com.ldrwidget.app.data.repository.AuthRepository
import com.ldrwidget.app.data.repository.RoomRepository
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

class AppContainer(appContext: Context) {

    val okHttpClient: OkHttpClient by lazy {
        val builder = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)

        if (BuildConfig.DEBUG) {
            builder.addInterceptor(
                HttpLoggingInterceptor().apply {
                    // Use BASIC so Authorization Bearer tokens are never logged
                    level = HttpLoggingInterceptor.Level.BASIC
                },
            )
        }
        builder.build()
    }

    val widgetDataStore: WidgetDataStore by lazy {
        WidgetDataStore(appContext)
    }

    private val cloudinaryUploader: CloudinaryUploader by lazy {
        CloudinaryUploader(okHttpClient = okHttpClient)
    }

    private val workerApiService: WorkerApiService? by lazy {
        val rawUrl = BuildConfig.WORKER_BASE_URL.trim()
        if (rawUrl.isBlank() || !rawUrl.startsWith("https://")) {
            null
        } else {
            val baseUrl = if (rawUrl.endsWith("/")) rawUrl else "$rawUrl/"
            Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(okHttpClient)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(WorkerApiService::class.java)
        }
    }

    val authRepository: AuthRepository by lazy {
        AuthRepository(
            auth = FirebaseAuth.getInstance(),
            firestore = FirebaseFirestore.getInstance(),
            messaging = FirebaseMessaging.getInstance(),
        )
    }

    val roomRepository: RoomRepository by lazy {
        RoomRepository(
            context = appContext,
            firestore = FirebaseFirestore.getInstance(),
            authRepository = authRepository,
            cloudinaryUploader = cloudinaryUploader,
            workerApiService = workerApiService,
            widgetDataStore = widgetDataStore,
        )
    }
}
