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
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BluetoothDisconnectReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BluetoothDevice.ACTION_ACL_DISCONNECTED) return

        val bluetoothManager =
            context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        if (bluetoothManager?.adapter?.isEnabled != true) {
            DebugLog.log(context, TAG, "Disconnect ignored: phone Bluetooth is turning off or disabled")
            return
        }

        val device = IntentCompat.getParcelableExtra(
            intent,
            BluetoothDevice.EXTRA_DEVICE,
            BluetoothDevice::class.java,
        ) ?: return

        val deviceName = getBondedDeviceName(context, device) ?: return
        val appContext = context.applicationContext
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val savedDevice = AppDatabase.getInstance(appContext)
                    .monitoredDeviceDao()
                    .getDeviceByMac(device.address)

                if (savedDevice?.isMonitored == true) {
                    if (savedDevice.deviceType == "CAR") {
                        // Instant exit checklist: no step counting, no ACTIVITY_RECOGNITION, no service.
                        val checklistText = savedDevice.customChecklist?.takeIf { it.isNotBlank() }
                            ?: appContext.getString(R.string.default_car_checklist)
                        NotificationHelper.showTier2UrgentNotification(
                            context = appContext,
                            macAddress = device.address,
                            deviceName = deviceName,
                            contentText = checklistText,
                        )
                        DebugLog.log(
                            appContext,
                            TAG,
                            "CAR device disconnected; firing instant exit checklist for $deviceName (${device.address})",
                        )
                        return@launch
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val hasActivityRecognition = ContextCompat.checkSelfPermission(
                            appContext,
                            Manifest.permission.ACTIVITY_RECOGNITION,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!hasActivityRecognition) {
                            DebugLog.log(
                                appContext,
                                TAG,
                                "ACTIVITY_RECOGNITION permission missing; cannot start StepMonitorService for $deviceName",
                            )
                            NotificationHelper.showTier1SilentNotification(
                                appContext,
                                device.address,
                                deviceName,
                            )
                            return@launch
                        }
                    }

                    DebugLog.log(
                        appContext,
                        TAG,
                        "Starting StepMonitorService for deviceName=$deviceName, deviceType=${savedDevice.deviceType}, mac=${device.address}",
                    )
                    val serviceIntent = Intent(appContext, StepMonitorService::class.java).apply {
                        action = StepMonitorService.ACTION_START_MONITORING
                        putExtra(StepMonitorService.EXTRA_MAC_ADDRESS, device.address)
                        putExtra(StepMonitorService.EXTRA_DEVICE_NAME, deviceName)
                        putExtra(StepMonitorService.EXTRA_DEVICE_TYPE, savedDevice.deviceType)
                        putExtra(
                            StepMonitorService.EXTRA_CUSTOM_CHECKLIST,
                            savedDevice.customChecklist,
                        )
                    }
                    try {
                        ContextCompat.startForegroundService(appContext, serviceIntent)
                    } catch (e: SecurityException) {
                        Log.w(TAG, "Foreground service start blocked (SecurityException)", e)
                        NotificationHelper.showTier1SilentNotification(
                            appContext,
                            device.address,
                            deviceName,
                        )
                    } catch (e: IllegalStateException) {
                        Log.w(TAG, "Foreground service start blocked (IllegalStateException)", e)
                        NotificationHelper.showTier1SilentNotification(
                            appContext,
                            device.address,
                            deviceName,
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun getBondedDeviceName(context: Context, device: BluetoothDevice): String? {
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

        if (!hasPermission) return null
        if (device.bondState != BluetoothDevice.BOND_BONDED) return null

        return device.name ?: context.getString(R.string.unknown_device_name)
    }

    companion object {
        private const val TAG = "BluetoothDisconnect"
    }
}
