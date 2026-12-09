package com.example.bluetoothapp

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.Locale

object NotificationHelper {

    private const val TAG = "NotificationHelper"

    private const val SILENT_CHANNEL_ID = "disconnect_silent_alerts"

    private const val LEGACY_URGENT_CHANNEL_ID = "disconnect_urgent_alerts"
    private const val URGENT_CHANNEL_ID = "disconnect_urgent_alerts_v2"

    private const val SERVICE_CHANNEL_ID = "step_monitor_service"

    private const val COLOR_INSPECTOR_NAVY = 0xFF163A6B.toInt()
    private const val COLOR_EXTRUSION_CRIMSON = 0xFFC82323.toInt()

    // Max-amplitude (255) multi-pulse hardware waveforms
    private val PULSE_1_TIMINGS = longArrayOf(0L, 500L)
    private val PULSE_1_AMPLITUDES = intArrayOf(0, 255)

    private val PULSE_2_TIMINGS = longArrayOf(0L, 450L, 200L, 550L)
    private val PULSE_2_AMPLITUDES = intArrayOf(0, 255, 0, 255)

    private val PULSE_3_TIMINGS = longArrayOf(0L, 420L, 180L, 420L, 180L, 620L)
    private val PULSE_3_AMPLITUDES = intArrayOf(0, 255, 0, 255, 0, 255)

    const val SERVICE_NOTIFICATION_ID = 1000

    fun notificationIdFor(macAddress: String): Int {
        val normalized = macAddress.trim().uppercase(Locale.US)
        return 2000 + (normalized.hashCode() and 0x0FFF)
    }

    fun tier3NotificationIdFor(macAddress: String): Int {
        val normalized = macAddress.trim().uppercase(Locale.US)
        return 3000 + (normalized.hashCode() and 0x0FFF)
    }

    fun cancelDeviceNotifications(context: Context, macAddress: String) {
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(notificationIdFor(macAddress))
        manager.cancel(tier3NotificationIdFor(macAddress))
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            manager.deleteNotificationChannel(LEGACY_URGENT_CHANNEL_ID)

            val silentChannel = NotificationChannel(
                SILENT_CHANNEL_ID,
                context.getString(R.string.notif_channel_silent_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.notif_channel_silent_desc)
            }

            val urgentChannel = NotificationChannel(
                URGENT_CHANNEL_ID,
                context.getString(R.string.notif_channel_urgent_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notif_channel_urgent_desc)
                enableVibration(false)
            }

            val serviceChannel = NotificationChannel(
                SERVICE_CHANNEL_ID,
                context.getString(R.string.notif_channel_service_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.notif_channel_service_desc)
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }

            manager.createNotificationChannel(silentChannel)
            manager.createNotificationChannel(urgentChannel)
            manager.createNotificationChannel(serviceChannel)
        }
    }

    fun triggerHardwarePulseVibration(
        context: Context,
        pulseCount: Int,
        ignoreSilentMode: Boolean = false,
    ) {
        try {
            if (!ignoreSilentMode) {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                if (audioManager?.ringerMode == AudioManager.RINGER_MODE_SILENT) {
                    return
                }
            }

            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager =
                    context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }

            if (vibrator == null || !vibrator.hasVibrator()) return

            val clampedPulses = pulseCount.coerceIn(1, 3)
            val (timings, amplitudes) = when (clampedPulses) {
                2 -> PULSE_2_TIMINGS to PULSE_2_AMPLITUDES
                3 -> PULSE_3_TIMINGS to PULSE_3_AMPLITUDES
                else -> PULSE_1_TIMINGS to PULSE_1_AMPLITUDES
            }

            if (ignoreSilentMode) {
                vibrator.cancel()
            }

            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    val effect = if (vibrator.hasAmplitudeControl()) {
                        VibrationEffect.createWaveform(timings, amplitudes, -1)
                    } else {
                        VibrationEffect.createWaveform(timings, -1)
                    }
                    val attributes = VibrationAttributes.Builder()
                        .setUsage(VibrationAttributes.USAGE_NOTIFICATION)
                        .build()
                    vibrator.vibrate(effect, attributes)
                }

                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                    val effect = if (vibrator.hasAmplitudeControl()) {
                        VibrationEffect.createWaveform(timings, amplitudes, -1)
                    } else {
                        VibrationEffect.createWaveform(timings, -1)
                    }
                    vibrator.vibrate(effect)
                }

                else -> {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(timings, -1)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to trigger hardware pulse vibration", e)
        }
    }

    fun showTier1SilentNotification(
        context: Context,
        macAddress: String,
        deviceName: String,
    ) {
        ensureChannels(context)
        if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) &&
            (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED)
        ) {
            return
        }

        val notificationId = notificationIdFor(macAddress)
        val contentPendingIntent = buildContentPendingIntent(context, notificationId)
        val withMePendingIntent = buildWithMePendingIntent(context, notificationId, macAddress)

        val bodyText = context.getString(R.string.notif_tier1_body)
        val withMeLabel = context.getString(R.string.notif_action_with_me)

        val notification = NotificationCompat.Builder(context, SILENT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield_check)
            .setColor(COLOR_INSPECTOR_NAVY)
            .setContentTitle(context.getString(R.string.notif_tier1_title, deviceName))
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setContentIntent(contentPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSilent(true)
            .setAutoCancel(true)
            .addAction(0, withMeLabel, withMePendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    fun showTier2UrgentNotification(
        context: Context,
        macAddress: String,
        deviceName: String,
        contentText: String,
    ) {
        ensureChannels(context)
        if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) &&
            (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED)
        ) {
            return
        }

        val notificationId = notificationIdFor(macAddress)
        val contentPendingIntent = buildContentPendingIntent(context, notificationId)
        val withMePendingIntent = buildWithMePendingIntent(context, notificationId, macAddress)
        val withMeLabel = context.getString(R.string.notif_action_with_me)

        val notification = NotificationCompat.Builder(context, URGENT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield_check)
            .setColor(COLOR_EXTRUSION_CRIMSON)
            .setContentTitle(context.getString(R.string.notif_tier2_title, deviceName))
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setContentIntent(contentPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_SOUND)
            .setVibrate(LongArray(0))
            .setAutoCancel(true)
            .addAction(0, withMeLabel, withMePendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)

        val pulseCount = DeviceAlertProfileStore.getLevel(context, macAddress)
        triggerHardwarePulseVibration(context, pulseCount)
    }

    fun showTier3FinalCheckNotification(
        context: Context,
        macAddress: String,
        deviceName: String,
    ) {
        ensureChannels(context)
        if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) &&
            (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED)
        ) {
            return
        }

        val notificationId = tier3NotificationIdFor(macAddress)
        val contentPendingIntent = buildContentPendingIntent(context, notificationId)
        val withMePendingIntent = buildWithMePendingIntent(context, notificationId, macAddress)
        val bodyText = context.getString(R.string.notif_tier3_body, deviceName)
        val withMeLabel = context.getString(R.string.notif_action_with_me)

        val notification = NotificationCompat.Builder(context, URGENT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield_check)
            .setColor(COLOR_EXTRUSION_CRIMSON)
            .setContentTitle(context.getString(R.string.notif_tier3_title))
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setContentIntent(contentPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_SOUND)
            .setVibrate(LongArray(0))
            .setAutoCancel(true)
            .addAction(0, withMeLabel, withMePendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
        triggerHardwarePulseVibration(context, 1)
    }

    fun buildServiceNotification(context: Context, activeCount: Int): Notification {
        ensureChannels(context)

        val contentText = context.getString(R.string.notif_service_body, activeCount)

        return NotificationCompat.Builder(context, SERVICE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield_check)
            .setColor(COLOR_INSPECTOR_NAVY)
            .setContentTitle(context.getString(R.string.notif_service_title))
            .setContentText(contentText)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    fun updateServiceNotification(context: Context, activeCount: Int) {
        ensureChannels(context)
        if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) &&
            (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED)
        ) {
            return
        }
        NotificationManagerCompat.from(context)
            .notify(SERVICE_NOTIFICATION_ID, buildServiceNotification(context, activeCount))
    }

    private fun buildContentPendingIntent(
        context: Context,
        requestCode: Int,
    ): PendingIntent {
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildWithMePendingIntent(
        context: Context,
        notificationId: Int,
        macAddress: String,
    ): PendingIntent {
        val withMeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_WITH_ME
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(NotificationActionReceiver.EXTRA_MAC_ADDRESS, macAddress)
        }
        return PendingIntent.getBroadcast(
            context,
            notificationId,
            withMeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
