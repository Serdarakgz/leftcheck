package com.example.bluetoothapp

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioRouting
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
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
import kotlinx.coroutines.withContext

class RadarAudioEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val playerLock = Any()
    private val sessionCounter = AtomicLong(0L)

    private val _isPinging = MutableStateFlow(false)
    val isPinging: StateFlow<Boolean> = _isPinging.asStateFlow()

    @Volatile
    private var appContextRef: Context? = null

    private var pingJob: Job? = null
    private var activePlayer: MediaPlayer? = null
    private var activeAudioManager: AudioManager? = null
    private var activeFocusRequestOreo: AudioFocusRequest? = null
    private var activeLegacyFocusListener: AudioManager.OnAudioFocusChangeListener? = null
    private var activeAudioDeviceCallback: AudioDeviceCallback? = null
    private var activeRoutingListener: AudioRouting.OnRoutingChangedListener? = null

    fun startRinging(
        context: Context,
        targetMacAddress: String,
        onAutoStop: () -> Unit = {},
    ) {
        val appContext = context.applicationContext
        appContextRef = appContext

        // Cleanly stop & release any previous playback before starting a fresh session.
        stopInternal(reason = "restart", logIfWasActive = true)

        val preflightAudioManager =
            appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (!isTargetBluetoothAudioOutputActive(appContext, targetMacAddress)) {
            DebugLog.log(
                appContext,
                TAG,
                "AudioPing aborted: target=$targetMacAddress is not an active Bluetooth audio output " +
                    "outputs=${describeOutputDevices(preflightAudioManager)}",
            )
            _isPinging.value = false
            onAutoStop()
            return
        }

        val sessionId = sessionCounter.incrementAndGet()
        _isPinging.value = true

        pingJob = scope.launch {
            var localPlayer: MediaPlayer? = null
            var localAudioManager: AudioManager? = null
            var localFocusRequestOreo: AudioFocusRequest? = null
            var localLegacyListener: AudioManager.OnAudioFocusChangeListener? = null
            var localDeviceCallback: AudioDeviceCallback? = null
            var localRoutingListener: AudioRouting.OnRoutingChangedListener? = null

            fun abortForRouteLoss(reason: String) {
                if (sessionCounter.get() != sessionId) return
                DebugLog.log(
                    appContext,
                    TAG,
                    "AudioPing auto-aborted ($reason) for target=$targetMacAddress",
                )
                stopInternal(reason = reason, logIfWasActive = true)
                scope.launch(Dispatchers.Main) {
                    onAutoStop()
                }
            }

            try {
                val wavFile = withContext(Dispatchers.IO) {
                    ensureFinderWavFile(appContext)
                }

                if (!isActive || (sessionCounter.get() != sessionId)) {
                    return@launch
                }

                val audioManager =
                    appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                localAudioManager = audioManager

                // Re-verify target Bluetooth audio output right before starting playback.
                if (!isTargetBluetoothAudioOutputActive(appContext, targetMacAddress)) {
                    abortForRouteLoss("target_audio_route_unavailable_before_start")
                    return@launch
                }

                val mediaAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()

                val focusResult = if (audioManager != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val req = AudioFocusRequest.Builder(
                            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
                        )
                            .setAudioAttributes(mediaAttrs)
                            .setOnAudioFocusChangeListener { }
                            .build()
                        localFocusRequestOreo = req
                        audioManager.requestAudioFocus(req)
                    } else {
                        val listener = AudioManager.OnAudioFocusChangeListener { }
                        localLegacyListener = listener
                        @Suppress("DEPRECATION")
                        audioManager.requestAudioFocus(
                            listener,
                            AudioManager.STREAM_MUSIC,
                            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
                        )
                    }
                } else {
                    AudioManager.AUDIOFOCUS_REQUEST_FAILED
                }

                var initialSnapshotSeen = false
                val deviceCallback = object : AudioDeviceCallback() {
                    override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                        if (sessionCounter.get() != sessionId) return
                        if (!initialSnapshotSeen) {
                            initialSnapshotSeen = true
                            if (!isTargetBluetoothAudioOutputActive(appContext, targetMacAddress)) {
                                abortForRouteLoss("target_bt_output_missing_on_callback_init")
                            }
                            return
                        }
                        if (!isTargetBluetoothAudioOutputActive(appContext, targetMacAddress)) {
                            abortForRouteLoss("target_bt_output_lost_on_route_change")
                            return
                        }
                        val currentRouted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            synchronized(playerLock) {
                                try {
                                    activePlayer?.routedDevice
                                } catch (_: Exception) {
                                    null
                                }
                            }
                        } else {
                            null
                        }
                        if (isUnsafeRoutedDevice(currentRouted, targetMacAddress)) {
                            abortForRouteLoss(
                                "audio_routed_away_type_${currentRouted?.type}",
                            )
                        }
                    }

                    override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                        if (sessionCounter.get() != sessionId) return
                        val targetRemoved = removedDevices.any { info ->
                            isBluetoothAudioOutputType(info.type) &&
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                    info.address.isBlank() ||
                                        info.address.equals(targetMacAddress, ignoreCase = true)
                                } else {
                                    true
                                }
                        }
                        if (targetRemoved ||
                            !isTargetBluetoothAudioOutputActive(appContext, targetMacAddress)
                        ) {
                            abortForRouteLoss("target_bt_audio_disconnected")
                        }
                    }
                }
                localDeviceCallback = deviceCallback
                try {
                    audioManager?.registerAudioDeviceCallback(deviceCallback, mainHandler)
                } catch (_: Exception) {
                }

                // Do NOT call setPreferredDevice — let Android's native media router route
                // USAGE_MEDIA directly to the active Bluetooth earbuds just like Spotify/YouTube,
                // while AudioDeviceCallback + OnRoutingChangedListener enforce strict target-only output.
                val player = MediaPlayer()
                localPlayer = player
                player.setAudioAttributes(mediaAttrs)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val routingListener = AudioRouting.OnRoutingChangedListener { routing ->
                        if (sessionCounter.get() != sessionId) return@OnRoutingChangedListener
                        val routed = try {
                            routing?.routedDevice
                        } catch (_: Exception) {
                            null
                        }
                        if (isUnsafeRoutedDevice(routed, targetMacAddress)) {
                            abortForRouteLoss("routed_to_non_target_type_${routed?.type}")
                        }
                    }
                    localRoutingListener = routingListener
                    try {
                        player.addOnRoutingChangedListener(routingListener, mainHandler)
                    } catch (_: Exception) {
                    }
                }

                player.setOnErrorListener { _, what, extra ->
                    DebugLog.log(
                        appContext,
                        TAG,
                        "MediaPlayer error: what=$what extra=$extra (sessionId=$sessionId)",
                    )
                    if (sessionCounter.get() == sessionId) {
                        stopRinging()
                        scope.launch(Dispatchers.Main) {
                            onAutoStop()
                        }
                    }
                    true
                }
                player.isLooping = true
                player.setDataSource(wavFile.absolutePath)
                player.prepare()
                player.setVolume(INITIAL_VOLUME, INITIAL_VOLUME)

                synchronized(playerLock) {
                    if (!isActive || (sessionCounter.get() != sessionId)) {
                        unregisterAudioDeviceCallbackSafely(localAudioManager, localDeviceCallback)
                        removeRoutingListenerSafely(player, localRoutingListener)
                        releasePlayerSafely(player)
                        abandonFocusSafely(
                            audioManager = localAudioManager,
                            focusRequestOreo = localFocusRequestOreo,
                            legacyListener = localLegacyListener,
                        )
                        return@launch
                    }
                    activePlayer = player
                    activeAudioManager = localAudioManager
                    activeFocusRequestOreo = localFocusRequestOreo
                    activeLegacyFocusListener = localLegacyListener
                    activeAudioDeviceCallback = localDeviceCallback
                    activeRoutingListener = localRoutingListener
                }

                if (!isTargetBluetoothAudioOutputActive(appContext, targetMacAddress)) {
                    abortForRouteLoss("target_bt_output_lost_before_play")
                    return@launch
                }

                player.start()

                val initialRouted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    try {
                        player.routedDevice
                    } catch (_: Exception) {
                        null
                    }
                } else {
                    null
                }
                if (isUnsafeRoutedDevice(initialRouted, targetMacAddress)) {
                    abortForRouteLoss("initial_route_non_target_type_${initialRouted?.type}")
                    return@launch
                }

                val musicVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: -1
                val musicMax = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: -1
                DebugLog.log(
                    appContext,
                    TAG,
                    "AudioPing started for target=$targetMacAddress: wavBytes=${wavFile.length()} " +
                        "isPlaying=${player.isPlaying} focus=$focusResult " +
                        "streamMusic=$musicVol/$musicMax outputs=${describeOutputDevices(audioManager)}",
                )

                val startedElapsedMs = SystemClock.elapsedRealtime()

                // Smoothly ramp volume from 0.25f to 1.0f over 2.5 seconds (steps every 100 ms).
                for (step in 1..RAMP_STEPS) {
                    delay(RAMP_STEP_MS)
                    if (!isActive || (sessionCounter.get() != sessionId)) {
                        return@launch
                    }
                    if (!isTargetBluetoothAudioOutputActive(appContext, targetMacAddress)) {
                        abortForRouteLoss("target_bt_output_lost_during_ramp")
                        return@launch
                    }
                    val fraction = step.toFloat() / RAMP_STEPS.toFloat()
                    val volume = (INITIAL_VOLUME + ((TARGET_VOLUME - INITIAL_VOLUME) * fraction))
                        .coerceIn(INITIAL_VOLUME, TARGET_VOLUME)
                    synchronized(playerLock) {
                        if (activePlayer === player) {
                            try {
                                player.setVolume(volume, volume)
                            } catch (_: Exception) {
                            }
                        }
                    }
                }

                // Continue looping at full volume until 45 seconds total elapsed, then auto-stop.
                val elapsedAfterRampMs = SystemClock.elapsedRealtime() - startedElapsedMs
                val remainingMs = (AUTO_STOP_DURATION_MS - elapsedAfterRampMs).coerceAtLeast(0L)
                delay(remainingMs)

                if (isActive && (sessionCounter.get() == sessionId)) {
                    DebugLog.log(
                        appContext,
                        TAG,
                        "AudioPing reached 45s auto-stop (sessionId=$sessionId)",
                    )
                    stopInternal(reason = "auto_stop_45s", logIfWasActive = true)
                    withContext(Dispatchers.Main) {
                        onAutoStop()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DebugLog.log(
                    appContext,
                    TAG,
                    "AudioPing exception: ${e.javaClass.simpleName}: ${e.message}",
                )
                var shouldReleaseLocal = false
                synchronized(playerLock) {
                    if ((activePlayer == null) &&
                        ((localPlayer != null) || (localDeviceCallback != null))
                    ) {
                        shouldReleaseLocal = true
                    }
                }
                if (shouldReleaseLocal) {
                    unregisterAudioDeviceCallbackSafely(localAudioManager, localDeviceCallback)
                    removeRoutingListenerSafely(localPlayer, localRoutingListener)
                    releasePlayerSafely(localPlayer)
                    abandonFocusSafely(
                        audioManager = localAudioManager,
                        focusRequestOreo = localFocusRequestOreo,
                        legacyListener = localLegacyListener,
                    )
                }
                if (sessionCounter.get() == sessionId) {
                    stopInternal(reason = "error_cleanup", logIfWasActive = false)
                    withContext(Dispatchers.Main) {
                        onAutoStop()
                    }
                }
            }
        }
    }

    fun stopRinging() {
        stopInternal(reason = "user_or_lifecycle_stop", logIfWasActive = true)
    }

    fun releaseAll() {
        stopInternal(reason = "release_all", logIfWasActive = true)
    }

    fun getMediaVolumePercent(context: Context): Int {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return 0
        val max = try {
            audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        } catch (_: Exception) {
            0
        }
        if (max <= 0) return 0
        val current = try {
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        } catch (_: Exception) {
            0
        }
        return ((current * 100) / max).coerceIn(0, 100)
    }

    fun isMediaVolumeLow(context: Context): Boolean {
        return getMediaVolumePercent(context) < LOW_VOLUME_THRESHOLD_PERCENT
    }

    private fun stopInternal(
        reason: String,
        logIfWasActive: Boolean,
    ) {
        sessionCounter.incrementAndGet()
        val wasPinging = _isPinging.value
        _isPinging.value = false

        val jobToCancel = pingJob
        pingJob = null
        try {
            jobToCancel?.cancel()
        } catch (_: Exception) {
        }

        val playerToRelease: MediaPlayer?
        val audioManagerToRelease: AudioManager?
        val focusOreoToRelease: AudioFocusRequest?
        val legacyFocusToRelease: AudioManager.OnAudioFocusChangeListener?
        val deviceCallbackToUnregister: AudioDeviceCallback?
        val routingListenerToRemove: AudioRouting.OnRoutingChangedListener?

        synchronized(playerLock) {
            playerToRelease = activePlayer
            audioManagerToRelease = activeAudioManager
            focusOreoToRelease = activeFocusRequestOreo
            legacyFocusToRelease = activeLegacyFocusListener
            deviceCallbackToUnregister = activeAudioDeviceCallback
            routingListenerToRemove = activeRoutingListener

            activePlayer = null
            activeAudioManager = null
            activeFocusRequestOreo = null
            activeLegacyFocusListener = null
            activeAudioDeviceCallback = null
            activeRoutingListener = null
        }

        val wasPlayingBeforeStop = try {
            playerToRelease?.isPlaying == true
        } catch (_: Exception) {
            false
        }

        unregisterAudioDeviceCallbackSafely(audioManagerToRelease, deviceCallbackToUnregister)
        removeRoutingListenerSafely(playerToRelease, routingListenerToRemove)
        releasePlayerSafely(playerToRelease)
        abandonFocusSafely(
            audioManager = audioManagerToRelease,
            focusRequestOreo = focusOreoToRelease,
            legacyListener = legacyFocusToRelease,
        )

        val ctx = appContextRef
        if (logIfWasActive && (wasPinging || (playerToRelease != null)) && (ctx != null)) {
            val am = audioManagerToRelease
                ?: (ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)
            val musicVol = am?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: -1
            val musicMax = am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: -1
            DebugLog.log(
                ctx,
                TAG,
                "AudioPing stopped ($reason): wasPlaying=$wasPlayingBeforeStop " +
                    "streamMusic=$musicVol/$musicMax outputs=${describeOutputDevices(am)}",
            )
        }
    }

    companion object {
        private const val TAG = "RadarAudio"
        private const val WAV_FILE_NAME = "leftcheck_finder_ping_v1.wav"

        private const val SAMPLE_RATE = 44_100
        private const val TOTAL_SAMPLES = SAMPLE_RATE // 1.0 second @ 44.1 kHz
        private const val NUM_CHANNELS = 1
        private const val BITS_PER_SAMPLE = 16
        private const val BYTES_PER_SAMPLE = BITS_PER_SAMPLE / 8
        private const val PCM_DATA_BYTES = TOTAL_SAMPLES * NUM_CHANNELS * BYTES_PER_SAMPLE
        private const val WAV_HEADER_BYTES = 44
        private const val EXPECTED_WAV_BYTES = (WAV_HEADER_BYTES + PCM_DATA_BYTES).toLong()

        // 1.0s loopable dual-tone harmonic chirp timing
        private const val CHIRP_1_START_MS = 0
        private const val CHIRP_1_END_MS = 180
        private const val CHIRP_2_START_MS = 260
        private const val CHIRP_2_END_MS = 440
        private const val ENVELOPE_FADE_MS = 6

        private const val CHIRP_1_PRIMARY_HZ = 2400.0
        private const val CHIRP_1_HARMONIC_HZ = 4800.0
        private const val CHIRP_2_PRIMARY_HZ = 3200.0
        private const val CHIRP_2_HARMONIC_HZ = 6400.0
        private const val PRIMARY_WEIGHT = 0.72
        private const val HARMONIC_WEIGHT = 0.22
        private const val PEAK_NORMALIZATION_RATIO = 0.95

        // Playback safety ramp & auto-stop
        private const val INITIAL_VOLUME = 0.25f
        private const val TARGET_VOLUME = 1.0f
        private const val RAMP_STEP_MS = 100L
        private const val RAMP_STEPS = 25 // 2.5 seconds total
        private const val AUTO_STOP_DURATION_MS = 45_000L

        private const val LOW_VOLUME_THRESHOLD_PERCENT = 30
        private val wavGenerationLock = Any()

        fun ensureFinderWavFile(context: Context): File {
            synchronized(wavGenerationLock) {
                val targetFile = File(context.cacheDir, WAV_FILE_NAME)
                if (targetFile.exists() && (targetFile.length() >= EXPECTED_WAV_BYTES)) {
                    return targetFile
                }

                val wavBytes = buildFinderWavBytes()
                val tempFile = File(context.cacheDir, "$WAV_FILE_NAME.tmp")
                try {
                    FileOutputStream(tempFile).use { fos ->
                        fos.write(wavBytes)
                        fos.fd.sync()
                    }
                    if (targetFile.exists()) {
                        targetFile.delete()
                    }
                    if (!tempFile.renameTo(targetFile)) {
                        FileOutputStream(targetFile).use { fos ->
                            fos.write(wavBytes)
                            fos.fd.sync()
                        }
                        tempFile.delete()
                    }
                } catch (_: Exception) {
                    FileOutputStream(targetFile).use { fos ->
                        fos.write(wavBytes)
                    }
                    try {
                        tempFile.delete()
                    } catch (_: Exception) {
                    }
                }
                return targetFile
            }
        }

        private fun buildFinderWavBytes(): ByteArray {
            val rawSamples = DoubleArray(TOTAL_SAMPLES)
            val fadeSamples = ((SAMPLE_RATE * ENVELOPE_FADE_MS) / 1000).coerceAtLeast(1)

            writeHarmonicSegment(
                dest = rawSamples,
                startSample = (SAMPLE_RATE * CHIRP_1_START_MS) / 1000,
                endSampleExclusive = (SAMPLE_RATE * CHIRP_1_END_MS) / 1000,
                primaryHz = CHIRP_1_PRIMARY_HZ,
                harmonicHz = CHIRP_1_HARMONIC_HZ,
                fadeSamples = fadeSamples,
            )

            writeHarmonicSegment(
                dest = rawSamples,
                startSample = (SAMPLE_RATE * CHIRP_2_START_MS) / 1000,
                endSampleExclusive = (SAMPLE_RATE * CHIRP_2_END_MS) / 1000,
                primaryHz = CHIRP_2_PRIMARY_HZ,
                harmonicHz = CHIRP_2_HARMONIC_HZ,
                fadeSamples = fadeSamples,
            )

            var peakAbs = 0.0
            for (value in rawSamples) {
                val absVal = abs(value)
                if (absVal > peakAbs) {
                    peakAbs = absVal
                }
            }

            val scale = if (peakAbs > 0.0) {
                (PEAK_NORMALIZATION_RATIO * Short.MAX_VALUE.toDouble()) / peakAbs
            } else {
                0.0
            }

            val buffer = ByteBuffer
                .allocate(WAV_HEADER_BYTES + PCM_DATA_BYTES)
                .order(ByteOrder.LITTLE_ENDIAN)

            // 44-byte Little-Endian RIFF/WAVE PCM header
            buffer.put('R'.code.toByte())
            buffer.put('I'.code.toByte())
            buffer.put('F'.code.toByte())
            buffer.put('F'.code.toByte())
            buffer.putInt(36 + PCM_DATA_BYTES)
            buffer.put('W'.code.toByte())
            buffer.put('A'.code.toByte())
            buffer.put('V'.code.toByte())
            buffer.put('E'.code.toByte())

            buffer.put('f'.code.toByte())
            buffer.put('m'.code.toByte())
            buffer.put('t'.code.toByte())
            buffer.put(' '.code.toByte())
            buffer.putInt(16) // PCM fmt subchunk size
            buffer.putShort(1.toShort()) // AudioFormat = 1 (Linear PCM)
            buffer.putShort(NUM_CHANNELS.toShort())
            buffer.putInt(SAMPLE_RATE)
            buffer.putInt(SAMPLE_RATE * NUM_CHANNELS * BYTES_PER_SAMPLE) // ByteRate
            buffer.putShort((NUM_CHANNELS * BYTES_PER_SAMPLE).toShort()) // BlockAlign
            buffer.putShort(BITS_PER_SAMPLE.toShort())

            buffer.put('d'.code.toByte())
            buffer.put('a'.code.toByte())
            buffer.put('t'.code.toByte())
            buffer.put('a'.code.toByte())
            buffer.putInt(PCM_DATA_BYTES)

            for (i in 0 until TOTAL_SAMPLES) {
                val pcmSample = (rawSamples[i] * scale)
                    .roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
                buffer.putShort(pcmSample)
            }

            return buffer.array()
        }

        private fun writeHarmonicSegment(
            dest: DoubleArray,
            startSample: Int,
            endSampleExclusive: Int,
            primaryHz: Double,
            harmonicHz: Double,
            fadeSamples: Int,
        ) {
            val clampedStart = startSample.coerceIn(0, dest.size)
            val clampedEnd = endSampleExclusive.coerceIn(clampedStart, dest.size)
            val segmentLength = clampedEnd - clampedStart
            if (segmentLength <= 0) return

            val primaryStep = (2.0 * PI * primaryHz) / SAMPLE_RATE.toDouble()
            val harmonicStep = (2.0 * PI * harmonicHz) / SAMPLE_RATE.toDouble()

            for (localIndex in 0 until segmentLength) {
                val envelope = when {
                    localIndex < fadeSamples ->
                        localIndex.toDouble() / fadeSamples.toDouble()
                    localIndex >= (segmentLength - fadeSamples) ->
                        (segmentLength - 1 - localIndex).coerceAtLeast(0).toDouble() /
                            fadeSamples.toDouble()
                    else -> 1.0
                }
                val waveform = (PRIMARY_WEIGHT * sin(localIndex * primaryStep)) +
                    (HARMONIC_WEIGHT * sin(localIndex * harmonicStep))
                dest[clampedStart + localIndex] = waveform * envelope
            }
        }

        fun isBluetoothAudioOutputType(type: Int): Boolean {
            if ((type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) ||
                (type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
            ) {
                return true
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if ((type == AudioDeviceInfo.TYPE_BLE_HEADSET) ||
                    (type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
                ) {
                    return true
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (type == AudioDeviceInfo.TYPE_BLE_BROADCAST) {
                    return true
                }
            }
            return false
        }

        fun isTargetBluetoothAudioOutputActive(
            context: Context,
            targetMacAddress: String,
        ): Boolean {
            if (targetMacAddress.isBlank()) return false
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return false
            return try {
                audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { info ->
                    isBluetoothAudioOutputType(info.type) &&
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            info.address.equals(targetMacAddress, ignoreCase = true)
                        } else {
                            false
                        }
                }
            } catch (_: Exception) {
                false
            }
        }

        private fun isUnsafeRoutedDevice(
            routed: AudioDeviceInfo?,
            targetMacAddress: String,
        ): Boolean {
            if (routed == null) return false
            if (routed.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) return true
            if (!isBluetoothAudioOutputType(routed.type)) return true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val addr = routed.address
                if (addr.isNotBlank() && !addr.equals(targetMacAddress, ignoreCase = true)) {
                    return true
                }
            }
            return false
        }

        private fun describeOutputDevices(audioManager: AudioManager?): String {
            if (audioManager == null) return "[]"
            return try {
                audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                    .joinToString(prefix = "[", postfix = "]") { info ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            "type=${info.type}(${info.productName},${info.address})"
                        } else {
                            "type=${info.type}(${info.productName})"
                        }
                    }
            } catch (_: Exception) {
                "[]"
            }
        }

        private fun unregisterAudioDeviceCallbackSafely(
            audioManager: AudioManager?,
            callback: AudioDeviceCallback?,
        ) {
            if ((audioManager == null) || (callback == null)) return
            try {
                audioManager.unregisterAudioDeviceCallback(callback)
            } catch (_: Exception) {
            }
        }

        private fun removeRoutingListenerSafely(
            player: MediaPlayer?,
            listener: AudioRouting.OnRoutingChangedListener?,
        ) {
            if ((player == null) || (listener == null)) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try {
                    player.removeOnRoutingChangedListener(listener)
                } catch (_: Exception) {
                }
            }
        }

        private fun releasePlayerSafely(player: MediaPlayer?) {
            if (player == null) return
            try {
                if (player.isPlaying) {
                    player.stop()
                }
            } catch (_: Exception) {
            }
            try {
                player.reset()
            } catch (_: Exception) {
            }
            try {
                player.release()
            } catch (_: Exception) {
            }
        }

        private fun abandonFocusSafely(
            audioManager: AudioManager?,
            focusRequestOreo: AudioFocusRequest?,
            legacyListener: AudioManager.OnAudioFocusChangeListener?,
        ) {
            if (audioManager == null) return
            try {
                if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) && (focusRequestOreo != null)) {
                    audioManager.abandonAudioFocusRequest(focusRequestOreo)
                } else if (legacyListener != null) {
                    @Suppress("DEPRECATION")
                    audioManager.abandonAudioFocus(legacyListener)
                }
            } catch (_: Exception) {
            }
        }
    }
}
