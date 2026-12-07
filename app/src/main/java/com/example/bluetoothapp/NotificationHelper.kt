package com.example.bluetoothapp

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

object NotificationHelper {

    private const val SILENT_CHANNEL_ID = "disconnect_silent_alerts"
    private const val SILENT_CHANNEL_NAME = "Silent Disconnect Alerts"

    private const val URGENT_CHANNEL_ID = "disconnect_urgent_alerts"
    private const val URGENT_CHANNEL_NAME = "Urgent Disconnect Alerts"

    private const val SERVICE_CHANNEL_ID = "step_monitor_service"
    private const val SERVICE_CHANNEL_NAME = "LeftCheck Active Watch"

    private const val COLOR_INSPECTOR_NAVY = 0xFF163A6B.toInt()
    private const val COLOR_EXTRUSION_CRIMSON = 0xFFC82323.toInt()

    const val SERVICE_NOTIFICATION_ID = 1000

    fun notificationIdFor(macAddress: String): Int {
        return 2000 + (macAddress.hashCode() and 0x0FFF)
    }

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val silentChannel = NotificationChannel(
                SILENT_CHANNEL_ID,
                SILENT_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Gentle check-ins when protected Bluetooth gear disconnects"
            }

            val urgentChannel = NotificationChannel(
                URGENT_CHANNEL_ID,
                URGENT_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Urgent vibrating alerts when protected gear may be left behind"
                enableVibration(true)
            }

            val serviceChannel = NotificationChannel(
                SERVICE_CHANNEL_ID,
                SERVICE_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Ongoing status while keeping watch after a disconnect"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }

            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(silentChannel)
            notificationManager.createNotificationChannel(urgentChannel)
            notificationManager.createNotificationChannel(serviceChannel)
        }
    }

    fun showTier1SilentNotification(
        context: Context,
        macAddress: String,
        deviceName: String,
    ) {
        createNotificationChannel(context)
        if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) &&
            (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED)
        ) {
            return
        }

        val notificationId = notificationIdFor(macAddress)
        val withMeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_WITH_ME
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(NotificationActionReceiver.EXTRA_MAC_ADDRESS, macAddress)
        }
        val withMePendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId,
            withMeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val bodyText =
            "Still with you? Tap 'With Me' to confirm, or we'll alert you if you move away."

        val notification = NotificationCompat.Builder(context, SILENT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setColor(COLOR_INSPECTOR_NAVY)
            .setContentTitle("$deviceName disconnected")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSilent(true)
            .setAutoCancel(true)
            .addAction(0, "With Me", withMePendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    fun showTier2UrgentNotification(
        context: Context,
        macAddress: String,
        deviceName: String,
        contentText: String,
    ) {
        createNotificationChannel(context)
        if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) &&
            (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED)
        ) {
            return
        }

        val notificationId = notificationIdFor(macAddress)
        val notification = NotificationCompat.Builder(context, URGENT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setColor(COLOR_EXTRUSION_CRIMSON)
            .setContentTitle("Left behind? Check $deviceName")
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_VIBRATE)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    fun buildServiceNotification(context: Context, activeCount: Int): Notification {
        createNotificationChannel(context)

        val contentText = "Watching $activeCount item(s) after disconnect"

        return NotificationCompat.Builder(context, SERVICE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setColor(COLOR_INSPECTOR_NAVY)
            .setContentTitle("LeftCheck Active")
            .setContentText(contentText)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }
}
