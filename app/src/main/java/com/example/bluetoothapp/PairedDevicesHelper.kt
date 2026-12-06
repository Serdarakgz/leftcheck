package com.example.bluetoothapp

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

data class PairedDeviceInfo(
    val macAddress: String,
    val name: String,
)

object PairedDevicesHelper {

    @SuppressLint("MissingPermission")
    fun getPairedDevices(context: Context): List<PairedDeviceInfo> {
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
        if (!hasPermission) return emptyList()

        val bluetoothManager =
            context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val bluetoothAdapter = bluetoothManager?.adapter ?: return emptyList()

        return bluetoothAdapter.bondedDevices
            .orEmpty()
            .map { device ->
                PairedDeviceInfo(
                    macAddress = device.address,
                    name = device.name ?: "Unknown device",
                )
            }
    }
}
