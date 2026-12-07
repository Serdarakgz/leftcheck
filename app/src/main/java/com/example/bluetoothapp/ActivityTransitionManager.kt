package com.example.bluetoothapp

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionRequest
import com.google.android.gms.location.DetectedActivity

object ActivityTransitionManager {

    private const val TAG = "ActivityTransitionMgr"
    private const val REQUEST_CODE = 3000

    @SuppressLint("MissingPermission")
    fun registerTransitions(context: Context) {
        val appContext = context.applicationContext

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val hasPermission = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACTIVITY_RECOGNITION,
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasPermission) {
                DebugLog.log(
                    appContext,
                    TAG,
                    "Cannot register activity transitions: ACTIVITY_RECOGNITION permission missing",
                )
                return
            }
        }

        val transitions = listOf(
            ActivityTransition.Builder()
                .setActivityType(DetectedActivity.IN_VEHICLE)
                .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER)
                .build(),
            ActivityTransition.Builder()
                .setActivityType(DetectedActivity.IN_VEHICLE)
                .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_EXIT)
                .build(),
        )

        val request = ActivityTransitionRequest(transitions)

        val intent = Intent(appContext, ActivityTransitionReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )

        ActivityRecognition.getClient(appContext)
            .requestActivityTransitionUpdates(request, pendingIntent)
            .addOnSuccessListener {
                DebugLog.log(appContext, TAG, "Successfully registered IN_VEHICLE activity transitions")
            }
            .addOnFailureListener { e ->
                DebugLog.log(appContext, TAG, "Failed to register IN_VEHICLE activity transitions: ${e.message}")
            }
    }
}
