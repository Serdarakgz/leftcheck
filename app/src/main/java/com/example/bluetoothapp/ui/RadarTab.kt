package com.example.bluetoothapp.ui

import android.Manifest
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.bluetoothapp.MonitoredDevice
import com.example.bluetoothapp.PairedDeviceInfo
import com.example.bluetoothapp.PairedDevicesHelper
import com.example.bluetoothapp.ProximityZone
import com.example.bluetoothapp.R
import com.example.bluetoothapp.RadarAudioEngine
import com.example.bluetoothapp.RadarReadingState
import com.example.bluetoothapp.RadarStatus
import com.example.bluetoothapp.SignalRadarEngine
import com.example.bluetoothapp.SignalTrend
import com.example.bluetoothapp.ui.theme.ComicChecklistInset
import com.example.bluetoothapp.ui.theme.ComicCrimson
import com.example.bluetoothapp.ui.theme.ComicElevatedSlate
import com.example.bluetoothapp.ui.theme.ComicEmerald
import com.example.bluetoothapp.ui.theme.ComicGold
import com.example.bluetoothapp.ui.theme.ComicInkOutline
import com.example.bluetoothapp.ui.theme.ComicInnerBevel
import com.example.bluetoothapp.ui.theme.ComicOrange
import com.example.bluetoothapp.ui.theme.ComicOrangeContainer
import com.example.bluetoothapp.ui.theme.ComicPanelSurface
import com.example.bluetoothapp.ui.theme.ComicPaperWhite
import com.example.bluetoothapp.ui.theme.ComicSteelBlueGray
import com.example.bluetoothapp.ui.theme.OnComicEmerald
import com.example.bluetoothapp.ui.theme.OnComicGold
import com.example.bluetoothapp.ui.theme.OnComicOrange
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
private const val LOW_MEDIA_VOLUME_PERCENT = 30
private const val CONNECTION_RECHECK_DELAY_MS = 500L

private fun isBluetoothAudioOutputType(type: Int): Boolean {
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

private fun queryLiveDeviceConnection(
    context: Context,
    macAddress: String,
): Boolean {
    val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val adapter = bluetoothManager?.adapter
    if ((adapter == null) || !adapter.isEnabled) return false

    val pairedConnected = PairedDevicesHelper.getPairedDevices(context)
        .firstOrNull { it.macAddress.equals(macAddress, ignoreCase = true) }
        ?.isConnected == true
    if (pairedConnected) return true

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val routedToTargetAudio = try {
            audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                ?.any { info ->
                    isBluetoothAudioOutputType(info.type) &&
                        info.address.equals(macAddress, ignoreCase = true)
                } == true
        } catch (_: Exception) {
            false
        }
        if (routedToTargetAudio) return true
    }

    return false
}

private fun resolveLiveTargetConnected(
    context: Context,
    macAddress: String,
    fallbackConnected: Boolean,
): Boolean {
    if (!SignalRadarEngine.hasBluetoothConnectPermission(context)) {
        return fallbackConnected
    }
    return queryLiveDeviceConnection(context, macAddress)
}

private data class RadarCandidateUi(
    val macAddress: String,
    val name: String,
    val category: String,
    val isConnected: Boolean,
    val isProtected: Boolean,
)

@Composable
fun RadarTab(
    pairedDevices: List<PairedDeviceInfo>,
    monitoredDevices: List<MonitoredDevice>,
    hasBluetoothPermission: Boolean,
    onRefreshClick: () -> Unit,
    onRequestPermissionClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val savedByMac = remember(monitoredDevices) {
        monitoredDevices.associateBy { it.macAddress }
    }

    // Strictly exclude CAR devices — Signal Radar is designed for portable/wearable gear.
    val eligibleCandidates = remember(pairedDevices, savedByMac) {
        pairedDevices
            .mapNotNull { device ->
                val saved = savedByMac[device.macAddress]
                val resolvedCategory = saved?.deviceType ?: inferGearCategory(device.name)
                if (resolvedCategory == "CAR") {
                    null
                } else {
                    RadarCandidateUi(
                        macAddress = device.macAddress,
                        name = device.name,
                        category = resolvedCategory,
                        isConnected = device.isConnected,
                        isProtected = saved?.isMonitored == true,
                    )
                }
            }
            .sortedWith(
                compareByDescending<RadarCandidateUi> { it.isConnected }
                    .thenByDescending { it.isProtected }
                    .thenBy { it.name.lowercase() },
            )
    }

    var activeTargetSnapshot by remember { mutableStateOf<RadarCandidateUi?>(null) }
    var showGuideDialog by rememberSaveable { mutableStateOf(false) }

    if (showGuideDialog) {
        RadarGuideDialog(onDismiss = { showGuideDialog = false })
    }

    val selectedSnapshot = activeTargetSnapshot
    val resolvedLiveTarget = remember(selectedSnapshot, eligibleCandidates) {
        if (selectedSnapshot == null) {
            null
        } else {
            eligibleCandidates.firstOrNull { it.macAddress == selectedSnapshot.macAddress }
                ?: selectedSnapshot
        }
    }

    if (resolvedLiveTarget == null) {
        RadarTargetPickerView(
            candidates = eligibleCandidates,
            hasBluetoothPermission = hasBluetoothPermission,
            onRefreshClick = onRefreshClick,
            onRequestPermissionClick = onRequestPermissionClick,
            onOpenGuideClick = { showGuideDialog = true },
            onSelectTarget = { candidate -> activeTargetSnapshot = candidate },
            modifier = modifier,
        )
    } else {
        ActiveRadarTrackerView(
            target = resolvedLiveTarget,
            onRefreshParentDevices = onRefreshClick,
            onBackToPicker = { activeTargetSnapshot = null },
            onOpenGuideClick = { showGuideDialog = true },
            modifier = modifier,
        )
    }
}

@Composable
private fun RadarTargetPickerView(
    candidates: List<RadarCandidateUi>,
    hasBluetoothPermission: Boolean,
    onRefreshClick: () -> Unit,
    onRequestPermissionClick: () -> Unit,
    onOpenGuideClick: () -> Unit,
    onSelectTarget: (RadarCandidateUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val latestOnRefreshClick by rememberUpdatedState(onRefreshClick)

    // Keep picker CONNECTED NOW / PREVIOUSLY PAIRED sections live while open.
    DisposableEffect(context) {
        val mainHandler = Handler(Looper.getMainLooper())
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        val delayedRefresh = Runnable {
            latestOnRefreshClick()
        }

        fun triggerLivePickerRefresh() {
            latestOnRefreshClick()
            mainHandler.removeCallbacks(delayedRefresh)
            mainHandler.postDelayed(delayedRefresh, CONNECTION_RECHECK_DELAY_MS)
        }

        val btPickerReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothDevice.ACTION_ACL_CONNECTED,
                    BluetoothDevice.ACTION_ACL_DISCONNECTED,
                    BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                    BluetoothAdapter.ACTION_STATE_CHANGED,
                    -> triggerLivePickerRefresh()
                }
            }
        }

        var receiverRegistered = false
        val btFilter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        try {
            ContextCompat.registerReceiver(
                context,
                btPickerReceiver,
                btFilter,
                ContextCompat.RECEIVER_EXPORTED,
            )
            receiverRegistered = true
        } catch (_: Exception) {
        }

        var initialAudioSnapshotPending = true
        val audioCallback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                if (initialAudioSnapshotPending) {
                    initialAudioSnapshotPending = false
                    return
                }
                if (addedDevices.any { isBluetoothAudioOutputType(it.type) }) {
                    triggerLivePickerRefresh()
                }
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                if (removedDevices.any { isBluetoothAudioOutputType(it.type) }) {
                    triggerLivePickerRefresh()
                }
            }
        }
        try {
            audioManager?.registerAudioDeviceCallback(audioCallback, mainHandler)
        } catch (_: Exception) {
        }

        onDispose {
            mainHandler.removeCallbacks(delayedRefresh)
            if (receiverRegistered) {
                try {
                    context.unregisterReceiver(btPickerReceiver)
                } catch (_: Exception) {
                }
            }
            try {
                audioManager?.unregisterAudioDeviceCallback(audioCallback)
            } catch (_: Exception) {
            }
        }
    }

    val connectedCandidates = remember(candidates) {
        candidates.filter { it.isConnected }
    }
    val disconnectedCandidates = remember(candidates) {
        candidates.filter { !it.isConnected }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 12.dp,
            end = 16.dp,
            bottom = 110.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "radar_picker_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Signal Radar",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = ComicPaperWhite,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Find dropped earbuds or watches nearby without GPS.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ComicSteelBlueGray,
                    )
                }

                ComicActionButton(
                    onClick = onOpenGuideClick,
                    containerColor = ComicElevatedSlate,
                    contentColor = ComicGold,
                    cornerRadius = 12.dp,
                    shadowOffset = 2.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
                    modifier = Modifier.semantics {
                        contentDescription = "How Signal Radar works"
                    },
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_action_help),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (!hasBluetoothPermission) {
            item(key = "radar_bt_permission_needed") {
                ComicPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    innerBorderColor = ComicInnerBevel,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                    ) {
                        Text(
                            text = "Nearby Devices Permission Needed",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = ComicPaperWhite,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Allow Bluetooth access so LeftCheck can list your earbuds, headphones, and watches for indoor signal tracking.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ComicSteelBlueGray,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        ComicActionButton(
                            onClick = onRequestPermissionClick,
                            containerColor = ComicGold,
                            contentColor = OnComicGold,
                        ) {
                            Text(
                                text = "Grant Permissions",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }
                }
            }
        } else if (candidates.isEmpty()) {
            item(key = "radar_no_eligible_gear") {
                ComicPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    innerBorderColor = ComicInnerBevel,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                    ) {
                        Text(
                            text = "No Portable Bluetooth Gear Found",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = ComicPaperWhite,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Pair your earbuds, headphones, or smartwatch in Bluetooth settings, then tap Refresh. Car audio systems are automatically hidden here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ComicSteelBlueGray,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        ComicActionButton(
                            onClick = onRefreshClick,
                            containerColor = ComicGold,
                            contentColor = OnComicGold,
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_action_refresh),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = "Refresh",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }
                }
            }
        } else {
            item(key = "radar_connected_header") {
                RadarPickerSectionHeader(
                    title = "CONNECTED NOW",
                    count = connectedCandidates.size,
                    isConnectedSection = true,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            if (connectedCandidates.isEmpty()) {
                item(key = "radar_connected_empty") {
                    ComicPanelCard(
                        modifier = Modifier.fillMaxWidth(),
                        innerBorderColor = ComicInnerBevel,
                    ) {
                        Text(
                            text = "No earbuds or watches connected right now. You can still scan nearby paired gear below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ComicSteelBlueGray,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                        )
                    }
                }
            } else {
                items(
                    items = connectedCandidates,
                    key = { "radar_conn_${it.macAddress}" },
                ) { item ->
                    RadarCandidateCard(
                        candidate = item,
                        onClick = { onSelectTarget(item) },
                    )
                }
            }

            if (disconnectedCandidates.isNotEmpty()) {
                item(key = "radar_paired_header") {
                    RadarPickerSectionHeader(
                        title = "PREVIOUSLY PAIRED",
                        count = disconnectedCandidates.size,
                        isConnectedSection = false,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }

                items(
                    items = disconnectedCandidates,
                    key = { "radar_disc_${it.macAddress}" },
                ) { item ->
                    RadarCandidateCard(
                        candidate = item,
                        onClick = { onSelectTarget(item) },
                    )
                }
            }
        }

        item(key = "radar_how_to_find_card") {
            RadarQuickTipsCard(
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun RadarPickerSectionHeader(
    title: String,
    count: Int,
    isConnectedSection: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isConnectedSection) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(color = ComicEmerald, shape = CircleShape),
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                color = if (isConnectedSection) ComicPaperWhite else ComicSteelBlueGray,
            )
        }

        ComicBadgePill(
            text = count.toString(),
            containerColor = if (isConnectedSection && (count > 0)) {
                ComicEmerald
            } else {
                ComicElevatedSlate
            },
            contentColor = if (isConnectedSection && (count > 0)) {
                OnComicEmerald
            } else {
                ComicGold
            },
        )
    }
}

@Composable
private fun RadarCandidateCard(
    candidate: RadarCandidateUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ComicPanelCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = if (candidate.isConnected) ComicGold else ComicInkOutline,
        innerBorderColor = if (candidate.isConnected) null else ComicInnerBevel,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ComicGearIconBadge(
                deviceType = candidate.category,
                isHighlightedGold = candidate.isConnected || candidate.isProtected,
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
            ) {
                Text(
                    text = candidate.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = ComicPaperWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(3.dp))
                if (candidate.isConnected) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(color = ComicEmerald, shape = CircleShape),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Connected • Signal & Ring ready",
                            style = MaterialTheme.typography.bodySmall,
                            color = ComicEmerald,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Text(
                        text = "Disconnected • Nearby BLE scan",
                        style = MaterialTheme.typography.bodySmall,
                        color = ComicSteelBlueGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            ComicActionButton(
                onClick = onClick,
                containerColor = if (candidate.isConnected) ComicGold else ComicElevatedSlate,
                contentColor = if (candidate.isConnected) OnComicGold else ComicGold,
                cornerRadius = 50.dp,
                shadowOffset = 2.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = if (candidate.isConnected) "Locate" else "Scan",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun RadarQuickTipsCard(
    modifier: Modifier = Modifier,
) {
    ComicPanelCard(
        modifier = modifier.fillMaxWidth(),
        innerBorderColor = ComicInnerBevel,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "HOW TO FIND YOUR GEAR",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                color = ComicGold,
            )

            RadarMiniStepRow(
                number = "1",
                title = "Sweep 360° slowly & follow the trend",
                body = "Your body blocks Bluetooth radio waves. Turn slowly in a circle and walk toward the direction where the % climbs (▲ Getting Closer).",
            )
            RadarMiniStepRow(
                number = "2",
                title = "Compare corners with PEAK",
                body = "Watch PEAK to spot the strongest corner or sofa cushion. Tap PEAK anytime to re-zero it when you step into a new room.",
            )
            RadarMiniStepRow(
                number = "3",
                title = "Tap Ring Earbud when connected",
                body = "If a lost earbud is connected and out of everyone's ears, tap Ring Earbud to play a high-pitched finder chirp directly from the earbud.",
            )
        }
    }
}

@Composable
private fun RadarMiniStepRow(
    number: String,
    title: String,
    body: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Surface(
            modifier = Modifier.size(24.dp),
            shape = RoundedCornerShape(7.dp),
            color = ComicElevatedSlate,
            border = BorderStroke(1.5.dp, ComicInkOutline),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = ComicGold,
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = ComicPaperWhite,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = ComicSteelBlueGray,
            )
        }
    }
}

@Composable
private fun ActiveRadarTrackerView(
    target: RadarCandidateUi,
    onRefreshParentDevices: () -> Unit,
    onBackToPicker: () -> Unit,
    onOpenGuideClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val radarEngine = remember { SignalRadarEngine() }
    val audioEngine = remember { RadarAudioEngine() }

    val readingState by radarEngine.state.collectAsState()
    val engineIsPinging by audioEngine.isPinging.collectAsState()

    var isRinging by remember { mutableStateOf(false) }
    var mediaVolumePercent by remember {
        mutableIntStateOf(audioEngine.getMediaVolumePercent(context))
    }
    var isMediaVolLow by remember {
        mutableStateOf(audioEngine.isMediaVolumeLow(context))
    }
    var hasScanPermission by remember {
        mutableStateOf(SignalRadarEngine.hasBluetoothScanPermission(context))
    }
    var showSafetyDialog by remember { mutableStateOf(false) }
    var showDisconnectedRingNotice by remember { mutableStateOf(false) }
    var manualRestartToken by remember { mutableIntStateOf(0) }
    var liveIsConnected by remember(target.macAddress) {
        mutableStateOf(
            resolveLiveTargetConnected(
                context = context,
                macAddress = target.macAddress,
                fallbackConnected = target.isConnected,
            ),
        )
    }

    val latestTarget by rememberUpdatedState(target)
    val latestOnRefreshParentDevices by rememberUpdatedState(onRefreshParentDevices)
    val isTargetConnected = liveIsConnected

    fun refreshMediaVolumeState() {
        mediaVolumePercent = audioEngine.getMediaVolumePercent(context)
        isMediaVolLow = audioEngine.isMediaVolumeLow(context)
    }

    LaunchedEffect(engineIsPinging) {
        isRinging = engineIsPinging
    }

    // Live hardware media volume receiver ("android.media.VOLUME_CHANGED_ACTION")
    DisposableEffect(context, audioEngine) {
        refreshMediaVolumeState()
        val volumeReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                refreshMediaVolumeState()
            }
        }
        var registered = false
        try {
            ContextCompat.registerReceiver(
                context,
                volumeReceiver,
                IntentFilter(VOLUME_CHANGED_ACTION),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            registered = true
        } catch (_: Exception) {
        }

        onDispose {
            if (registered) {
                try {
                    context.unregisterReceiver(volumeReceiver)
                } catch (_: Exception) {
                }
            }
        }
    }

    // Live Bluetooth & AudioDevice connection sync (preserves BLE scan and peakPercent).
    DisposableEffect(context, target.macAddress) {
        val mainHandler = Handler(Looper.getMainLooper())
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        fun applyConnectionUpdate(connected: Boolean) {
            if (!connected && (isRinging || audioEngine.isPinging.value)) {
                isRinging = false
                audioEngine.stopAudioPing()
            }
            if (connected) {
                showDisconnectedRingNotice = false
            }
            if (liveIsConnected != connected) {
                liveIsConnected = connected
            }
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                radarEngine.updateConnectionState(context, connected)
            }
            refreshMediaVolumeState()
            if (connected != latestTarget.isConnected) {
                latestOnRefreshParentDevices()
            }
        }

        val delayedRecheck = Runnable {
            val verified = resolveLiveTargetConnected(
                context = context,
                macAddress = target.macAddress,
                fallbackConnected = liveIsConnected,
            )
            applyConnectionUpdate(verified)
        }

        fun scheduleDelayedRecheck() {
            mainHandler.removeCallbacks(delayedRecheck)
            mainHandler.postDelayed(delayedRecheck, CONNECTION_RECHECK_DELAY_MS)
        }

        val btConnectionReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val action = intent?.action ?: return
                val eventDevice = IntentCompat.getParcelableExtra(
                    intent,
                    BluetoothDevice.EXTRA_DEVICE,
                    BluetoothDevice::class.java,
                )
                val isForTarget = eventDevice?.address?.equals(
                    target.macAddress,
                    ignoreCase = true,
                ) == true

                when (action) {
                    BluetoothDevice.ACTION_ACL_CONNECTED -> {
                        val btManager =
                            context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                        val adapterOn = btManager?.adapter?.isEnabled == true
                        val connectedNow = if (isForTarget && adapterOn) {
                            true
                        } else {
                            resolveLiveTargetConnected(
                                context = context,
                                macAddress = target.macAddress,
                                fallbackConnected = liveIsConnected,
                            )
                        }
                        applyConnectionUpdate(connectedNow)
                        scheduleDelayedRecheck()
                    }

                    BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                        val connectedNow = if (isForTarget) {
                            false
                        } else {
                            resolveLiveTargetConnected(
                                context = context,
                                macAddress = target.macAddress,
                                fallbackConnected = liveIsConnected,
                            )
                        }
                        applyConnectionUpdate(connectedNow)
                        scheduleDelayedRecheck()
                    }

                    BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED -> {
                        val profileState = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1)
                        if (isForTarget && (profileState == BluetoothProfile.STATE_DISCONNECTED)) {
                            if (isRinging || audioEngine.isPinging.value) {
                                isRinging = false
                                audioEngine.stopAudioPing()
                            }
                        }
                        val btManager =
                            context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                        val adapterOn = btManager?.adapter?.isEnabled == true
                        val connectedNow = when {
                            isForTarget && adapterOn &&
                                (profileState == BluetoothProfile.STATE_CONNECTED) -> true
                            isForTarget &&
                                (profileState == BluetoothProfile.STATE_DISCONNECTED) -> false
                            else -> resolveLiveTargetConnected(
                                context = context,
                                macAddress = target.macAddress,
                                fallbackConnected = liveIsConnected,
                            )
                        }
                        applyConnectionUpdate(connectedNow)
                        scheduleDelayedRecheck()
                    }

                    BluetoothAdapter.ACTION_STATE_CHANGED -> {
                        val adapterState = intent.getIntExtra(
                            BluetoothAdapter.EXTRA_STATE,
                            BluetoothAdapter.ERROR,
                        )
                        val connectedNow = if (
                            (adapterState == BluetoothAdapter.STATE_OFF) ||
                            (adapterState == BluetoothAdapter.STATE_TURNING_OFF)
                        ) {
                            false
                        } else {
                            resolveLiveTargetConnected(
                                context = context,
                                macAddress = target.macAddress,
                                fallbackConnected = false,
                            )
                        }
                        applyConnectionUpdate(connectedNow)
                        scheduleDelayedRecheck()
                    }
                }
            }
        }

        var receiverRegistered = false
        val btFilter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        try {
            ContextCompat.registerReceiver(
                context,
                btConnectionReceiver,
                btFilter,
                ContextCompat.RECEIVER_EXPORTED,
            )
            receiverRegistered = true
        } catch (_: Exception) {
        }

        var initialAudioSnapshotPending = true
        val audioDeviceCallback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                if (initialAudioSnapshotPending) {
                    initialAudioSnapshotPending = false
                    return
                }
                if (addedDevices.none { isBluetoothAudioOutputType(it.type) }) return
                val connectedNow = resolveLiveTargetConnected(
                    context = context,
                    macAddress = target.macAddress,
                    fallbackConnected = liveIsConnected,
                )
                applyConnectionUpdate(connectedNow)
                scheduleDelayedRecheck()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                val btOutputsRemoved = removedDevices.filter { isBluetoothAudioOutputType(it.type) }
                if (btOutputsRemoved.isEmpty()) return

                val targetAudioRemoved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    btOutputsRemoved.any {
                        it.address.isBlank() ||
                            it.address.equals(target.macAddress, ignoreCase = true)
                    }
                } else {
                    true
                }
                if (targetAudioRemoved && (isRinging || audioEngine.isPinging.value)) {
                    isRinging = false
                    audioEngine.stopAudioPing()
                }

                val connectedNow = resolveLiveTargetConnected(
                    context = context,
                    macAddress = target.macAddress,
                    fallbackConnected = false,
                )
                applyConnectionUpdate(connectedNow)
                scheduleDelayedRecheck()
            }
        }
        try {
            audioManager?.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
        } catch (_: Exception) {
        }

        onDispose {
            mainHandler.removeCallbacks(delayedRecheck)
            if (receiverRegistered) {
                try {
                    context.unregisterReceiver(btConnectionReceiver)
                } catch (_: Exception) {
                }
            }
            try {
                audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback)
            } catch (_: Exception) {
            }
        }
    }

    BackHandler {
        isRinging = false
        radarEngine.stop()
        audioEngine.releaseAll()
        onBackToPicker()
    }

    val scanPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        hasScanPermission = SignalRadarEngine.hasBluetoothScanPermission(context)
        manualRestartToken++
    }

    // Keyed only on target.macAddress & manualRestartToken so live connect/disconnect
    // transitions never restart the active BLE scan or wipe peakPercent.
    LaunchedEffect(target.macAddress, manualRestartToken) {
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            val connectedNow = resolveLiveTargetConnected(
                context = context,
                macAddress = target.macAddress,
                fallbackConnected = latestTarget.isConnected,
            )
            liveIsConnected = connectedNow
            radarEngine.startTracking(
                context = context,
                macAddress = target.macAddress,
                deviceName = latestTarget.name,
                isConnected = connectedNow,
            )
        }
    }

    LaunchedEffect(target.macAddress, target.isConnected) {
        val verified = resolveLiveTargetConnected(
            context = context,
            macAddress = target.macAddress,
            fallbackConnected = target.isConnected,
        )
        if (!verified && (isRinging || audioEngine.isPinging.value)) {
            isRinging = false
            audioEngine.stopAudioPing()
        }
        if (verified) {
            showDisconnectedRingNotice = false
        }
        liveIsConnected = verified
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            radarEngine.updateConnectionState(context, verified)
        }
    }

    DisposableEffect(lifecycleOwner) {
        var pausedByBackground = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    hasScanPermission = SignalRadarEngine.hasBluetoothScanPermission(context)
                    refreshMediaVolumeState()
                    if (pausedByBackground) {
                        pausedByBackground = false
                        val t = latestTarget
                        val connectedNow = resolveLiveTargetConnected(
                            context = context,
                            macAddress = t.macAddress,
                            fallbackConnected = t.isConnected,
                        )
                        liveIsConnected = connectedNow
                        radarEngine.startTracking(
                            context = context,
                            macAddress = t.macAddress,
                            deviceName = t.name,
                            isConnected = connectedNow,
                        )
                    }
                }

                Lifecycle.Event.ON_RESUME -> {
                    refreshMediaVolumeState()
                }

                Lifecycle.Event.ON_STOP -> {
                    pausedByBackground = true
                    showSafetyDialog = false
                    isRinging = false
                    radarEngine.stop()
                    audioEngine.releaseAll()
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            isRinging = false
            radarEngine.stop()
            audioEngine.releaseAll()
        }
    }

    LaunchedEffect(isTargetConnected) {
        if (isTargetConnected) {
            showDisconnectedRingNotice = false
        } else if (isRinging || engineIsPinging) {
            isRinging = false
            audioEngine.stopAudioPing()
        }
    }

    if (showSafetyDialog) {
        AudioPingSafetyDialog(
            deviceName = target.name,
            onDismiss = { showSafetyDialog = false },
            onConfirmStartRing = {
                showSafetyDialog = false
                isRinging = true
                refreshMediaVolumeState()
                audioEngine.startAudioPing(context) {
                    isRinging = false
                }
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 12.dp,
            end = 16.dp,
            bottom = 110.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "active_radar_top_bar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ComicActionButton(
                    onClick = {
                        isRinging = false
                        radarEngine.stop()
                        audioEngine.releaseAll()
                        onBackToPicker()
                    },
                    containerColor = ComicElevatedSlate,
                    contentColor = ComicPaperWhite,
                    cornerRadius = 12.dp,
                    shadowOffset = 2.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
                    modifier = Modifier.semantics {
                        contentDescription = "Back to device list"
                    },
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_action_back),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = target.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = ComicPaperWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    RadarStatusBadgePill(status = readingState.status)
                }

                ComicActionButton(
                    onClick = onOpenGuideClick,
                    containerColor = ComicElevatedSlate,
                    contentColor = ComicGold,
                    cornerRadius = 12.dp,
                    shadowOffset = 2.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
                    modifier = Modifier.semantics {
                        contentDescription = "Radar tips and help"
                    },
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_action_help),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) &&
            !hasScanPermission &&
            ((readingState.status == RadarStatus.PERMISSION_REQUIRED) ||
                (readingState.status == RadarStatus.CONNECTED_NO_RSSI) ||
                (!isTargetConnected && (readingState.status == RadarStatus.NO_SIGNAL)))
        ) {
            item(key = "ble_scan_just_in_time_permission") {
                val isConnectedFallback = (readingState.status == RadarStatus.CONNECTED_NO_RSSI)
                ComicPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = ComicOrangeContainer,
                    borderColor = ComicGold,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    ) {
                        Text(
                            text = if (isConnectedFallback) {
                                "Unlock Live BLE Signal Meter"
                            } else {
                                "Nearby Scan Permission Needed"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = ComicGold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isConnectedFallback) {
                                "${target.name} is connected via classic audio. Allow Nearby Bluetooth Scan so LeftCheck can also read its BLE beacon strength (still 100% offline, zero GPS)—or use Ring Earbud below right now."
                            } else {
                                "Because ${target.name} is disconnected, LeftCheck needs Android's Nearby Bluetooth Scan permission to listen for its radio beacon—still 100% offline with zero GPS."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = ComicPaperWhite,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        ComicActionButton(
                            onClick = {
                                scanPermissionLauncher.launch(Manifest.permission.BLUETOOTH_SCAN)
                            },
                            containerColor = ComicGold,
                            contentColor = OnComicGold,
                            cornerRadius = 12.dp,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = "Allow Nearby Scan",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }
                }
            }
        }

        item(key = "active_radar_dial_card") {
            ComicPanelCard(
                modifier = Modifier.fillMaxWidth(),
                innerBorderColor = ComicInnerBevel,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ComicRadarDial(
                        reading = readingState,
                        modifier = Modifier.size(220.dp),
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Surface(
                            onClick = { radarEngine.resetPeak() },
                            shape = CircleShape,
                            color = ComicChecklistInset,
                            border = BorderStroke(1.5.dp, ComicInkOutline),
                            modifier = Modifier.semantics {
                                contentDescription =
                                    "Peak signal ${readingState.peakPercent} percent. Tap to reset peak."
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "PEAK: ${readingState.peakPercent}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = ComicGold,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                if (readingState.peakPercent > 0) {
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "↺",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = ComicSteelBlueGray,
                                    )
                                }
                            }
                        }

                        RadarTrendPill(reading = readingState)
                    }
                }
            }
        }

        item(key = "active_radar_ring_controls") {
            EarbudRingControlSection(
                isTargetConnected = isTargetConnected,
                isRinging = isRinging,
                mediaVolumePercent = mediaVolumePercent,
                onRingButtonClick = {
                    if (isRinging) {
                        isRinging = false
                        audioEngine.stopAudioPing()
                    } else if (isTargetConnected) {
                        showDisconnectedRingNotice = false
                        showSafetyDialog = true
                    } else {
                        showDisconnectedRingNotice = true
                    }
                },
            )
        }

        if (isMediaVolLow && (isTargetConnected || isRinging)) {
            item(key = "low_media_volume_warning") {
                ComicPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = ComicOrangeContainer,
                    borderColor = ComicOrange,
                ) {
                    Text(
                        text = if (mediaVolumePercent <= 0) {
                            "Turn up media volume to hear the earbud (currently 0%)."
                        } else {
                            "Turn up media volume to hear the earbud (currently $mediaVolumePercent%)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = ComicPaperWhite,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                    )
                }
            }
        }

        if (showDisconnectedRingNotice && !isTargetConnected) {
            item(key = "disconnected_ring_tip") {
                ComicPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = ComicChecklistInset,
                    borderColor = ComicGold,
                ) {
                    Text(
                        text = "Ring Earbud requires an active Bluetooth audio connection. Walk closer using Signal Radar—as soon as ${target.name} reconnects, Ring Earbud unlocks automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ComicPaperWhite,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                    )
                }
            }
        }

        item(key = "active_radar_contextual_guidance") {
            RadarContextualGuidanceCard(
                targetName = target.name,
                reading = readingState,
                isPinging = isRinging,
                onScanAgainClick = { manualRestartToken++ },
            )
        }
    }
}

@Composable
private fun RadarTrendPill(
    reading: RadarReadingState,
    modifier: Modifier = Modifier,
) {
    val (label, containerColor, contentColor) = if (reading.status == RadarStatus.LIVE_SIGNAL) {
        when (reading.trend) {
            SignalTrend.GETTING_CLOSER -> Triple(
                "▲ Getting Closer",
                ComicEmerald,
                OnComicEmerald,
            )
            SignalTrend.MOVING_AWAY -> Triple(
                "▼ Moving Away",
                ComicOrange,
                OnComicOrange,
            )
            SignalTrend.STEADY, SignalTrend.NONE -> Triple(
                "• Holding Steady",
                ComicElevatedSlate,
                ComicSteelBlueGray,
            )
        }
    } else {
        Triple(
            "Scanning...",
            ComicElevatedSlate,
            ComicSteelBlueGray,
        )
    }

    ComicBadgePill(
        text = label,
        containerColor = containerColor,
        contentColor = contentColor,
        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
        modifier = modifier,
    )
}

@Composable
private fun EarbudRingControlSection(
    isTargetConnected: Boolean,
    isRinging: Boolean,
    mediaVolumePercent: Int,
    onRingButtonClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLowVolume = mediaVolumePercent < LOW_MEDIA_VOLUME_PERCENT

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ComicActionButton(
            onClick = onRingButtonClick,
            containerColor = when {
                isRinging -> ComicCrimson
                isTargetConnected -> ComicGold
                else -> ComicChecklistInset
            },
            contentColor = when {
                isRinging -> Color.White
                isTargetConnected -> OnComicGold
                else -> ComicSteelBlueGray
            },
            cornerRadius = 14.dp,
            shadowOffset = 3.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_action_ring),
                contentDescription = null,
                modifier = Modifier.size(17.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = when {
                    isRinging -> "Stop Ringing"
                    isTargetConnected -> "Ring Earbud"
                    else -> "Connect to ring"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                softWrap = false,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (isTargetConnected) {
                    "Finder tone plays through connected earbuds"
                } else {
                    "Reconnect Bluetooth audio to enable ringing"
                },
                style = MaterialTheme.typography.labelSmall,
                color = ComicSteelBlueGray,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            )

            ComicBadgePill(
                text = "Media Vol: $mediaVolumePercent%",
                containerColor = if (isLowVolume) ComicOrangeContainer else ComicElevatedSlate,
                contentColor = if (isLowVolume) ComicGold else ComicPaperWhite,
                borderColor = if (isLowVolume) ComicOrange else ComicInkOutline,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun RadarStatusBadgePill(
    status: RadarStatus,
    modifier: Modifier = Modifier,
) {
    val (label, bg, fg) = when (status) {
        RadarStatus.LIVE_SIGNAL -> Triple("LIVE SIGNAL", ComicEmerald, OnComicEmerald)
        RadarStatus.SEARCHING -> Triple("SEARCHING", ComicGold, OnComicGold)
        RadarStatus.CONNECTED_NO_RSSI -> Triple("RING READY", ComicOrange, OnComicOrange)
        RadarStatus.PERMISSION_REQUIRED -> Triple("SCAN LOCKED", ComicGold, OnComicGold)
        RadarStatus.BLUETOOTH_DISABLED -> Triple("BLUETOOTH OFF", ComicCrimson, Color.White)
        RadarStatus.NO_SIGNAL -> Triple("NO SIGNAL", ComicElevatedSlate, ComicSteelBlueGray)
        RadarStatus.IDLE -> Triple("STANDBY", ComicElevatedSlate, ComicSteelBlueGray)
    }

    ComicBadgePill(
        text = label,
        containerColor = bg,
        contentColor = fg,
        leadingDotColor = if (status == RadarStatus.LIVE_SIGNAL) OnComicEmerald else null,
        modifier = modifier,
    )
}

@Composable
private fun ComicRadarDial(
    reading: RadarReadingState,
    modifier: Modifier = Modifier,
) {
    val isSweeping = (reading.status == RadarStatus.SEARCHING) ||
        (reading.status == RadarStatus.LIVE_SIGNAL)

    val sweepTransition = rememberInfiniteTransition(label = "radarSweep")
    val sweepAngleDeg by sweepTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "radarSweepAngle",
    )

    val targetFraction = if (reading.status == RadarStatus.LIVE_SIGNAL) {
        (reading.proximityPercent / 100f).coerceIn(0f, 1f)
    } else {
        0f
    }

    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 220),
        label = "radarProximityFraction",
    )

    val zoneAccentColor by animateColorAsState(
        targetValue = colorForZone(reading.zone, reading.status),
        animationSpec = tween(durationMillis = 220),
        label = "radarZoneColor",
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = (size.minDimension / 2f) - 4.dp.toPx()

            drawCircle(
                color = ComicInkOutline,
                radius = outerRadius,
                center = Offset(center.x + 3.dp.toPx(), center.y + 3.dp.toPx()),
            )

            drawCircle(
                color = ComicChecklistInset,
                radius = outerRadius,
                center = center,
            )

            if (animatedFraction > 0.01f) {
                val pulseRadius = (outerRadius * (0.28f + (0.70f * animatedFraction)))
                    .coerceAtMost(outerRadius - 3.dp.toPx())
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            zoneAccentColor.copy(alpha = 0.34f),
                            zoneAccentColor.copy(alpha = 0.08f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = pulseRadius,
                    ),
                    radius = pulseRadius,
                    center = center,
                )
            }

            val gridColor = ComicInnerBevel.copy(alpha = 0.55f)
            val gridStroke = Stroke(width = 1.2.dp.toPx())
            drawCircle(color = gridColor, radius = outerRadius * 0.33f, center = center, style = gridStroke)
            drawCircle(color = gridColor, radius = outerRadius * 0.66f, center = center, style = gridStroke)
            drawCircle(
                color = ComicInnerBevel.copy(alpha = 0.85f),
                radius = outerRadius - 3.dp.toPx(),
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )

            drawLine(
                color = gridColor,
                start = Offset(center.x - outerRadius + 6.dp.toPx(), center.y),
                end = Offset(center.x + outerRadius - 6.dp.toPx(), center.y),
                strokeWidth = 1.dp.toPx(),
            )
            drawLine(
                color = gridColor,
                start = Offset(center.x, center.y - outerRadius + 6.dp.toPx()),
                end = Offset(center.x, center.y + outerRadius - 6.dp.toPx()),
                strokeWidth = 1.dp.toPx(),
            )

            if (isSweeping) {
                val arcInset = 4.dp.toPx()
                val arcDiameter = (outerRadius - arcInset) * 2f
                drawArc(
                    color = zoneAccentColor.copy(alpha = 0.16f),
                    startAngle = sweepAngleDeg - 48f,
                    sweepAngle = 48f,
                    useCenter = true,
                    topLeft = Offset(center.x - outerRadius + arcInset, center.y - outerRadius + arcInset),
                    size = Size(arcDiameter, arcDiameter),
                )

                val rad = ((sweepAngleDeg * PI) / 180.0).toFloat()
                val beamEnd = Offset(
                    x = center.x + (cos(rad) * (outerRadius - 4.dp.toPx())),
                    y = center.y + (sin(rad) * (outerRadius - 4.dp.toPx())),
                )
                drawLine(
                    color = zoneAccentColor.copy(alpha = 0.80f),
                    start = center,
                    end = beamEnd,
                    strokeWidth = 2.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            if (animatedFraction > 0.01f) {
                val meterInset = 8.dp.toPx()
                val meterDiameter = (outerRadius - meterInset) * 2f
                drawArc(
                    color = zoneAccentColor,
                    startAngle = -90f,
                    sweepAngle = 360f * animatedFraction,
                    useCenter = false,
                    topLeft = Offset(center.x - outerRadius + meterInset, center.y - outerRadius + meterInset),
                    size = Size(meterDiameter, meterDiameter),
                    style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            drawCircle(
                color = ComicInkOutline,
                radius = outerRadius,
                center = center,
                style = Stroke(width = 2.5.dp.toPx()),
            )
        }

        val showNumericReading = reading.status == RadarStatus.LIVE_SIGNAL

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ComicPanelSurface.copy(alpha = 0.90f),
                border = BorderStroke(1.5.dp, ComicInkOutline),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = if (showNumericReading) "${reading.proximityPercent}%" else "--",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = ComicPaperWhite,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    ComicBadgePill(
                        text = zoneBadgeLabel(reading),
                        containerColor = zoneAccentColor,
                        contentColor = onColorForZone(reading.zone, reading.status),
                    )
                }
            }
        }
    }
}

private fun colorForZone(
    zone: ProximityZone,
    status: RadarStatus,
): Color {
    if (status == RadarStatus.CONNECTED_NO_RSSI) return ComicOrange
    if (status == RadarStatus.BLUETOOTH_DISABLED) return ComicCrimson
    if ((status == RadarStatus.SEARCHING) && (zone == ProximityZone.NONE)) return ComicGold

    return when (zone) {
        ProximityZone.COLD -> ComicSteelBlueGray
        ProximityZone.WARM -> ComicGold
        ProximityZone.HOT -> ComicOrange
        ProximityZone.RIGHT_HERE -> ComicEmerald
        ProximityZone.NONE -> ComicElevatedSlate
    }
}

private fun onColorForZone(
    zone: ProximityZone,
    status: RadarStatus,
): Color {
    if (status == RadarStatus.CONNECTED_NO_RSSI) return OnComicOrange
    if (status == RadarStatus.BLUETOOTH_DISABLED) return Color.White
    if ((status == RadarStatus.SEARCHING) && (zone == ProximityZone.NONE)) return OnComicGold

    return when (zone) {
        ProximityZone.COLD -> OnComicGold
        ProximityZone.WARM -> OnComicGold
        ProximityZone.HOT -> OnComicOrange
        ProximityZone.RIGHT_HERE -> OnComicEmerald
        ProximityZone.NONE -> ComicSteelBlueGray
    }
}

private fun zoneBadgeLabel(reading: RadarReadingState): String {
    return when (reading.status) {
        RadarStatus.LIVE_SIGNAL -> when (reading.zone) {
            ProximityZone.COLD -> "COLD"
            ProximityZone.WARM -> "WARM"
            ProximityZone.HOT -> "HOT"
            ProximityZone.RIGHT_HERE -> "RIGHT HERE"
            ProximityZone.NONE -> "SIGNAL"
        }

        RadarStatus.SEARCHING -> "SCANNING"
        RadarStatus.CONNECTED_NO_RSSI -> "AUDIO LINK"
        RadarStatus.NO_SIGNAL -> "OUT OF RANGE"
        RadarStatus.PERMISSION_REQUIRED -> "ALLOW SCAN"
        RadarStatus.BLUETOOTH_DISABLED -> "BT OFF"
        RadarStatus.IDLE -> "IDLE"
    }
}

@Composable
private fun RadarContextualGuidanceCard(
    targetName: String,
    reading: RadarReadingState,
    isPinging: Boolean,
    onScanAgainClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (headline, message) = when {
        isPinging -> {
            "LISTENING FOR EARBUD CHIRP" to
                "Playing a piercing dual-tone chirp directly through $targetName (ramps up smoothly over 2.5s, auto-stops after 45s). Quiet the room and check under cushions, pockets, and bags."
        }

        reading.status == RadarStatus.LIVE_SIGNAL -> {
            when (reading.zone) {
                ProximityZone.COLD ->
                    "FAINT SIGNAL • SWEEP 360°" to
                        "Turn slowly in a full circle while watching the % and trend indicator. Face the direction that shows ▲ Getting Closer, then walk forward."

                ProximityZone.WARM ->
                    "WARMING UP • KEEP WALKING" to
                        "Signal is strengthening! Walk a few paces forward while watching PEAK. If the trend flips to ▼ Moving Away, turn back."

                ProximityZone.HOT ->
                    "VERY CLOSE • CHECK NEARBY" to
                        "$targetName is likely within ~1–3 meters. Check desk surfaces, jacket pockets, couch cushions, and backpacks right around you."

                ProximityZone.RIGHT_HERE ->
                    "RIGHT NEXT TO YOU!" to
                        "Maximum signal strength! If $targetName is a connected earbud hidden out of sight, tap Ring Earbud above to pinpoint it by sound."

                ProximityZone.NONE ->
                    "TRACKING SIGNAL" to
                        "Move slowly and watch how the percentage and trend respond."
            }
        }

        reading.status == RadarStatus.CONNECTED_NO_RSSI -> {
            "CONNECTED OVER CLASSIC AUDIO" to
                "$targetName is connected within Bluetooth range, though live BLE signal strength isn't broadcasting right now. Tap Ring Earbud above to play a finder chirp directly through the earbuds!"
        }

        reading.status == RadarStatus.SEARCHING -> {
            "SCANNING NEARBY RADIO WAVES" to
                "Walk slowly around the room. Note: wireless earbuds inside a closed charging case usually shut off Bluetooth until the lid is opened."
        }

        reading.status == RadarStatus.NO_SIGNAL -> {
            if (reading.sourceLabel == SignalRadarEngine.SOURCE_ANDROID_11_ZERO_GPS) {
                "ZERO-GPS PRIVACY MODE (ANDROID 11)" to
                    "Android 11 and older require GPS Location for disconnected BLE scans. To stay 100% Zero-GPS, Signal Radar tracks live signal strength as soon as your gear connects."
            } else {
                "NO NEARBY BEACON DETECTED" to
                    "Couldn't hear $targetName nearby. If it's inside a closed charging case, powered off, or in another room, walk closer and tap Scan Again."
            }
        }

        reading.status == RadarStatus.BLUETOOTH_DISABLED -> {
            "BLUETOOTH IS TURNED OFF" to
                "Turn on Bluetooth in Quick Settings so LeftCheck can measure nearby signal strength."
        }

        reading.status == RadarStatus.PERMISSION_REQUIRED -> {
            "SCAN PERMISSION NEEDED" to
                "Tap Allow Nearby Scan above to listen for disconnected Bluetooth beacons without GPS."
        }

        else -> {
            "SIGNAL RADAR READY" to
                "Sweep slowly to track signal changes."
        }
    }

    ComicPanelCard(
        modifier = modifier.fillMaxWidth(),
        innerBorderColor = ComicInnerBevel,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Text(
                text = headline,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                color = ComicGold,
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = ComicPaperWhite,
            )

            if ((reading.status == RadarStatus.NO_SIGNAL) &&
                (reading.sourceLabel != SignalRadarEngine.SOURCE_ANDROID_11_ZERO_GPS)
            ) {
                Spacer(modifier = Modifier.height(12.dp))
                ComicActionButton(
                    onClick = onScanAgainClick,
                    containerColor = ComicGold,
                    contentColor = OnComicGold,
                    cornerRadius = 12.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_action_refresh),
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Scan Again",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AudioPingSafetyDialog(
    deviceName: String,
    onDismiss: () -> Unit,
    onConfirmStartRing: () -> Unit,
) {
    BasicAlertDialog(onDismissRequest = onDismiss) {
        ComicPanelCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = ComicPanelSurface,
            borderColor = ComicCrimson,
            cornerRadius = 20.dp,
            borderWidth = 2.dp,
            shadowOffset = 4.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        modifier = Modifier.size(38.dp),
                        shape = RoundedCornerShape(11.dp),
                        color = ComicCrimson,
                        border = BorderStroke(1.5.dp, ComicInkOutline),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_shield_alert),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "EAR SAFETY CHECK",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = ComicGold,
                        )
                        Text(
                            text = deviceName,
                            style = MaterialTheme.typography.bodySmall,
                            color = ComicSteelBlueGray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Make sure NO ONE is wearing either earbud or headphones in their ears before ringing.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = ComicPaperWhite,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "LeftCheck will play a piercing high-pitched finder chirp through $deviceName, ramping up smoothly over 2.5 seconds (auto-stops after 45 seconds).",
                    style = MaterialTheme.typography.bodySmall,
                    color = ComicSteelBlueGray,
                )

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ComicActionButton(
                        onClick = onDismiss,
                        containerColor = ComicElevatedSlate,
                        contentColor = ComicPaperWhite,
                        cornerRadius = 12.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = "Cancel",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }

                    ComicActionButton(
                        onClick = onConfirmStartRing,
                        containerColor = ComicGold,
                        contentColor = OnComicGold,
                        cornerRadius = 12.dp,
                        contentPadding = PaddingValues(horizontal = 15.dp, vertical = 9.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_action_ring),
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Start Ringing",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RadarGuideDialog(
    onDismiss: () -> Unit,
) {
    BasicAlertDialog(onDismissRequest = onDismiss) {
        ComicPanelCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = ComicPanelSurface,
            borderColor = ComicInkOutline,
            cornerRadius = 20.dp,
            borderWidth = 2.dp,
            shadowOffset = 4.dp,
            innerBorderColor = ComicInnerBevel,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                Text(
                    text = "SIGNAL RADAR GUIDE",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = ComicGold,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Indoor Bluetooth finder • 100% offline, zero GPS",
                    style = MaterialTheme.typography.bodySmall,
                    color = ComicSteelBlueGray,
                )

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = ComicInnerBevel.copy(alpha = 0.7f))
                Spacer(modifier = Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    RadarMiniStepRow(
                        number = "1",
                        title = "Sweep 360° & watch Getting Closer",
                        body = "Your body absorbs 2.4 GHz Bluetooth waves. Stand still and rotate 360° slowly—walk in the direction where the % climbs and ▲ Getting Closer lights up.",
                    )
                    RadarMiniStepRow(
                        number = "2",
                        title = "Use PEAK & check open cases",
                        body = "Tap PEAK anytime to reset your high-water mark in a new room. Note that sealed charging cases usually turn off Bluetooth radios until opened.",
                    )
                    RadarMiniStepRow(
                        number = "3",
                        title = "Pinpoint with Ring Earbud",
                        body = "When a lost earbud is connected under a pillow, pocket, or seat, confirm nobody is wearing it and tap Ring Earbud to play a high-pitched chirp from the earbud.",
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    ComicActionButton(
                        onClick = onDismiss,
                        containerColor = ComicGold,
                        contentColor = OnComicGold,
                        cornerRadius = 12.dp,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = "Got It",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800, name = "Active Radar View (360dp)")
@Composable
private fun ComicActiveRadarPreview() {
    val sampleReading = RadarReadingState(
        status = RadarStatus.LIVE_SIGNAL,
        proximityPercent = 82,
        peakPercent = 88,
        smoothedRssiDbm = -53,
        zone = ProximityZone.HOT,
        trend = SignalTrend.GETTING_CLOSER,
        isTargetConnected = true,
        sourceLabel = "GATT",
    )
    com.example.bluetoothapp.ui.theme.BluetoothAppTheme {
        ComicRayBackground(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ComicActionButton(
                        onClick = {},
                        containerColor = ComicElevatedSlate,
                        contentColor = ComicPaperWhite,
                        cornerRadius = 12.dp,
                        shadowOffset = 2.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_action_back),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Galaxy Buds2 Pro",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = ComicPaperWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        RadarStatusBadgePill(status = sampleReading.status)
                    }
                    ComicActionButton(
                        onClick = {},
                        containerColor = ComicElevatedSlate,
                        contentColor = ComicGold,
                        cornerRadius = 12.dp,
                        shadowOffset = 2.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_action_help),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                ComicPanelCard(
                    modifier = Modifier.fillMaxWidth(),
                    innerBorderColor = ComicInnerBevel,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ComicRadarDial(
                            reading = sampleReading,
                            modifier = Modifier.size(220.dp),
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            ComicBadgePill(
                                text = "PEAK: 88% ↺",
                                containerColor = ComicChecklistInset,
                                contentColor = ComicGold,
                                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
                            )
                            RadarTrendPill(reading = sampleReading)
                        }
                    }
                }

                EarbudRingControlSection(
                    isTargetConnected = true,
                    isRinging = false,
                    mediaVolumePercent = 67,
                    onRingButtonClick = {},
                )

                RadarContextualGuidanceCard(
                    targetName = "Galaxy Buds2 Pro",
                    reading = sampleReading,
                    isPinging = false,
                    onScanAgainClick = {},
                )
            }
        }
    }
}
