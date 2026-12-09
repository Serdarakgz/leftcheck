package com.example.bluetoothapp

import android.content.Context
import androidx.core.content.edit

object VehicleStateStore {
    private const val PREFS_NAME = "leftcheck_vehicle_state"
    private const val KEY_IS_IN_VEHICLE = "is_in_vehicle"
    private const val KEY_LAST_UPDATED_MS = "last_updated_ms"
    private const val STALE_VEHICLE_STATE_TIMEOUT_MS = 3 * 60 * 60 * 1000L
    private const val CLOCK_BACKWARD_TOLERANCE_MS = 5 * 60 * 1000L

    fun setInVehicle(context: Context, inVehicle: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit {
            putBoolean(KEY_IS_IN_VEHICLE, inVehicle)
            putLong(KEY_LAST_UPDATED_MS, System.currentTimeMillis())
        }
    }

    fun isInVehicle(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_IS_IN_VEHICLE, false)) {
            return false
        }
        val lastUpdatedMs = prefs.getLong(KEY_LAST_UPDATED_MS, 0L)
        val elapsedMs = System.currentTimeMillis() - lastUpdatedMs
        if ((lastUpdatedMs <= 0L) ||
            (elapsedMs > STALE_VEHICLE_STATE_TIMEOUT_MS) ||
            (elapsedMs < -CLOCK_BACKWARD_TOLERANCE_MS)
        ) {
            prefs.edit {
                putBoolean(KEY_IS_IN_VEHICLE, false)
            }
            return false
        }
        return true
    }
}
