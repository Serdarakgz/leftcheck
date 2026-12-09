package com.example.bluetoothapp

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class RadarStatus {
    IDLE,
    SEARCHING,
    LIVE_SIGNAL,
    CONNECTED_NO_RSSI,
    NO_SIGNAL,
    PERMISSION_REQUIRED,
    BLUETOOTH_DISABLED,
}

enum class ProximityZone {
    NONE,
    COLD,
    WARM,
    HOT,
    RIGHT_HERE,
}

enum class SignalTrend {
    NONE,
    GETTING_CLOSER,
    MOVING_AWAY,
    STEADY,
}

data class RadarReadingState(
    val status: RadarStatus = RadarStatus.IDLE,
    val proximityPercent: Int = 0,
    val peakPercent: Int = 0,
    val smoothedRssiDbm: Int? = null,
    val zone: ProximityZone = ProximityZone.NONE,
    val trend: SignalTrend = SignalTrend.NONE,
    val isTargetConnected: Boolean = false,
    val sourceLabel: String = "",
)

class SignalRadarEngine {

    private data class TimestampedPercentSample(
        val elapsedRealtimeMs: Long,
        val proximityPercent: Int,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(RadarReadingState())
    val state: StateFlow<RadarReadingState> = _state.asStateFlow()

    private var sessionJob: Job? = null
    private var gattPollJob: Job? = null
    private var gattFallbackJob: Job? = null

    private var engineAppContext: Context? = null
    private var engineAdapter: BluetoothAdapter? = null

    private var bluetoothGatt: BluetoothGatt? = null
    private var bluetoothLeScanner: BluetoothLeScanner? = null
    private var activeScanCallback: ScanCallback? = null

    private var targetMac: String = ""
    private var targetName: String = ""
    private var isTargetConnected: Boolean = false
    private var loggedFirstSample: Boolean = false

    private val rssiWindow = ArrayDeque<Int>(RSSI_WINDOW_SIZE)
    private val trendHistory = ArrayDeque<TimestampedPercentSample>()
    private var smoothedRssi: Float? = null
    private var currentZone: ProximityZone = ProximityZone.NONE
    private var trackingStartedElapsedMs: Long = 0L
    private var lastSampleElapsedMs: Long = 0L
    private var isBleScanRunning: Boolean = false

    fun startTracking(
        context: Context,
        macAddress: String,
        deviceName: String,
        isConnected: Boolean,
    ) {
        stop()

        val appContext = context.applicationContext
        val bluetoothManager =
            appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = bluetoothManager?.adapter

        targetMac = macAddress.trim().uppercase(Locale.US)
        targetName = deviceName.trim()
        isTargetConnected = isConnected
        loggedFirstSample = false
        engineAppContext = appContext
        engineAdapter = adapter

        if ((adapter == null) || !adapter.isEnabled) {
            DebugLog.log(appContext, TAG, "startTracking($targetName): Bluetooth disabled")
            _state.value = RadarReadingState(
                status = RadarStatus.BLUETOOTH_DISABLED,
                isTargetConnected = isConnected,
            )
            return
        }

        if (!isConnected) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (!hasBluetoothScanPermission(appContext)) {
                    DebugLog.log(
                        appContext,
                        TAG,
                        "startTracking($targetName): disconnected & BLUETOOTH_SCAN not granted",
                    )
                    _state.value = RadarReadingState(
                        status = RadarStatus.PERMISSION_REQUIRED,
                        isTargetConnected = false,
                    )
                    return
                }
            } else {
                // Strictly Zero-GPS on Android 11 and below: never request Location or start BLE scan.
                _state.value = RadarReadingState(
                    status = RadarStatus.NO_SIGNAL,
                    isTargetConnected = false,
                    sourceLabel = SOURCE_ANDROID_11_ZERO_GPS,
                )
                return
            }
        }

        trackingStartedElapsedMs = SystemClock.elapsedRealtime()
        lastSampleElapsedMs = 0L
        rssiWindow.clear()
        trendHistory.clear()
        smoothedRssi = null
        currentZone = ProximityZone.NONE
        isBleScanRunning = false

        _state.value = RadarReadingState(
            status = RadarStatus.SEARCHING,
            isTargetConnected = isConnected,
        )

        DebugLog.log(
            appContext,
            TAG,
            "startTracking($targetName, connected=$isConnected, hasScanPerm=${hasBluetoothScanPermission(appContext)})",
        )

        val currentSessionJob = scope.launch {
            if (isConnected) {
                // BLE-first: passive advertisement scan never touches the active audio link.
                // GATT (TRANSPORT_LE) is only opened as a conditional fallback.
                val scanStarted = tryStartBleScanFallback(appContext, adapter)
                if (scanStarted) {
                    scheduleGattFallback(appContext, adapter)
                } else {
                    DebugLog.log(
                        appContext,
                        TAG,
                        "BLE scan unavailable for $targetName -> starting GATT RSSI engine immediately",
                    )
                    startConnectedGattEngine(
                        appContext = appContext,
                        adapter = adapter,
                        normalizedMac = targetMac,
                    )
                }
            } else {
                tryStartBleScanFallback(appContext, adapter)
            }

            while (isActive) {
                delay(WATCHDOG_INTERVAL_MS)
                evaluateWatchdogTick(appContext)
            }
        }
        sessionJob = currentSessionJob
    }

    fun resetPeak() {
        val current = _state.value
        val resetValue = if (current.status == RadarStatus.LIVE_SIGNAL) {
            current.proximityPercent
        } else {
            0
        }
        _state.value = current.copy(peakPercent = resetValue)
    }

    /**
     * Live connection sync: updates the connected flag in place without wiping the peak
     * or restarting the BLE scan. Starts a fresh session only if none is running.
     */
    fun updateConnectionState(
        context: Context,
        isConnected: Boolean,
    ) {
        if (targetMac.isEmpty()) return
        if (isConnected == isTargetConnected) return

        val appContext = context.applicationContext
        if (sessionJob?.isActive != true) {
            DebugLog.log(
                appContext,
                TAG,
                "updateConnectionState($targetName, connected=$isConnected): no active session -> startTracking",
            )
            startTracking(appContext, targetMac, targetName, isConnected)
            return
        }

        isTargetConnected = isConnected
        _state.value = _state.value.copy(isTargetConnected = isConnected)
        DebugLog.log(
            appContext,
            TAG,
            "updateConnectionState($targetName): connected=$isConnected (peak preserved)",
        )

        val adapter = engineAdapter ?: return
        if (!isConnected) {
            gattFallbackJob?.cancel()
            gattFallbackJob = null
            closeActiveGatt()
            tryStartBleScanFallback(appContext, adapter)
        } else {
            val scanRunning = tryStartBleScanFallback(appContext, adapter)
            if (!scanRunning) {
                if (bluetoothGatt == null) {
                    startConnectedGattEngine(
                        appContext = appContext,
                        adapter = adapter,
                        normalizedMac = targetMac,
                    )
                }
            } else if (!hasFreshSample()) {
                scheduleGattFallback(appContext, adapter)
            }
        }
    }

    private fun hasFreshSample(): Boolean {
        return (lastSampleElapsedMs > 0L) &&
            ((SystemClock.elapsedRealtime() - lastSampleElapsedMs) <= STALE_SIGNAL_MS)
    }

    private fun scheduleGattFallback(
        appContext: Context,
        adapter: BluetoothAdapter,
    ) {
        gattFallbackJob?.cancel()
        if (bluetoothGatt != null) return
        gattFallbackJob = scope.launch {
            delay(GATT_FALLBACK_DELAY_MS)
            if ((sessionJob?.isActive == true) &&
                isTargetConnected &&
                !hasFreshSample() &&
                (bluetoothGatt == null)
            ) {
                DebugLog.log(
                    appContext,
                    TAG,
                    "No BLE advertisement from $targetName after ${GATT_FALLBACK_DELAY_MS}ms -> GATT RSSI fallback",
                )
                startConnectedGattEngine(
                    appContext = appContext,
                    adapter = adapter,
                    normalizedMac = targetMac,
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        gattPollJob?.cancel()
        gattPollJob = null

        gattFallbackJob?.cancel()
        gattFallbackJob = null

        sessionJob?.cancel()
        sessionJob = null

        val callback = activeScanCallback
        val scanner = bluetoothLeScanner
        activeScanCallback = null
        bluetoothLeScanner = null
        isBleScanRunning = false
        if ((scanner != null) && (callback != null)) {
            try {
                scanner.stopScan(callback)
            } catch (_: Exception) {
                // Safe cleanup if Bluetooth turned off or permission changed.
            }
        }

        val gatt = bluetoothGatt
        bluetoothGatt = null
        if (gatt != null) {
            try {
                gatt.disconnect()
            } catch (_: Exception) {
                // Ignore disconnect errors on teardown.
            }
            try {
                gatt.close()
            } catch (_: Exception) {
                // Ignore close errors on teardown.
            }
        }

        rssiWindow.clear()
        trendHistory.clear()
        smoothedRssi = null
        currentZone = ProximityZone.NONE
        lastSampleElapsedMs = 0L
        trackingStartedElapsedMs = 0L
        _state.value = RadarReadingState()
    }

    @SuppressLint("MissingPermission")
    private fun startConnectedGattEngine(
        appContext: Context,
        adapter: BluetoothAdapter,
        normalizedMac: String,
    ): Boolean {
        if (!hasBluetoothConnectPermission(appContext)) return false
        if (!BluetoothAdapter.checkBluetoothAddress(normalizedMac)) return false

        return try {
            val remoteDevice = adapter.getRemoteDevice(normalizedMac)

            val callback = object : BluetoothGattCallback() {
                override fun onConnectionStateChange(
                    gatt: BluetoothGatt,
                    status: Int,
                    newState: Int,
                ) {
                    scope.launch {
                        if (gatt !== bluetoothGatt) {
                            try {
                                gatt.close()
                            } catch (_: Exception) {
                            }
                            return@launch
                        }

                        if ((status == BluetoothGatt.GATT_SUCCESS) &&
                            (newState == BluetoothProfile.STATE_CONNECTED)
                        ) {
                            DebugLog.log(
                                appContext,
                                TAG,
                                "GATT connected ($targetName, TRANSPORT_LE) -> polling RSSI every ${GATT_RSSI_POLL_MS}ms",
                            )
                            startGattRssiPolling(appContext, gatt)
                        } else if ((status != BluetoothGatt.GATT_SUCCESS) ||
                            (newState == BluetoothProfile.STATE_DISCONNECTED)
                        ) {
                            DebugLog.log(
                                appContext,
                                TAG,
                                "GATT disconnected ($targetName, status=$status) -> falling back to BLE scan",
                            )
                            closeActiveGatt()
                            tryStartBleScanFallback(appContext, adapter)
                        }
                    }
                }

                override fun onReadRemoteRssi(
                    gatt: BluetoothGatt,
                    rssi: Int,
                    status: Int,
                ) {
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        scope.launch {
                            if (gatt === bluetoothGatt) {
                                onRawRssiSample(appContext = appContext, rssi = rssi, source = "GATT")
                            }
                        }
                    }
                }
            }

            bluetoothGatt = remoteDevice.connectGatt(
                appContext,
                false,
                callback,
                BluetoothDevice.TRANSPORT_LE,
            )
            bluetoothGatt != null
        } catch (e: SecurityException) {
            DebugLog.log(appContext, TAG, "GATT SecurityException: ${e.message}")
            false
        } catch (e: Exception) {
            DebugLog.log(appContext, TAG, "GATT Exception: ${e.message}")
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun startGattRssiPolling(
        appContext: Context,
        gatt: BluetoothGatt,
    ) {
        gattPollJob?.cancel()
        if (sessionJob?.isActive != true) return
        gattPollJob = scope.launch {
            while (isActive && (gatt === bluetoothGatt)) {
                if (!hasBluetoothConnectPermission(appContext)) break
                val requested = try {
                    gatt.readRemoteRssi()
                } catch (_: SecurityException) {
                    false
                } catch (_: Exception) {
                    false
                }
                if (!requested && (lastSampleElapsedMs == 0L)) {
                    DebugLog.log(appContext, TAG, "gatt.readRemoteRssi() returned false")
                    break
                }
                delay(GATT_RSSI_POLL_MS)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun closeActiveGatt() {
        gattPollJob?.cancel()
        gattPollJob = null
        val gatt = bluetoothGatt
        bluetoothGatt = null
        if (gatt != null) {
            try {
                gatt.disconnect()
            } catch (_: Exception) {
            }
            try {
                gatt.close()
            } catch (_: Exception) {
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun tryStartBleScanFallback(
        appContext: Context,
        adapter: BluetoothAdapter,
    ): Boolean {
        if (isBleScanRunning) return true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        if (!hasBluetoothScanPermission(appContext)) return false
        if (!adapter.isEnabled) return false

        val scanner = try {
            adapter.bluetoothLeScanner
        } catch (_: Exception) {
            null
        } ?: return false

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                handleIncomingScanResult(appContext, result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                for (item in results) {
                    handleIncomingScanResult(appContext, item)
                }
            }

            override fun onScanFailed(errorCode: Int) {
                scope.launch {
                    DebugLog.log(appContext, TAG, "BLE scan failed errorCode=$errorCode")
                    isBleScanRunning = false
                    if ((sessionJob?.isActive == true) && isTargetConnected && (bluetoothGatt == null)) {
                        gattFallbackJob?.cancel()
                        gattFallbackJob = null
                        DebugLog.log(appContext, TAG, "BLE scan failed while connected -> GATT RSSI engine now")
                        startConnectedGattEngine(
                            appContext = appContext,
                            adapter = adapter,
                            normalizedMac = targetMac,
                        )
                    }
                }
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
            .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
            .setNumOfMatches(ScanSettings.MATCH_NUM_MAX_ADVERTISEMENT)
            .setReportDelay(0L)
            .build()

        try {
            scanner.startScan(null, settings, callback)
            bluetoothLeScanner = scanner
            activeScanCallback = callback
            isBleScanRunning = true
            DebugLog.log(appContext, TAG, "BLE aggressive low-latency scan started for $targetName")
        } catch (e: SecurityException) {
            DebugLog.log(appContext, TAG, "BLE scan SecurityException: ${e.message}")
            isBleScanRunning = false
        } catch (e: Exception) {
            DebugLog.log(appContext, TAG, "BLE scan Exception: ${e.message}")
            isBleScanRunning = false
        }
        return isBleScanRunning
    }

    @SuppressLint("MissingPermission")
    private fun handleIncomingScanResult(
        appContext: Context,
        result: ScanResult,
    ) {
        val device = result.device ?: return
        val resultAddress = try {
            device.address?.trim()?.uppercase(Locale.US)
        } catch (_: Exception) {
            null
        }

        val addressMatches = !resultAddress.isNullOrEmpty() && (resultAddress == targetMac)

        val nameMatches = if (!addressMatches && (targetName.length >= 3)) {
            val scanRecordName = result.scanRecord?.deviceName?.trim()
            val safeDeviceName = if (hasBluetoothConnectPermission(appContext)) {
                try {
                    device.name?.trim()
                } catch (_: SecurityException) {
                    null
                } catch (_: Exception) {
                    null
                }
            } else {
                null
            }
            val candidateName = if (!scanRecordName.isNullOrEmpty()) {
                scanRecordName
            } else {
                safeDeviceName
            }
            if (candidateName.isNullOrEmpty()) {
                false
            } else if (candidateName.equals(targetName, ignoreCase = true)) {
                true
            } else if ((targetName.length >= 4) && (candidateName.length >= 4)) {
                candidateName.contains(targetName, ignoreCase = true) ||
                    targetName.contains(candidateName, ignoreCase = true)
            } else {
                false
            }
        } else {
            false
        }

        if (addressMatches || nameMatches) {
            val rssi = result.rssi
            scope.launch {
                if (sessionJob?.isActive == true) {
                    onRawRssiSample(appContext = appContext, rssi = rssi, source = "BLE")
                }
            }
        }
    }

    private fun onRawRssiSample(
        appContext: Context,
        rssi: Int,
        source: String,
    ) {
        if ((rssi > 0) || (rssi < -110)) return

        val nowElapsedMs = SystemClock.elapsedRealtime()
        lastSampleElapsedMs = nowElapsedMs

        if (source == "BLE") {
            // BLE advertisements are flowing: GATT fallback is not needed.
            gattFallbackJob?.cancel()
            gattFallbackJob = null
        }

        // 3-sample rolling median deque (computed immediately from sample 1+)
        if (rssiWindow.size >= RSSI_WINDOW_SIZE) {
            rssiWindow.removeFirst()
        }
        rssiWindow.addLast(rssi)

        val medianRssi: Float = when (rssiWindow.size) {
            1 -> rssiWindow.first().toFloat()
            2 -> (rssiWindow[0] + rssiWindow[1]) / 2f
            else -> {
                val a = rssiWindow[0]
                val b = rssiWindow[1]
                val c = rssiWindow[2]
                maxOf(minOf(a, b), minOf(maxOf(a, b), c)).toFloat()
            }
        }

        // Asymmetric EMA: fast rise (0.58f), damped fall (0.20f) to absorb transient body/multipath fades
        val prevSmoothed = smoothedRssi
        val nextSmoothed = if (prevSmoothed == null) {
            medianRssi
        } else {
            val alpha = if (medianRssi > prevSmoothed) EMA_ALPHA_RISE else EMA_ALPHA_FALL
            (alpha * medianRssi) + ((1f - alpha) * prevSmoothed)
        }
        smoothedRssi = nextSmoothed

        val smoothedDbm = nextSmoothed.roundToInt()
        val rawPercent = ((nextSmoothed - MIN_RSSI_DBM) / (MAX_RSSI_DBM - MIN_RSSI_DBM)) * 100f
        val clampedPercent = rawPercent.roundToInt().coerceIn(0, 100)

        currentZone = resolveZoneWithHysteresis(
            previousZone = currentZone,
            percent = clampedPercent,
        )
        val resolvedTrend = updateAndEvaluateTrend(
            nowElapsedMs = nowElapsedMs,
            percent = clampedPercent,
        )
        val updatedPeak = maxOf(_state.value.peakPercent, clampedPercent)

        if (!loggedFirstSample) {
            loggedFirstSample = true
            DebugLog.log(
                appContext,
                TAG,
                "First LIVE_SIGNAL sample for $targetName via $source: rssi=$rssi dBm -> $clampedPercent% ($currentZone)",
            )
        }

        _state.value = RadarReadingState(
            status = RadarStatus.LIVE_SIGNAL,
            proximityPercent = clampedPercent,
            peakPercent = updatedPeak,
            smoothedRssiDbm = smoothedDbm,
            zone = currentZone,
            trend = resolvedTrend,
            isTargetConnected = isTargetConnected,
            sourceLabel = source,
        )
    }

    private fun resolveZoneWithHysteresis(
        previousZone: ProximityZone,
        percent: Int,
    ): ProximityZone {
        return when (previousZone) {
            ProximityZone.RIGHT_HERE -> when {
                percent >= DOWN_FROM_RIGHT_HERE_MIN -> ProximityZone.RIGHT_HERE
                percent >= DOWN_FROM_HOT_MIN -> ProximityZone.HOT
                percent >= DOWN_FROM_WARM_MIN -> ProximityZone.WARM
                else -> ProximityZone.COLD
            }

            ProximityZone.HOT -> when {
                percent >= UP_TO_RIGHT_HERE_MIN -> ProximityZone.RIGHT_HERE
                percent >= DOWN_FROM_HOT_MIN -> ProximityZone.HOT
                percent >= DOWN_FROM_WARM_MIN -> ProximityZone.WARM
                else -> ProximityZone.COLD
            }

            ProximityZone.WARM -> when {
                percent >= UP_TO_RIGHT_HERE_MIN -> ProximityZone.RIGHT_HERE
                percent >= UP_TO_HOT_MIN -> ProximityZone.HOT
                percent >= DOWN_FROM_WARM_MIN -> ProximityZone.WARM
                else -> ProximityZone.COLD
            }

            ProximityZone.COLD, ProximityZone.NONE -> when {
                percent >= UP_TO_RIGHT_HERE_MIN -> ProximityZone.RIGHT_HERE
                percent >= UP_TO_HOT_MIN -> ProximityZone.HOT
                percent >= UP_TO_WARM_MIN -> ProximityZone.WARM
                else -> ProximityZone.COLD
            }
        }
    }

    private fun updateAndEvaluateTrend(
        nowElapsedMs: Long,
        percent: Int,
    ): SignalTrend {
        trendHistory.addLast(
            TimestampedPercentSample(
                elapsedRealtimeMs = nowElapsedMs,
                proximityPercent = percent,
            ),
        )
        val pruneCutoffMs = nowElapsedMs - TREND_HISTORY_SPAN_MS
        while (trendHistory.isNotEmpty() && (trendHistory.first().elapsedRealtimeMs < pruneCutoffMs)) {
            trendHistory.removeFirst()
        }

        val recentStartMs = nowElapsedMs - TREND_RECENT_WINDOW_MS
        val priorStartMs = nowElapsedMs - TREND_PRIOR_WINDOW_START_MS

        var recentSum = 0f
        var recentCount = 0
        var priorSum = 0f
        var priorCount = 0

        for (sample in trendHistory) {
            when {
                sample.elapsedRealtimeMs >= recentStartMs -> {
                    recentSum += sample.proximityPercent
                    recentCount++
                }
                sample.elapsedRealtimeMs >= priorStartMs -> {
                    priorSum += sample.proximityPercent
                    priorCount++
                }
            }
        }

        if ((recentCount == 0) || (priorCount == 0)) {
            return SignalTrend.STEADY
        }

        val recentAvg = recentSum / recentCount.toFloat()
        val priorAvg = priorSum / priorCount.toFloat()
        val diff = recentAvg - priorAvg

        return when {
            diff >= TREND_DIFF_THRESHOLD -> SignalTrend.GETTING_CLOSER
            diff <= -TREND_DIFF_THRESHOLD -> SignalTrend.MOVING_AWAY
            else -> SignalTrend.STEADY
        }
    }

    private fun evaluateWatchdogTick(appContext: Context) {
        val bluetoothManager =
            appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        if (bluetoothManager?.adapter?.isEnabled != true) {
            currentZone = ProximityZone.NONE
            trendHistory.clear()
            _state.value = _state.value.copy(
                status = RadarStatus.BLUETOOTH_DISABLED,
                proximityPercent = 0,
                smoothedRssiDbm = null,
                zone = ProximityZone.NONE,
                trend = SignalTrend.NONE,
            )
            return
        }

        val now = SystemClock.elapsedRealtime()
        val current = _state.value

        if (lastSampleElapsedMs > 0L) {
            val silenceMs = now - lastSampleElapsedMs
            when {
                silenceMs >= NO_SIGNAL_TIMEOUT_MS -> {
                    val terminalStatus = if (isTargetConnected) {
                        RadarStatus.CONNECTED_NO_RSSI
                    } else {
                        RadarStatus.NO_SIGNAL
                    }
                    if (current.status != terminalStatus) {
                        DebugLog.log(
                            appContext,
                            TAG,
                            "Watchdog timeout ($targetName): transitioning to $terminalStatus after ${silenceMs}ms silence",
                        )
                    }
                    currentZone = ProximityZone.NONE
                    trendHistory.clear()
                    _state.value = current.copy(
                        status = terminalStatus,
                        proximityPercent = 0,
                        smoothedRssiDbm = null,
                        zone = ProximityZone.NONE,
                        trend = SignalTrend.NONE,
                    )
                }

                silenceMs > STALE_SIGNAL_MS -> {
                    currentZone = ProximityZone.NONE
                    trendHistory.clear()
                    _state.value = current.copy(
                        status = RadarStatus.SEARCHING,
                        proximityPercent = 0,
                        smoothedRssiDbm = null,
                        zone = ProximityZone.NONE,
                        trend = SignalTrend.NONE,
                    )
                }
            }
        } else {
            val elapsedMs = now - trackingStartedElapsedMs
            if (isTargetConnected && !isBleScanRunning && (elapsedMs >= CONNECTED_NO_SCAN_TIMEOUT_MS)) {
                if (current.status != RadarStatus.CONNECTED_NO_RSSI) {
                    DebugLog.log(
                        appContext,
                        TAG,
                        "Watchdog ($targetName): GATT yielded no RSSI & BLE scan not running -> CONNECTED_NO_RSSI",
                    )
                }
                currentZone = ProximityZone.NONE
                _state.value = current.copy(
                    status = RadarStatus.CONNECTED_NO_RSSI,
                    proximityPercent = 0,
                    zone = ProximityZone.NONE,
                    trend = SignalTrend.NONE,
                )
            } else if (elapsedMs >= NO_SIGNAL_TIMEOUT_MS) {
                val terminalStatus = if (isTargetConnected) {
                    RadarStatus.CONNECTED_NO_RSSI
                } else {
                    RadarStatus.NO_SIGNAL
                }
                if (current.status != terminalStatus) {
                    DebugLog.log(
                        appContext,
                        TAG,
                        "Watchdog ($targetName): no samples after ${elapsedMs}ms -> $terminalStatus",
                    )
                }
                currentZone = ProximityZone.NONE
                _state.value = current.copy(
                    status = terminalStatus,
                    proximityPercent = 0,
                    zone = ProximityZone.NONE,
                    trend = SignalTrend.NONE,
                )
            }
        }
    }

    companion object {
        private const val TAG = "SignalRadar"
        const val SOURCE_ANDROID_11_ZERO_GPS = "ANDROID_11_ZERO_GPS"

        // 3-sample median + asymmetric EMA
        private const val RSSI_WINDOW_SIZE = 3
        private const val EMA_ALPHA_RISE = 0.58f
        private const val EMA_ALPHA_FALL = 0.20f
        private const val MIN_RSSI_DBM = -94f
        private const val MAX_RSSI_DBM = -44f

        // Upward zone thresholds (1..35 COLD, 36..70 WARM, 71..89 HOT, 90..100 RIGHT_HERE)
        private const val UP_TO_WARM_MIN = 36
        private const val UP_TO_HOT_MIN = 71
        private const val UP_TO_RIGHT_HERE_MIN = 90

        // Downward hysteresis thresholds (7-point margin before dropping a zone)
        private const val DOWN_FROM_RIGHT_HERE_MIN = 83
        private const val DOWN_FROM_HOT_MIN = 64
        private const val DOWN_FROM_WARM_MIN = 29

        // Direction trend windows
        private const val TREND_HISTORY_SPAN_MS = 2_400L
        private const val TREND_RECENT_WINDOW_MS = 1_000L
        private const val TREND_PRIOR_WINDOW_START_MS = 2_200L
        private const val TREND_DIFF_THRESHOLD = 4.5f

        // Low-latency GATT polling & watchdog timings
        private const val GATT_RSSI_POLL_MS = 180L
        // BLE-first: open GATT only if no BLE advertisement arrives within this window
        private const val GATT_FALLBACK_DELAY_MS = 3_500L
        private const val WATCHDOG_INTERVAL_MS = 500L
        private const val STALE_SIGNAL_MS = 4_000L
        private const val CONNECTED_NO_SCAN_TIMEOUT_MS = 6_000L
        private const val NO_SIGNAL_TIMEOUT_MS = 12_000L

        fun hasBluetoothConnectPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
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
        }

        fun hasBluetoothScanPermission(context: Context): Boolean {
            return (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) &&
                (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.BLUETOOTH_SCAN,
                ) == PackageManager.PERMISSION_GRANTED)
        }
    }
}
