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
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat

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
        Log.d(TAG, "Bonded Bluetooth device connected: $macAddress")

        NotificationManagerCompat.from(context)
            .cancel(NotificationHelper.notificationIdFor(macAddress))

        val reconnectIntent = Intent(context, StepMonitorService::class.java).apply {
            action = StepMonitorService.ACTION_DEVICE_RECONNECTED
            putExtra(StepMonitorService.EXTRA_MAC_ADDRESS, macAddress)
        }
        try {
            context.startService(reconnectIntent)
        } catch (_: Exception) {
            // Service is not running or background start is restricted; safe no-op.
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
