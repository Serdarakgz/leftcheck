package com.example.bluetoothapp

import android.content.Context
import androidx.core.content.edit

object VehicleStateStore {
    private const val PREFS_NAME = "leftcheck_vehicle_state"
    private const val KEY_IS_IN_VEHICLE = "is_in_vehicle"
    private const val KEY_LAST_UPDATED_MS = "last_updated_ms"

    fun setInVehicle(context: Context, inVehicle: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit {
            putBoolean(KEY_IS_IN_VEHICLE, inVehicle)
            putLong(KEY_LAST_UPDATED_MS, System.currentTimeMillis())
        }
    }

    fun isInVehicle(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_IS_IN_VEHICLE, false)
    }
}
