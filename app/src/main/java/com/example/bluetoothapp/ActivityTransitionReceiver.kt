package com.example.bluetoothapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionResult
import com.google.android.gms.location.DetectedActivity

class ActivityTransitionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (!ActivityTransitionResult.hasResult(intent)) return

        val result = ActivityTransitionResult.extractResult(intent) ?: return
        for (event in result.transitionEvents) {
            if (event.activityType == DetectedActivity.IN_VEHICLE) {
                when (event.transitionType) {
                    ActivityTransition.ACTIVITY_TRANSITION_ENTER -> {
                        VehicleStateStore.setInVehicle(context, true)
                        DebugLog.log(
                            context,
                            TAG,
                            "Entered vehicle transition detected (isInVehicle=true)",
                        )
                        if (MonitoringStateHolder.activeSessions.value.isNotEmpty()) {
                            val vehicleIntent = Intent(context, StepMonitorService::class.java).apply {
                                action = StepMonitorService.ACTION_VEHICLE_ENTERED
                            }
                            try {
                                // Only delivered to an already-running service; never cold-starts it.
                                context.startService(vehicleIntent)
                            } catch (_: Exception) {
                                // Service not running or background start restricted; safe no-op.
                            }
                        }
                    }
                    ActivityTransition.ACTIVITY_TRANSITION_EXIT -> {
                        VehicleStateStore.setInVehicle(context, false)
                        DebugLog.log(
                            context,
                            TAG,
                            "Exited vehicle transition detected (isInVehicle=false)",
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val TAG = "ActivityTransition"
    }
}
