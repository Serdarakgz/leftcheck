package com.example.bluetoothapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationManagerCompat

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_WITH_ME) return

        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, DEFAULT_NOTIFICATION_ID)
        val macAddress = intent.getStringExtra(EXTRA_MAC_ADDRESS)
        if (macAddress != null) {
            DebugLog.log(
                context,
                TAG,
                "'With Me' tapped for mac=$macAddress, notificationId=$notificationId",
            )
            val ackIntent = Intent(context, StepMonitorService::class.java).apply {
                action = StepMonitorService.ACTION_ACKNOWLEDGE_WITH_ME
                putExtra(StepMonitorService.EXTRA_MAC_ADDRESS, macAddress)
            }
            try {
                context.startService(ackIntent)
            } catch (_: Exception) {
                // Service is not running or background start is restricted; safe no-op.
            }
        } else {
            Log.d(TAG, "User confirmed device is with them (notificationId=$notificationId)")
        }
        NotificationManagerCompat.from(context).cancel(notificationId)
    }

    companion object {
        const val ACTION_WITH_ME = "com.example.bluetoothapp.ACTION_WITH_ME"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_MAC_ADDRESS = "extra_mac_address"
        private const val DEFAULT_NOTIFICATION_ID = 1001
        private const val TAG = "NotificationAction"
    }
}
