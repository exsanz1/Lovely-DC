package com.ldrwidget.app.worker

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.ldrwidget.app.LdrApplication
import com.ldrwidget.app.util.ImageUtils
import com.ldrwidget.app.util.NotificationHelper
import com.ldrwidget.app.widget.CoupleWidget
import java.io.File

/**
 * Expedited WorkManager worker triggered by FCM MOMENT/MOOD messages or manual widget refresh.
 * Downloads image safely, downscales strictly to <= 450px for Glance RemoteViews, updates
 * Preferences DataStore, and refreshes all CoupleWidget instances.
 */
class WidgetSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val notification = NotificationHelper.buildSyncForegroundNotification(applicationContext)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NotificationHelper.SYNC_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(NotificationHelper.SYNC_NOTIFICATION_ID, notification)
        }
    }

    override suspend fun doWork(): Result {
        val container = (applicationContext as? LdrApplication)?.container
            ?: return Result.failure()

        val dataStore = container.widgetDataStore
        val type = inputData.getString(KEY_TYPE).orEmpty().uppercase()
        val forceFirestore = inputData.getBoolean(KEY_FORCE_FIRESTORE, false)

        return try {
            if (forceFirestore || type.isBlank()) {
                syncFromFirestore(container)
            } else {
                val roomId = inputData.getString(KEY_ROOM_ID).orEmpty()
                val senderName = inputData.getString(KEY_SENDER_NAME).orEmpty()
                val momentType = inputData.getString(KEY_MOMENT_TYPE).orEmpty()
                val imageUrl = inputData.getString(KEY_IMAGE_URL).orEmpty()
                val caption = inputData.getString(KEY_CAPTION).orEmpty()
                val mood = inputData.getString(KEY_MOOD).orEmpty()
                val sentAt = inputData.getLong(KEY_SENT_AT, System.currentTimeMillis())

                val currentState = dataStore.getState()
                // Ignore stale or foreign room FCM updates; if local roomId is unknown yet, sync authoritatively from Firestore
                if (roomId.isBlank() || currentState.roomId.isBlank()) {
                    syncFromFirestore(container)
                    CoupleWidget().updateAll(applicationContext)
                    return Result.success()
                }
                if (roomId != currentState.roomId) {
                    return Result.success()
                }

                val localFileExists = currentState.localImagePath.isNotBlank() &&
                    File(currentState.localImagePath).exists()

                if (type == "MOMENT" || (imageUrl.isNotBlank() && (imageUrl != currentState.imageUrl || !localFileExists))) {
                    val savedPath = if (imageUrl.isNotBlank()) {
                        ImageUtils.downloadAndSaveWidgetBitmap(
                            context = applicationContext,
                            okHttpClient = container.okHttpClient,
                            imageUrl = imageUrl,
                            maxDimension = ImageUtils.MAX_WIDGET_DIMENSION,
                        )
                    } else {
                        null
                    }

                    dataStore.updateMoment(
                        roomId = roomId.ifBlank { null },
                        senderName = senderName.ifBlank { null },
                        momentType = momentType.ifBlank { null },
                        imageUrl = imageUrl.ifBlank { null },
                        localImagePath = savedPath ?: currentState.localImagePath,
                        caption = caption,
                        momentCreatedAt = sentAt,
                    )
                }

                if (type == "MOOD" && mood.isNotBlank()) {
                    dataStore.updatePartnerMood(
                        partnerName = senderName.ifBlank { null },
                        mood = mood,
                        moodUpdatedAt = sentAt,
                    )
                }
            }

            CoupleWidget().updateAll(applicationContext)
            Result.success()
        } catch (_: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    private suspend fun syncFromFirestore(container: com.ldrwidget.app.di.AppContainer) {
        val currentUser = container.authRepository.currentUser ?: return
        val myProfile = container.roomRepository.fetchUserOnce(currentUser.uid) ?: return
        val roomId = myProfile.roomId
        if (roomId.isNullOrBlank()) {
            container.roomRepository.resetLocalWidgetState()
            return
        }

        val room = container.roomRepository.fetchRoomOnce(roomId)
        if (room == null || (!room.isPaired && room.activeInviteCode == null)) {
            container.roomRepository.cleanupAfterPartnerLeft(currentUser.uid, roomId)
            return
        }

        val partnerUid = room.partnerUid(currentUser.uid)
        val partnerProfile = partnerUid?.let { container.roomRepository.fetchUserOnce(it) }
        val partnerName = partnerProfile?.displayName ?: "Pasangan"

        val dataStore = container.widgetDataStore
        dataStore.updateRoomMetadata(
            roomId = roomId,
            partnerUid = partnerUid.orEmpty(),
            partnerName = partnerName,
        )

        val currentState = dataStore.getState()

        room.latestMoment?.let { latest ->
            val localFileExists = currentState.localImagePath.isNotBlank() &&
                File(currentState.localImagePath).exists()
            val needsDownload = latest.imageUrl != currentState.imageUrl || !localFileExists

            val localPath = if (needsDownload) {
                ImageUtils.downloadAndSaveWidgetBitmap(
                    context = applicationContext,
                    okHttpClient = container.okHttpClient,
                    imageUrl = latest.imageUrl,
                    maxDimension = ImageUtils.MAX_WIDGET_DIMENSION,
                ) ?: currentState.localImagePath
            } else {
                currentState.localImagePath
            }

            val senderName = if (latest.senderUid == currentUser.uid) {
                myProfile.displayName
            } else {
                partnerName
            }

            dataStore.updateMoment(
                roomId = roomId,
                senderName = senderName,
                momentType = latest.type.name,
                imageUrl = latest.imageUrl,
                localImagePath = localPath,
                caption = latest.caption.orEmpty(),
                momentCreatedAt = latest.createdAtMillis,
            )
        }

        partnerUid?.let { pUid ->
            room.memberMoods[pUid]?.let { partnerMood ->
                dataStore.updatePartnerMood(
                    partnerName = partnerName,
                    mood = partnerMood.mood,
                    moodUpdatedAt = partnerMood.updatedAtMillis,
                )
            }
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "widget_sync_immediate"
        private const val KEY_TYPE = "type"
        private const val KEY_ROOM_ID = "room_id"
        private const val KEY_SENDER_NAME = "sender_name"
        private const val KEY_MOMENT_TYPE = "moment_type"
        private const val KEY_IMAGE_URL = "image_url"
        private const val KEY_CAPTION = "caption"
        private const val KEY_MOOD = "mood"
        private const val KEY_SENT_AT = "sent_at"
        private const val KEY_FORCE_FIRESTORE = "force_firestore"

        fun enqueueImmediate(
            context: Context,
            type: String,
            roomId: String,
            senderName: String,
            momentType: String,
            imageUrl: String,
            caption: String,
            mood: String,
            sentAt: Long,
        ) {
            val request = OneTimeWorkRequestBuilder<WidgetSyncWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .setInputData(
                    workDataOf(
                        KEY_TYPE to type,
                        KEY_ROOM_ID to roomId,
                        KEY_SENDER_NAME to senderName,
                        KEY_MOMENT_TYPE to momentType,
                        KEY_IMAGE_URL to imageUrl,
                        KEY_CAPTION to caption,
                        KEY_MOOD to mood,
                        KEY_SENT_AT to sentAt,
                        KEY_FORCE_FIRESTORE to false,
                    ),
                )
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        fun enqueueFirestoreRefresh(context: Context) {
            val request = OneTimeWorkRequestBuilder<WidgetSyncWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .setInputData(workDataOf(KEY_FORCE_FIRESTORE to true))
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }
}
