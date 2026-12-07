package com.ldrwidget.app.service

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.ldrwidget.app.LdrApplication
import com.ldrwidget.app.util.NotificationHelper
import com.ldrwidget.app.worker.WidgetSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles incoming FCM High-Priority Data Messages from Cloudflare Worker.
 * IMPORTANT: Never downloads images directly inside `onMessageReceived()` to avoid
 * FCM execution timeouts; MOMENT and MOOD updates immediately delegate to expedited WorkManager.
 */
class LdrFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val app = applicationContext as? LdrApplication ?: return
        serviceScope.launch {
            app.container.authRepository.syncFcmToken(explicitToken = token)
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        val data = remoteMessage.data
        if (data.isEmpty()) return

        when (data["type"]?.uppercase()) {
            "POKE" -> {
                val senderName = data["senderName"].orEmpty().ifBlank { "Pasanganmu" }
                NotificationHelper.showPokeNotification(applicationContext, senderName)
            }

            "MOMENT", "MOOD" -> {
                WidgetSyncWorker.enqueueImmediate(
                    context = applicationContext,
                    type = data["type"].orEmpty(),
                    roomId = data["roomId"].orEmpty(),
                    senderName = data["senderName"].orEmpty(),
                    momentType = data["momentType"].orEmpty(),
                    imageUrl = data["imageUrl"].orEmpty(),
                    caption = data["caption"].orEmpty(),
                    mood = data["mood"].orEmpty(),
                    sentAt = data["sentAt"]?.toLongOrNull() ?: System.currentTimeMillis(),
                )
            }
        }
    }
}
