package com.example.bluetoothapp

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MonitoredDeviceDao {

    @Query("SELECT * FROM monitored_devices")
    fun observeAllDevices(): Flow<List<MonitoredDevice>>

    @Query("SELECT * FROM monitored_devices WHERE macAddress = :macAddress LIMIT 1")
    suspend fun getDeviceByMac(macAddress: String): MonitoredDevice?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevice(device: MonitoredDevice)

    @Query("DELETE FROM monitored_devices WHERE macAddress = :macAddress")
    suspend fun deleteByMac(macAddress: String)
}
