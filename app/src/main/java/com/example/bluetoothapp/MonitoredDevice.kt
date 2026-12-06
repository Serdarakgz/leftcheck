package com.example.bluetoothapp

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "monitored_devices")
data class MonitoredDevice(
    @PrimaryKey val macAddress: String,
    val deviceName: String,
    val isMonitored: Boolean = true,
    val deviceType: String = "EARBUDS",
    val customChecklist: String? = null,
)
