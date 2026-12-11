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
import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.res.stringResource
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
    return RadarAudioEngine.isBluetoothAudioOutputType(type)
}

private fun queryLiveBluetoothAudioRoute(
    context: Context,
    macAddress: String,
): Boolean {
    return RadarAudioEngine.isTargetBluetoothAudioOutputActive(context, macAddress)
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

    return queryLiveBluetoothAudioRoute(context, macAddress)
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
    contentPadding: PaddingValues = PaddingValues(
        start = 16.dp,
        top = 12.dp,
        end = 16.dp,
        bottom = 110.dp,
    ),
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
            contentPadding = contentPadding,
        )
    } else {
        ActiveRadarTrackerView(
            target = resolvedLiveTarget,
            onRefreshParentDevices = onRefreshClick,
            onBackToPicker = { activeTargetSnapshot = null },
            onOpenGuideClick = { showGuideDialog = true },
            modifier = modifier,
            contentPadding = contentPadding,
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
    contentPadding: PaddingValues = PaddingValues(
        start = 16.dp,
        top = 12.dp,
        end = 16.dp,
        bottom = 110.dp,
    ),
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
        modifier = modifier
            .fillMaxSize()
            .consumeWindowInsets(contentPadding),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "radar_picker_header") {
            val howRadarWorksCd = stringResource(R.string.cd_how_radar_works)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.radar_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = ComicPaperWhite,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.radar_subtitle),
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
                        contentDescription = howRadarWorksCd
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
                            text = stringResource(R.string.nearby_permission_needed_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = ComicPaperWhite,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.radar_bt_permission_body),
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
                                text = stringResource(R.string.action_grant_permissions),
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
                            text = stringResource(R.string.radar_no_gear_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = ComicPaperWhite,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.radar_no_gear_body),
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
                                text = stringResource(R.string.action_refresh),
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
                    title = stringResource(R.string.section_connected_now),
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
                            text = stringResource(R.string.radar_no_connected_hint),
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
                        title = stringResource(R.string.section_previously_paired),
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
                            text = stringResource(R.string.radar_candidate_connected_status),
                            style = MaterialTheme.typography.bodySmall,
                            color = ComicEmerald,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.radar_candidate_disconnected_status),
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
                    text = if (candidate.isConnected) {
                        stringResource(R.string.radar_action_locate)
                    } else {
                        stringResource(R.string.radar_action_scan)
                    },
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
                text = stringResource(R.string.radar_quick_tips_header),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                color = ComicGold,
            )

            RadarMiniStepRow(
                number = "1",
                title = stringResource(R.string.radar_tip_1_title),
                body = stringResource(R.string.radar_tip_1_body),
            )
            RadarMiniStepRow(
                number = "2",
                title = stringResource(R.string.radar_tip_2_title),
                body = stringResource(R.string.radar_tip_2_body),
            )
            RadarMiniStepRow(
                number = "3",
                title = stringResource(R.string.radar_tip_3_title),
                body = stringResource(R.string.radar_tip_3_body),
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
    contentPadding: PaddingValues = PaddingValues(
        start = 16.dp,
        top = 12.dp,
        end = 16.dp,
        bottom = 110.dp,
    ),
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
    var liveIsAudioRouteReady by remember(target.macAddress) {
        mutableStateOf(
            queryLiveBluetoothAudioRoute(
                context = context,
                macAddress = target.macAddress,
            ),
        )
    }

    val latestTarget by rememberUpdatedState(target)
    val latestOnRefreshParentDevices by rememberUpdatedState(onRefreshParentDevices)
    val supportsAudioPing = target.category == "EARBUDS"
    val isTargetConnected = liveIsConnected
    val isTargetAudioRouteReady = supportsAudioPing && liveIsAudioRouteReady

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
            val audioRouteActive = queryLiveBluetoothAudioRoute(
                context = context,
                macAddress = target.macAddress,
            )
            if ((!connected || !audioRouteActive) && (isRinging || audioEngine.isPinging.value)) {
                isRinging = false
                audioEngine.stopRinging()
            }
            if (audioRouteActive) {
                showDisconnectedRingNotice = false
            }
            if (liveIsAudioRouteReady != audioRouteActive) {
                liveIsAudioRouteReady = audioRouteActive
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
                                audioEngine.stopRinging()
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
                    audioEngine.stopRinging()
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
        val audioRouteActive = queryLiveBluetoothAudioRoute(
            context = context,
            macAddress = target.macAddress,
        )
        if ((!verified || !audioRouteActive) && (isRinging || audioEngine.isPinging.value)) {
            isRinging = false
            audioEngine.stopRinging()
        }
        if (audioRouteActive) {
            showDisconnectedRingNotice = false
        }
        liveIsAudioRouteReady = audioRouteActive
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
                    liveIsAudioRouteReady = queryLiveBluetoothAudioRoute(
                        context = context,
                        macAddress = latestTarget.macAddress,
                    )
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
                    liveIsAudioRouteReady = queryLiveBluetoothAudioRoute(
                        context = context,
                        macAddress = latestTarget.macAddress,
                    )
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

    LaunchedEffect(isTargetAudioRouteReady) {
        if (isTargetAudioRouteReady) {
            showDisconnectedRingNotice = false
        } else if (isRinging || engineIsPinging) {
            isRinging = false
            audioEngine.stopRinging()
        }
    }

    if (supportsAudioPing && showSafetyDialog) {
        AudioPingSafetyDialog(
            deviceName = target.name,
            onDismiss = { showSafetyDialog = false },
            onConfirmStartRing = {
                showSafetyDialog = false
                val audioReadyNow = queryLiveBluetoothAudioRoute(
                    context = context,
                    macAddress = target.macAddress,
                )
                liveIsAudioRouteReady = audioReadyNow
                if (!audioReadyNow) {
                    showDisconnectedRingNotice = true
                    return@AudioPingSafetyDialog
                }
                refreshMediaVolumeState()
                audioEngine.startRinging(context, target.macAddress) {
                    isRinging = false
                }
                isRinging = audioEngine.isPinging.value
            },
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .consumeWindowInsets(contentPadding),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "active_radar_top_bar") {
            val backToListCd = stringResource(R.string.cd_back_to_device_list)
            val radarTipsCd = stringResource(R.string.cd_radar_tips_help)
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
                        contentDescription = backToListCd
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
                        contentDescription = radarTipsCd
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
                                stringResource(R.string.radar_ble_perm_unlock_title)
                            } else {
                                stringResource(R.string.radar_ble_perm_needed_title)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = ComicGold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isConnectedFallback) {
                                stringResource(R.string.radar_ble_perm_unlock_body, target.name)
                            } else {
                                stringResource(R.string.radar_ble_perm_needed_body, target.name)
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
                                text = stringResource(R.string.radar_action_allow_nearby_scan),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }
                }
            }
        }

        item(key = "active_radar_dial_card") {
            val peakResetCd = stringResource(R.string.cd_radar_peak_reset, readingState.peakPercent)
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
                                contentDescription = peakResetCd
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.radar_peak_label, readingState.peakPercent),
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

        if (supportsAudioPing) {
            item(key = "active_radar_ring_controls") {
                EarbudRingControlSection(
                    isTargetConnected = isTargetAudioRouteReady,
                    isRinging = isRinging,
                    mediaVolumePercent = mediaVolumePercent,
                    onRingButtonClick = {
                        if (isRinging) {
                            isRinging = false
                            audioEngine.stopRinging()
                        } else {
                            val audioReadyNow = queryLiveBluetoothAudioRoute(
                                context = context,
                                macAddress = target.macAddress,
                            )
                            liveIsAudioRouteReady = audioReadyNow
                            if (audioReadyNow) {
                                showDisconnectedRingNotice = false
                                showSafetyDialog = true
                            } else {
                                showDisconnectedRingNotice = true
                            }
                        }
                    },
                )
            }

            if (isMediaVolLow && (isTargetAudioRouteReady || isRinging)) {
                item(key = "low_media_volume_warning") {
                    ComicPanelCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = ComicOrangeContainer,
                        borderColor = ComicOrange,
                    ) {
                        Text(
                            text = if (mediaVolumePercent <= 0) {
                                stringResource(R.string.radar_low_volume_zero)
                            } else {
                                stringResource(R.string.radar_low_volume_percent, mediaVolumePercent)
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

            if (showDisconnectedRingNotice && !isTargetAudioRouteReady) {
                item(key = "disconnected_ring_tip") {
                    ComicPanelCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = ComicChecklistInset,
                        borderColor = ComicGold,
                    ) {
                        Text(
                            text = stringResource(R.string.radar_disconnected_ring_tip, target.name),
                            style = MaterialTheme.typography.bodySmall,
                            color = ComicPaperWhite,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                        )
                    }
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
    val (label, containerColor, contentColor) = when (reading.status) {
        RadarStatus.LIVE_SIGNAL -> when (reading.trend) {
            SignalTrend.GETTING_CLOSER -> Triple(
                stringResource(R.string.radar_trend_getting_closer),
                ComicEmerald,
                OnComicEmerald,
            )
            SignalTrend.MOVING_AWAY -> Triple(
                stringResource(R.string.radar_trend_moving_away),
                ComicOrange,
                OnComicOrange,
            )
            SignalTrend.STEADY, SignalTrend.NONE -> Triple(
                stringResource(R.string.radar_trend_holding_steady),
                ComicElevatedSlate,
                ComicSteelBlueGray,
            )
        }

        RadarStatus.SEARCHING -> Triple(
            stringResource(R.string.radar_trend_scanning),
            ComicElevatedSlate,
            ComicSteelBlueGray,
        )

        RadarStatus.CONNECTED_NO_RSSI -> Triple(
            stringResource(R.string.radar_trend_audio_only),
            ComicElevatedSlate,
            ComicSteelBlueGray,
        )

        RadarStatus.NO_SIGNAL -> Triple(
            stringResource(R.string.radar_trend_no_signal),
            ComicElevatedSlate,
            ComicSteelBlueGray,
        )

        RadarStatus.PERMISSION_REQUIRED,
        RadarStatus.BLUETOOTH_DISABLED,
        RadarStatus.IDLE,
        -> Triple(
            stringResource(R.string.radar_trend_standby),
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
                    isRinging -> stringResource(R.string.radar_ring_stop)
                    isTargetConnected -> stringResource(R.string.radar_ring_start_button)
                    else -> stringResource(R.string.radar_ring_connect_first)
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
                    stringResource(R.string.radar_ring_hint_connected)
                } else {
                    stringResource(R.string.radar_ring_hint_disconnected)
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
                text = stringResource(R.string.radar_media_vol_badge, mediaVolumePercent),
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
    val (labelRes, bg, fg) = when (status) {
        RadarStatus.LIVE_SIGNAL -> Triple(R.string.radar_status_live_signal, ComicEmerald, OnComicEmerald)
        RadarStatus.SEARCHING -> Triple(R.string.radar_status_searching, ComicGold, OnComicGold)
        RadarStatus.CONNECTED_NO_RSSI -> Triple(R.string.radar_status_ring_ready, ComicOrange, OnComicOrange)
        RadarStatus.PERMISSION_REQUIRED -> Triple(R.string.radar_status_scan_locked, ComicGold, OnComicGold)
        RadarStatus.BLUETOOTH_DISABLED -> Triple(R.string.radar_status_bt_off, ComicCrimson, Color.White)
        RadarStatus.NO_SIGNAL -> Triple(R.string.radar_status_no_signal, ComicElevatedSlate, ComicSteelBlueGray)
        RadarStatus.IDLE -> Triple(R.string.radar_status_standby, ComicElevatedSlate, ComicSteelBlueGray)
    }

    ComicBadgePill(
        text = stringResource(labelRes),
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
                        text = if (showNumericReading) {
                            stringResource(R.string.radar_percent_value, reading.proximityPercent)
                        } else {
                            stringResource(R.string.radar_percent_placeholder)
                        },
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = ComicPaperWhite,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    ComicBadgePill(
                        text = stringResource(zoneBadgeLabelRes(reading)),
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

@StringRes
private fun zoneBadgeLabelRes(reading: RadarReadingState): Int {
    return when (reading.status) {
        RadarStatus.LIVE_SIGNAL -> when (reading.zone) {
            ProximityZone.COLD -> R.string.radar_zone_cold
            ProximityZone.WARM -> R.string.radar_zone_warm
            ProximityZone.HOT -> R.string.radar_zone_hot
            ProximityZone.RIGHT_HERE -> R.string.radar_zone_right_here
            ProximityZone.NONE -> R.string.radar_zone_signal
        }

        RadarStatus.SEARCHING -> R.string.radar_zone_scanning
        RadarStatus.CONNECTED_NO_RSSI -> R.string.radar_zone_audio_link
        RadarStatus.NO_SIGNAL -> R.string.radar_zone_out_of_range
        RadarStatus.PERMISSION_REQUIRED -> R.string.radar_zone_allow_scan
        RadarStatus.BLUETOOTH_DISABLED -> R.string.radar_zone_bt_off
        RadarStatus.IDLE -> R.string.radar_zone_idle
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
            stringResource(R.string.radar_guide_pinging_title) to
                stringResource(R.string.radar_guide_pinging_body, targetName)
        }

        reading.status == RadarStatus.LIVE_SIGNAL -> {
            when (reading.zone) {
                ProximityZone.COLD ->
                    stringResource(R.string.radar_guide_cold_title) to
                        stringResource(R.string.radar_guide_cold_body)

                ProximityZone.WARM ->
                    stringResource(R.string.radar_guide_warm_title) to
                        stringResource(R.string.radar_guide_warm_body)

                ProximityZone.HOT ->
                    stringResource(R.string.radar_guide_hot_title) to
                        stringResource(R.string.radar_guide_hot_body, targetName)

                ProximityZone.RIGHT_HERE ->
                    stringResource(R.string.radar_guide_right_here_title) to
                        stringResource(R.string.radar_guide_right_here_body, targetName)

                ProximityZone.NONE ->
                    stringResource(R.string.radar_guide_tracking_title) to
                        stringResource(R.string.radar_guide_tracking_body)
            }
        }

        reading.status == RadarStatus.CONNECTED_NO_RSSI -> {
            stringResource(R.string.radar_guide_classic_audio_title) to
                stringResource(R.string.radar_guide_classic_audio_body, targetName)
        }

        reading.status == RadarStatus.SEARCHING -> {
            stringResource(R.string.radar_guide_searching_title) to
                stringResource(R.string.radar_guide_searching_body)
        }

        reading.status == RadarStatus.NO_SIGNAL -> {
            if (reading.sourceLabel == SignalRadarEngine.SOURCE_ANDROID_11_ZERO_GPS) {
                stringResource(R.string.radar_guide_android11_title) to
                    stringResource(R.string.radar_guide_android11_body)
            } else {
                stringResource(R.string.radar_guide_no_signal_title) to
                    stringResource(R.string.radar_guide_no_signal_body, targetName)
            }
        }

        reading.status == RadarStatus.BLUETOOTH_DISABLED -> {
            stringResource(R.string.radar_guide_bt_off_title) to
                stringResource(R.string.radar_guide_bt_off_body)
        }

        reading.status == RadarStatus.PERMISSION_REQUIRED -> {
            stringResource(R.string.radar_guide_perm_needed_title) to
                stringResource(R.string.radar_guide_perm_needed_body)
        }

        else -> {
            stringResource(R.string.radar_guide_ready_title) to
                stringResource(R.string.radar_guide_ready_body)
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

            val showScanAgain = (reading.status == RadarStatus.CONNECTED_NO_RSSI) ||
                ((reading.status == RadarStatus.NO_SIGNAL) &&
                    (reading.sourceLabel != SignalRadarEngine.SOURCE_ANDROID_11_ZERO_GPS))

            if (showScanAgain) {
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
                        text = stringResource(R.string.radar_action_scan_again),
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
                    .verticalScroll(rememberScrollState())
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
                            text = stringResource(R.string.radar_safety_dialog_title),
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
                    text = stringResource(R.string.radar_safety_dialog_warning),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = ComicPaperWhite,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.radar_safety_dialog_body, deviceName),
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
                            text = stringResource(R.string.action_cancel),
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
                            text = stringResource(R.string.radar_safety_start_ringing),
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
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            ) {
                Text(
                    text = stringResource(R.string.radar_help_dialog_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = ComicGold,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.radar_help_dialog_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = ComicSteelBlueGray,
                )

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = ComicInnerBevel.copy(alpha = 0.7f))
                Spacer(modifier = Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    RadarMiniStepRow(
                        number = "1",
                        title = stringResource(R.string.radar_help_step_1_title),
                        body = stringResource(R.string.radar_help_step_1_body),
                    )
                    RadarMiniStepRow(
                        number = "2",
                        title = stringResource(R.string.radar_help_step_2_title),
                        body = stringResource(R.string.radar_help_step_2_body),
                    )
                    RadarMiniStepRow(
                        number = "3",
                        title = stringResource(R.string.radar_help_step_3_title),
                        body = stringResource(R.string.radar_help_step_3_body),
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
                            text = stringResource(R.string.action_got_it),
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
                                text = "${stringResource(R.string.radar_peak_label, 88)} ↺",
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
