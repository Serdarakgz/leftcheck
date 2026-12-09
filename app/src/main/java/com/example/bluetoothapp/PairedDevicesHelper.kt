package com.example.bluetoothapp

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.util.Locale

data class PairedDeviceInfo(
    val macAddress: String,
    val name: String,
    val isConnected: Boolean = false,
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

        val gattConnectedAddresses = try {
            bluetoothManager
                .getConnectedDevices(BluetoothProfile.GATT)
                .orEmpty()
                .mapNotNull { it.address }
                .toSet()
        } catch (_: Throwable) {
            emptySet()
        }

        val bonded = try {
            bluetoothAdapter.bondedDevices.orEmpty()
        } catch (_: SecurityException) {
            emptySet()
        }

        return bonded
            .map { device ->
                val connected = isAclConnected(device) || gattConnectedAddresses.contains(device.address)
                PairedDeviceInfo(
                    macAddress = device.address,
                    name = device.name ?: context.getString(R.string.unknown_device_name),
                    isConnected = connected,
                )
            }
            .sortedWith(
                compareByDescending<PairedDeviceInfo> { it.isConnected }
                    .thenBy { it.name.lowercase(Locale.ROOT) },
            )
    }

    private fun isAclConnected(device: BluetoothDevice): Boolean {
        return try {
            val method = device.javaClass.getMethod("isConnected")
            (method.invoke(device) as? Boolean) == true
        } catch (_: Throwable) {
            false
        }
    }
}
