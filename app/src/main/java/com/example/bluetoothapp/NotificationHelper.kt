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
    private const val SERVICE_CHANNEL_NAME = "Step Monitor Service"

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
                description = "Silent alerts when a monitored Bluetooth device disconnects"
            }

            val urgentChannel = NotificationChannel(
                URGENT_CHANNEL_ID,
                URGENT_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Urgent vibrating alerts when a device may have been left behind"
                enableVibration(true)
            }

            val serviceChannel = NotificationChannel(
                SERVICE_CHANNEL_ID,
                SERVICE_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Ongoing notification while monitoring steps after a disconnect"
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

    fun showDisconnectNotification(context: Context, deviceName: String) {
        showTier1SilentNotification(context, "00:00:00:00:00:00", deviceName)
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

        val notification = NotificationCompat.Builder(context, SILENT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("Bluetooth Disconnected")
            .setContentText("$deviceName disconnected")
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
            .setContentTitle("Did you leave $deviceName behind?")
            .setContentText(contentText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_VIBRATE)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    fun buildServiceNotification(context: Context, monitoredCount: Int): Notification {
        createNotificationChannel(context)

        val contentText = if (monitoredCount == 1) {
            "Monitoring steps for 1 disconnected device"
        } else {
            "Monitoring steps for $monitoredCount disconnected devices"
        }

        return NotificationCompat.Builder(context, SERVICE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("LeftCheck Active")
            .setContentText(contentText)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }
}
