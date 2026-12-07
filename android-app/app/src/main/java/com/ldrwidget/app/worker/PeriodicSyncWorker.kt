package com.ldrwidget.app.worker

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ldrwidget.app.LdrApplication
import com.ldrwidget.app.util.ImageUtils
import com.ldrwidget.app.widget.CoupleWidget
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * OEM battery-saver fallback (Xiaomi / Oppo / Vivo / Samsung):
 * Runs every 30 minutes when network is connected to check Firestore for newer
 * `latestMoment.createdAt` or partner `memberMoods` updates in case FCM was throttled.
 */
class PeriodicSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as? LdrApplication)?.container
            ?: return Result.success()

        val currentUser = container.authRepository.currentUser ?: return Result.success()

        return try {
            val myProfile = container.roomRepository.fetchUserOnce(currentUser.uid)
                ?: return Result.success()
            val roomId = myProfile.roomId
            if (roomId.isNullOrBlank()) {
                return Result.success()
            }

            val room = container.roomRepository.fetchRoomOnce(roomId)
            if (room == null || (!room.isPaired && room.activeInviteCode == null)) {
                container.roomRepository.cleanupAfterPartnerLeft(currentUser.uid, roomId)
                return Result.success()
            }

            val partnerUid = room.partnerUid(currentUser.uid) ?: return Result.success()
            val partnerName = container.roomRepository.fetchUserOnce(partnerUid)?.displayName
                ?: "Pasangan"

            val dataStore = container.widgetDataStore
            val currentState = dataStore.getState()
            var changed = false

            if (currentState.roomId != roomId || currentState.partnerName != partnerName) {
                dataStore.updateRoomMetadata(roomId, partnerUid, partnerName)
                changed = true
            }

            room.latestMoment?.let { latest ->
                val localFileExists = currentState.localImagePath.isNotBlank() &&
                    File(currentState.localImagePath).exists()
                val isNewerMoment = latest.createdAtMillis > currentState.momentCreatedAt ||
                    latest.imageUrl != currentState.imageUrl ||
                    !localFileExists

                if (isNewerMoment) {
                    val savedPath = ImageUtils.downloadAndSaveWidgetBitmap(
                        context = applicationContext,
                        okHttpClient = container.okHttpClient,
                        imageUrl = latest.imageUrl,
                        maxDimension = ImageUtils.MAX_WIDGET_DIMENSION,
                    ) ?: currentState.localImagePath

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
                        localImagePath = savedPath,
                        caption = latest.caption.orEmpty(),
                        momentCreatedAt = latest.createdAtMillis,
                    )
                    changed = true
                }
            }

            room.memberMoods[partnerUid]?.let { partnerMood ->
                val isNewerMood = partnerMood.updatedAtMillis > currentState.partnerMoodUpdatedAt ||
                    partnerMood.mood != currentState.partnerMood

                if (isNewerMood) {
                    dataStore.updatePartnerMood(
                        partnerName = partnerName,
                        mood = partnerMood.mood,
                        moodUpdatedAt = partnerMood.updatedAtMillis,
                    )
                    changed = true
                }
            }

            if (changed) {
                CoupleWidget().updateAll(applicationContext)
            }

            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "ldr_periodic_widget_sync"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<PeriodicSyncWorker>(
                30,
                TimeUnit.MINUTES,
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
