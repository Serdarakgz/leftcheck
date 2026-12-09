package com.example.bluetoothapp

import android.app.Service
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.util.Locale

class StepMonitorService : Service(), SensorEventListener {

    private data class MonitoringSession(
        val deviceName: String,
        val config: AlertThresholdConfig,
        val customChecklist: String?,
        val startedAtElapsedMs: Long,
        var initialSteps: Long? = null,
        var lastFilteredDelta: Long = 0L,
        var tier1Shown: Boolean = false,
        var tier1TriggeredAtSteps: Long? = null,
        var isAcknowledged: Boolean = false,
        var acknowledgedAtSteps: Long? = null,
        var tier2Sent: Boolean = false,
        var tier3StepCount: Int = 0,
        var tier3Sent: Boolean = false,
        var lastLoggedMilestone: Long = -1L,
        var vehiclePauseStartStepCount: Long? = null,
        var vehicleSafetyValveTriggered: Boolean = false,
        var startedInVehicle: Boolean = false,
    )

    private val sessions = mutableMapOf<String, MonitoringSession>()
    private var sensorManager: SensorManager? = null
    private var isSensorRegistered = false
    private var lastKnownTotalSteps: Long? = null

    private val handler = Handler(Looper.getMainLooper())
    private val timeoutRunnable = object : Runnable {
        override fun run() {
            cleanupExpiredSessions()
            if (sessions.isNotEmpty()) {
                handler.postDelayed(this, TIMEOUT_CHECK_INTERVAL_MS)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_MONITORING -> {
                try {
                    startForeground(
                        NotificationHelper.SERVICE_NOTIFICATION_ID,
                        NotificationHelper.buildServiceNotification(
                            this,
                            sessions.size.coerceAtLeast(1),
                        ),
                    )
                } catch (e: SecurityException) {
                    Log.e(TAG, "Failed to start foreground service due to SecurityException", e)
                    stopSelf()
                    return START_NOT_STICKY
                }
                handleStartMonitoring(intent)
            }
            ACTION_ACKNOWLEDGE_WITH_ME -> handleAcknowledgeWithMe(intent)
            ACTION_DEVICE_RECONNECTED -> handleDeviceReconnected(intent)
            ACTION_CANCEL_DEVICE -> handleCancelDevice(intent)
            ACTION_VEHICLE_ENTERED -> handleVehicleEntered()
            ACTION_CAR_CONNECTED -> handleCarConnected(intent)
            else -> {
                if (sessions.isEmpty()) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun handleStartMonitoring(intent: Intent) {
        val rawMac = intent.getStringExtra(EXTRA_MAC_ADDRESS)
        if (rawMac.isNullOrBlank()) {
            if (sessions.isEmpty()) stopSelf()
            return
        }
        val macAddress = normalizeMac(rawMac)

        ActivityTransitionManager.registerTransitions(this)

        val deviceName = intent.getStringExtra(EXTRA_DEVICE_NAME)
            ?: getString(R.string.unknown_device_name)
        val deviceType = intent.getStringExtra(EXTRA_DEVICE_TYPE) ?: "EARBUDS"
        val customChecklist = intent.getStringExtra(EXTRA_CUSTOM_CHECKLIST)
        val config = DeviceAlertPolicy.forDeviceType(deviceType)
        val alertLevel = DeviceAlertProfileStore.getLevel(this, macAddress)

        sessions[macAddress] = MonitoringSession(
            deviceName = deviceName,
            config = config,
            customChecklist = customChecklist,
            startedAtElapsedMs = SystemClock.elapsedRealtime(),
            startedInVehicle = VehicleStateStore.isInVehicle(this),
        )
        syncMonitoringState()
        DebugLog.log(
            this,
            TAG,
            "Monitoring started for $deviceName ($macAddress), type=$deviceType, level=$alertLevel",
        )

        updateForegroundNotification()

        if (!ensureStepCounterRegistered()) {
            DebugLog.log(
                this,
                TAG,
                "Step counter sensor unavailable; triggering immediate fallback alert for $deviceName ($macAddress)",
            )
            if (config.isSingleTierChecklist) {
                NotificationHelper.showTier2UrgentNotification(
                    context = this,
                    macAddress = macAddress,
                    deviceName = deviceName,
                    contentText = customChecklist?.takeIf { it.isNotBlank() }
                        ?: getString(R.string.default_car_checklist),
                )
            } else {
                NotificationHelper.showTier1SilentNotification(
                    context = this,
                    macAddress = macAddress,
                    deviceName = deviceName,
                )
            }
            sessions.remove(macAddress)
            syncMonitoringState()
            if (sessions.isEmpty()) {
                stopSelf()
            } else {
                updateForegroundNotification()
            }
            return
        }

        scheduleTimeoutCheck()
    }

    private fun handleAcknowledgeWithMe(intent: Intent) {
        val rawMac = intent.getStringExtra(EXTRA_MAC_ADDRESS)
        if (rawMac.isNullOrBlank()) {
            if (sessions.isEmpty()) stopSelf()
            return
        }
        val macAddress = normalizeMac(rawMac)

        val session = sessions[macAddress]
        if (session == null) {
            NotificationHelper.cancelDeviceNotifications(this, macAddress)
            if (sessions.isEmpty()) {
                stopSelf()
            }
            return
        }

        if (session.tier2Sent) {
            NotificationHelper.cancelDeviceNotifications(this, macAddress)
            sessions.remove(macAddress)
            syncMonitoringState()
            DebugLog.log(
                this,
                TAG,
                "'With Me' confirmed after Tier 2 for ${session.deviceName} ($macAddress); ending session",
            )
            if (sessions.isEmpty()) {
                stopSelf()
            } else {
                updateForegroundNotification()
            }
            return
        }

        session.isAcknowledged = true
        session.acknowledgedAtSteps = lastKnownTotalSteps
        DebugLog.log(
            this,
            TAG,
            "'With Me' acknowledged for $macAddress at step count=$lastKnownTotalSteps",
        )
    }

    private fun handleDeviceReconnected(intent: Intent) {
        val rawMac = intent.getStringExtra(EXTRA_MAC_ADDRESS)
        if (rawMac.isNullOrBlank()) {
            if (sessions.isEmpty()) stopSelf()
            return
        }
        val macAddress = normalizeMac(rawMac)

        val removed = sessions.remove(macAddress)
        syncMonitoringState()
        NotificationHelper.cancelDeviceNotifications(this, macAddress)

        if (removed != null) {
            DebugLog.log(this, TAG, "Device reconnected; stopped monitoring $macAddress")
        }

        if (sessions.isEmpty()) {
            stopSelf()
        } else {
            updateForegroundNotification()
        }
    }

    private fun handleCancelDevice(intent: Intent) {
        val rawMac = intent.getStringExtra(EXTRA_MAC_ADDRESS)
        if (rawMac.isNullOrBlank()) {
            if (sessions.isEmpty()) stopSelf()
            return
        }
        val macAddress = normalizeMac(rawMac)

        val removed = sessions.remove(macAddress)
        syncMonitoringState()
        NotificationHelper.cancelDeviceNotifications(this, macAddress)

        if (removed != null) {
            DebugLog.log(this, TAG, "Device disarmed; cancelled monitoring for $macAddress")
        }

        if (sessions.isEmpty()) {
            stopSelf()
        } else {
            updateForegroundNotification()
        }
    }

    private fun handleVehicleEntered() {
        if (sessions.isEmpty()) {
            stopSelf()
            return
        }

        val completedMacs = mutableListOf<String>()
        for ((macAddress, session) in sessions) {
            if (!session.config.isSingleTierChecklist &&
                !session.startedInVehicle &&
                session.tier1Shown &&
                !session.isAcknowledged &&
                !session.tier2Sent
            ) {
                triggerTier2Escalation(
                    macAddress = macAddress,
                    session = session,
                    contentText = getString(
                        R.string.notif_tier2_body_vehicle_entered,
                        session.deviceName,
                    ),
                    logMessage = "Tier 2 urgent alert escalated via IN_VEHICLE ENTER for ${session.deviceName} ($macAddress)",
                    allowLevel3FollowUp = false,
                    completedMacs = completedMacs,
                )
            }
        }
        finalizeCompletedSessions(completedMacs)
    }

    private fun handleCarConnected(intent: Intent) {
        if (sessions.isEmpty()) {
            stopSelf()
            return
        }

        val connectedCarMac = intent.getStringExtra(EXTRA_MAC_ADDRESS)
            ?.takeIf { it.isNotBlank() }
            ?.let(::normalizeMac)
        val completedMacs = mutableListOf<String>()
        for ((macAddress, session) in sessions) {
            if ((macAddress != connectedCarMac) &&
                !session.config.isSingleTierChecklist &&
                session.tier1Shown &&
                !session.isAcknowledged &&
                !session.tier2Sent
            ) {
                triggerTier2Escalation(
                    macAddress = macAddress,
                    session = session,
                    contentText = getString(
                        R.string.notif_tier2_body_car_connected,
                        session.deviceName,
                    ),
                    logMessage = "Tier 2 urgent alert escalated immediately via saved CAR connect ($connectedCarMac) for ${session.deviceName} ($macAddress)",
                    allowLevel3FollowUp = false,
                    completedMacs = completedMacs,
                )
            }
        }
        finalizeCompletedSessions(completedMacs)
    }

    private fun finalizeCompletedSessions(completedMacs: List<String>) {
        if (completedMacs.isNotEmpty()) {
            completedMacs.forEach { sessions.remove(it) }
            syncMonitoringState()
        }
        if (sessions.isEmpty()) {
            stopSelf()
        } else {
            updateForegroundNotification()
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if ((event.sensor.type != Sensor.TYPE_STEP_COUNTER) || event.values.isEmpty()) return

        val totalSteps = event.values[0].toLong()
        lastKnownTotalSteps = totalSteps

        val completedMacs = mutableListOf<String>()
        val inVehicle = VehicleStateStore.isInVehicle(this)

        for ((macAddress, session) in sessions) {
            if (session.initialSteps == null) {
                session.initialSteps = totalSteps
                DebugLog.log(
                    this,
                    TAG,
                    "Initial baseline steps recorded for ${session.deviceName} ($macAddress): $totalSteps",
                )
            }
            if (session.isAcknowledged && (session.acknowledgedAtSteps == null)) {
                session.acknowledgedAtSteps = totalSteps
            }

            val isCarProfile = session.config.isSingleTierChecklist

            if (!isCarProfile && inVehicle && !session.vehicleSafetyValveTriggered) {
                if (session.vehiclePauseStartStepCount == null) {
                    session.vehiclePauseStartStepCount = totalSteps
                    DebugLog.log(
                        this,
                        TAG,
                        "In-vehicle filter paused alerts for ${session.deviceName} ($macAddress) at step=$totalSteps",
                    )
                }
                val vehicleSteps = totalSteps - session.vehiclePauseStartStepCount!!
                if (vehicleSteps >= VEHICLE_SAFETY_VALVE_STEPS) {
                    session.vehicleSafetyValveTriggered = true
                    session.vehiclePauseStartStepCount = null
                    DebugLog.log(
                        this,
                        TAG,
                        "Vehicle safety valve triggered for ${session.deviceName} after $vehicleSteps in-vehicle steps; resuming alert evaluation",
                    )
                } else {
                    continue
                }
            } else {
                if (!inVehicle && (session.vehiclePauseStartStepCount != null)) {
                    val discardedVehicleSteps =
                        (totalSteps - session.vehiclePauseStartStepCount!!).coerceAtLeast(0L)
                    session.initialSteps =
                        (session.initialSteps ?: totalSteps) + discardedVehicleSteps
                    if (session.tier1TriggeredAtSteps != null) {
                        session.tier1TriggeredAtSteps =
                            session.tier1TriggeredAtSteps!! + discardedVehicleSteps
                    }
                    if (session.acknowledgedAtSteps != null) {
                        session.acknowledgedAtSteps =
                            session.acknowledgedAtSteps!! + discardedVehicleSteps
                    }
                    session.vehiclePauseStartStepCount = null
                    DebugLog.log(
                        this,
                        TAG,
                        "Vehicle exit detected for ${session.deviceName}; discarded $discardedVehicleSteps vehicle steps, new baseline=${session.initialSteps}",
                    )
                }
                if (!inVehicle && session.vehicleSafetyValveTriggered) {
                    session.vehicleSafetyValveTriggered = false
                }
            }

            val initialSteps = session.initialSteps ?: totalSteps
            val delta = (totalSteps - initialSteps).coerceAtLeast(0L)
            val filteredStepIncrement =
                (delta - session.lastFilteredDelta).coerceAtLeast(0L).toInt()
            session.lastFilteredDelta = delta

            // A real on-foot step outside a vehicle means the session is no longer "started in vehicle".
            if (!inVehicle && (filteredStepIncrement > 0)) {
                session.startedInVehicle = false
            }

            val currentMilestone = delta / 10
            if (currentMilestone > session.lastLoggedMilestone && currentMilestone > 0) {
                session.lastLoggedMilestone = currentMilestone
                DebugLog.log(
                    this,
                    TAG,
                    "Step delta milestone reached for ${session.deviceName} ($macAddress): ${currentMilestone * 10} steps (total=$totalSteps)",
                )
            }

            if (!session.tier2Sent) {
                if (session.config.isSingleTierChecklist) {
                    if (delta >= session.config.tier1Steps) {
                        triggerTier2Escalation(
                            macAddress = macAddress,
                            session = session,
                            contentText = session.customChecklist?.takeIf { it.isNotBlank() }
                                ?: getString(R.string.default_car_checklist),
                            logMessage = "Tier 2 urgent alert triggered for ${session.deviceName} ($macAddress) at delta=$delta steps",
                            allowLevel3FollowUp = true,
                            completedMacs = completedMacs,
                        )
                    }
                } else {
                    if (!session.tier1Shown && (delta >= session.config.tier1Steps)) {
                        NotificationHelper.showTier1SilentNotification(
                            context = this,
                            macAddress = macAddress,
                            deviceName = session.deviceName,
                        )
                        session.tier1Shown = true
                        session.tier1TriggeredAtSteps = totalSteps
                        DebugLog.log(
                            this,
                            TAG,
                            "Tier 1 silent alert triggered for ${session.deviceName} ($macAddress) at delta=$delta steps",
                        )
                    } else if (session.tier1Shown) {
                        if (session.isAcknowledged) {
                            val ackBase = session.acknowledgedAtSteps
                                ?: session.tier1TriggeredAtSteps
                                ?: totalSteps
                            val ackDelta = (totalSteps - ackBase).coerceAtLeast(0L)
                            if (ackDelta >= session.config.acknowledgedStepOffset) {
                                triggerTier2Escalation(
                                    macAddress = macAddress,
                                    session = session,
                                    contentText = getString(
                                        R.string.notif_tier2_body_walked_further,
                                        session.deviceName,
                                    ),
                                    logMessage = "Tier 2 urgent alert triggered for ${session.deviceName} ($macAddress) after acknowledgement at ackDelta=$ackDelta steps",
                                    allowLevel3FollowUp = true,
                                    completedMacs = completedMacs,
                                )
                            }
                        } else {
                            val tier1Base = session.tier1TriggeredAtSteps ?: totalSteps
                            val unackDelta = (totalSteps - tier1Base).coerceAtLeast(0L)
                            if (unackDelta >= session.config.unacknowledgedStepOffset) {
                                triggerTier2Escalation(
                                    macAddress = macAddress,
                                    session = session,
                                    contentText = getString(
                                        R.string.notif_tier2_body_unacknowledged,
                                        session.deviceName,
                                    ),
                                    logMessage = "Tier 2 urgent alert triggered for ${session.deviceName} ($macAddress) unacknowledged at unackDelta=$unackDelta steps",
                                    allowLevel3FollowUp = true,
                                    completedMacs = completedMacs,
                                )
                            }
                        }
                    }
                }
            } else if (!session.tier3Sent) {
                val alertLevel = DeviceAlertProfileStore.getLevel(this, macAddress)
                if (alertLevel < DeviceAlertProfileStore.LEVEL_STRICT) {
                    DebugLog.log(
                        this,
                        TAG,
                        "Alert level is $alertLevel (<3) for ${session.deviceName} ($macAddress); ending post-Tier-2 watch",
                    )
                    completedMacs.add(macAddress)
                } else {
                    session.tier3StepCount += filteredStepIncrement
                    if (session.tier3StepCount >= TIER_3_FINAL_SWEEP_STEPS) {
                        session.tier3Sent = true
                        DebugLog.log(
                            this,
                            TAG,
                            "Level 3 final check triggered for ${session.deviceName} ($macAddress) at +${session.tier3StepCount} post-Tier-2 steps",
                        )
                        NotificationHelper.showTier3FinalCheckNotification(
                            context = this,
                            macAddress = macAddress,
                            deviceName = session.deviceName,
                        )
                        completedMacs.add(macAddress)
                    }
                }
            }
        }

        if (completedMacs.isNotEmpty()) {
            completedMacs.forEach { sessions.remove(it) }
            syncMonitoringState()
            if (sessions.isEmpty()) {
                stopSelf()
            } else {
                updateForegroundNotification()
            }
        }
    }

    /**
     * Single unified Tier 2 escalation path. The first-line guard structurally guarantees
     * that Tier 2 fires at most ONCE per monitoring session, regardless of trigger source
     * (walking, IN_VEHICLE ENTER, saved CAR connect, or 60-min timeout).
     */
    private fun triggerTier2Escalation(
        macAddress: String,
        session: MonitoringSession,
        contentText: String,
        logMessage: String,
        allowLevel3FollowUp: Boolean,
        completedMacs: MutableList<String>,
    ) {
        if (session.tier2Sent) return

        NotificationHelper.showTier2UrgentNotification(
            this,
            macAddress,
            session.deviceName,
            contentText,
        )
        DebugLog.log(this, TAG, logMessage)
        session.tier2Sent = true
        session.tier3StepCount = 0

        val alertLevel = DeviceAlertProfileStore.getLevel(this, macAddress)
        if (allowLevel3FollowUp && (alertLevel >= DeviceAlertProfileStore.LEVEL_STRICT)) {
            DebugLog.log(
                this,
                TAG,
                "Level 3 active for ${session.deviceName} ($macAddress); continuing watch for +$TIER_3_FINAL_SWEEP_STEPS-step final check",
            )
        } else {
            completedMacs.add(macAddress)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No action required.
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacks(timeoutRunnable)
        if (isSensorRegistered) {
            sensorManager?.unregisterListener(this)
            isSensorRegistered = false
        }
        MonitoringStateHolder.clear()
        DebugLog.log(this, TAG, "StepMonitorService destroyed")
        super.onDestroy()
    }

    private fun ensureStepCounterRegistered(): Boolean {
        if (isSensorRegistered) return true

        val manager = sensorManager ?: (getSystemService(SENSOR_SERVICE) as? SensorManager)
            .also { sensorManager = it }
        val stepCounter = manager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return false

        val registered = manager.registerListener(
            this,
            stepCounter,
            SensorManager.SENSOR_DELAY_NORMAL,
        )
        isSensorRegistered = registered
        return registered
    }

    private fun updateForegroundNotification() {
        NotificationHelper.updateServiceNotification(this, sessions.size)
    }

    private fun scheduleTimeoutCheck() {
        handler.removeCallbacks(timeoutRunnable)
        handler.postDelayed(timeoutRunnable, TIMEOUT_CHECK_INTERVAL_MS)
    }

    private fun cleanupExpiredSessions() {
        val now = SystemClock.elapsedRealtime()
        val expiredMacs = sessions.entries
            .asSequence()
            .filter { (_, session) -> (now - session.startedAtElapsedMs) >= TIMEOUT_MS }
            .map { (mac, _) -> mac }
            .toList()

        if (expiredMacs.isNotEmpty()) {
            val expiredCompletedMacs = mutableListOf<String>()
            expiredMacs.forEach { mac ->
                val session = sessions[mac] ?: return@forEach
                if (!session.config.isSingleTierChecklist &&
                    session.tier1Shown &&
                    !session.isAcknowledged &&
                    !session.tier2Sent
                ) {
                    // Unanswered Tier 1: one final urgent reminder before the watch ends.
                    triggerTier2Escalation(
                        macAddress = mac,
                        session = session,
                        contentText = getString(
                            R.string.notif_tier2_body_timeout_final,
                            session.deviceName,
                        ),
                        logMessage = "Tier 2 urgent alert escalated on 60-min timeout for ${session.deviceName} ($mac)",
                        allowLevel3FollowUp = false,
                        completedMacs = expiredCompletedMacs,
                    )
                }
                sessions.remove(mac)
                DebugLog.log(this, TAG, "Monitoring session timed out for $mac")
            }
            expiredCompletedMacs.forEach { sessions.remove(it) }
            syncMonitoringState()
            if (sessions.isEmpty()) {
                stopSelf()
            } else {
                updateForegroundNotification()
            }
        }
    }

    private fun syncMonitoringState() {
        val snapshot = sessions.mapValues { (macAddress, session) ->
            ActiveSessionUi(
                macAddress = macAddress,
                deviceName = session.deviceName,
                startedAtElapsedMs = session.startedAtElapsedMs,
            )
        }.toMap()
        MonitoringStateHolder.updateSessions(snapshot)
    }

    companion object {
        private const val VEHICLE_SAFETY_VALVE_STEPS = 60L
        private const val TIER_3_FINAL_SWEEP_STEPS = 300

        const val ACTION_START_MONITORING = "com.example.bluetoothapp.ACTION_START_MONITORING"
        const val ACTION_ACKNOWLEDGE_WITH_ME = "com.example.bluetoothapp.ACTION_ACKNOWLEDGE_WITH_ME"
        const val ACTION_DEVICE_RECONNECTED = "com.example.bluetoothapp.ACTION_DEVICE_RECONNECTED"
        const val ACTION_CANCEL_DEVICE = "com.example.bluetoothapp.ACTION_CANCEL_DEVICE"
        const val ACTION_VEHICLE_ENTERED = "com.example.bluetoothapp.ACTION_VEHICLE_ENTERED"
        const val ACTION_CAR_CONNECTED = "com.example.bluetoothapp.ACTION_CAR_CONNECTED"

        const val EXTRA_MAC_ADDRESS = "extra_mac_address"
        const val EXTRA_DEVICE_NAME = "extra_device_name"
        const val EXTRA_DEVICE_TYPE = "extra_device_type"
        const val EXTRA_CUSTOM_CHECKLIST = "extra_custom_checklist"

        const val TIMEOUT_MS = 60 * 60 * 1000L
        private const val TIMEOUT_CHECK_INTERVAL_MS = 60_000L
        private const val TAG = "StepMonitorService"

        private fun normalizeMac(mac: String): String = mac.trim().uppercase(Locale.US)

        fun cancelDeviceWatch(context: Context, macAddress: String) {
            val normalizedMac = normalizeMac(macAddress)
            NotificationHelper.cancelDeviceNotifications(context, normalizedMac)
            val hasActiveSession = MonitoringStateHolder.activeSessions.value.keys.any {
                normalizeMac(it) == normalizedMac
            }
            if (!hasActiveSession) return

            val cancelIntent = Intent(context, StepMonitorService::class.java).apply {
                action = ACTION_CANCEL_DEVICE
                putExtra(EXTRA_MAC_ADDRESS, normalizedMac)
            }
            try {
                context.startService(cancelIntent)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to cancel active watch for $normalizedMac", e)
                MonitoringStateHolder.removeSession(normalizedMac)
            }
        }
    }
}
