package com.ldrwidget.app.util

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ldrwidget.app.MainActivity
import com.ldrwidget.app.R

object NotificationHelper {

    const val POKE_CHANNEL_ID = "poke_channel"
    const val SYNC_CHANNEL_ID = "widget_sync_channel"
    private const val POKE_NOTIFICATION_ID = 2001
    const val SYNC_NOTIFICATION_ID = 2002

    /**
     * Heartbeat vibration waveform (ms): pause, beat1, gap, beat2, long pause, beat1, gap, beat2.
     */
    val HEARTBEAT_VIBRATION_PATTERN = longArrayOf(0, 120, 100, 180, 400, 120, 100, 180)

    fun createNotificationChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val pokeChannel = NotificationChannel(
            POKE_CHANNEL_ID,
            "Heartbeat Poke",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Notifikasi getaran detak jantung instan dari pasangan"
            enableVibration(true)
            vibrationPattern = HEARTBEAT_VIBRATION_PATTERN
            enableLights(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val syncChannel = NotificationChannel(
            SYNC_CHANNEL_ID,
            "Sinkronisasi Widget",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Memperbarui foto & mood terbaru di Home Screen Widget"
            setShowBadge(false)
            enableVibration(false)
        }

        manager.createNotificationChannel(pokeChannel)
        manager.createNotificationChannel(syncChannel)
    }

    fun showPokeNotification(context: Context, senderName: String) {
        createNotificationChannels(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, POKE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_heart)
            .setContentTitle("$senderName mengirim detak jantung")
            .setContentText("Sedang memikirkanmu sekarang")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVibrate(HEARTBEAT_VIBRATION_PATTERN)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(POKE_NOTIFICATION_ID, notification)
    }

    fun buildSyncForegroundNotification(context: Context): Notification {
        createNotificationChannels(context)
        return NotificationCompat.Builder(context, SYNC_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_heart)
            .setContentTitle("Menyinkronkan widget pasangan...")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }
}
