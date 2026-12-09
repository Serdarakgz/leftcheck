package com.example.bluetoothapp

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BluetoothConnectReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BluetoothDevice.ACTION_ACL_CONNECTED) return

        val bluetoothManager =
            context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        if (bluetoothManager?.adapter?.isEnabled != true) return

        val device = IntentCompat.getParcelableExtra(
            intent,
            BluetoothDevice.EXTRA_DEVICE,
            BluetoothDevice::class.java,
        ) ?: return

        if (!isBondedWithPermission(context, device)) return

        val macAddress = device.address
        DebugLog.log(context, TAG, "Bonded Bluetooth device reconnected: $macAddress")

        // Clears both the Tier 1/2 notification and any lingering Lv.3 final-check notification.
        NotificationHelper.cancelDeviceNotifications(context, macAddress)

        val reconnectIntent = Intent(context, StepMonitorService::class.java).apply {
            action = StepMonitorService.ACTION_DEVICE_RECONNECTED
            putExtra(StepMonitorService.EXTRA_MAC_ADDRESS, macAddress)
        }
        try {
            context.startService(reconnectIntent)
        } catch (_: Exception) {
            // Service is not running or background start is restricted; safe no-op.
        }

        // Drive-away protection: a saved CAR connecting escalates unanswered Tier 1 sessions.
        if (MonitoringStateHolder.activeSessions.value.isNotEmpty()) {
            val appContext = context.applicationContext
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val savedDevice = AppDatabase.getInstance(appContext)
                        .monitoredDeviceDao()
                        .getDeviceByMac(macAddress)
                    if (savedDevice?.deviceType == "CAR") {
                        DebugLog.log(
                            appContext,
                            TAG,
                            "Saved CAR device connected ($macAddress); notifying StepMonitorService for drive-away check",
                        )
                        val carIntent = Intent(appContext, StepMonitorService::class.java).apply {
                            action = StepMonitorService.ACTION_CAR_CONNECTED
                            putExtra(StepMonitorService.EXTRA_MAC_ADDRESS, macAddress)
                        }
                        try {
                            appContext.startService(carIntent)
                        } catch (_: Exception) {
                            // Service no longer running or background start restricted; safe no-op.
                        }
                    }
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun isBondedWithPermission(context: Context, device: BluetoothDevice): Boolean {
        val hasPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH,
            ) == PackageManager.PERMISSION_GRANTED
        }

        return hasPermission && (device.bondState == BluetoothDevice.BOND_BONDED)
    }

    companion object {
        private const val TAG = "BluetoothConnect"
    }
}
