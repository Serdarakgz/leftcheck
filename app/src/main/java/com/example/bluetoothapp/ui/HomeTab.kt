package com.example.bluetoothapp.ui

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.bluetoothapp.ActiveSessionUi
import com.example.bluetoothapp.DeviceAlertProfileStore
import com.example.bluetoothapp.MonitoredDevice
import com.example.bluetoothapp.PairedDeviceInfo
import com.example.bluetoothapp.R
import com.example.bluetoothapp.ui.theme.ComicChecklistInset
import com.example.bluetoothapp.ui.theme.ComicCrimson
import com.example.bluetoothapp.ui.theme.ComicCrimsonContainer
import com.example.bluetoothapp.ui.theme.ComicElevatedSlate
import com.example.bluetoothapp.ui.theme.ComicEmerald
import com.example.bluetoothapp.ui.theme.ComicGold
import com.example.bluetoothapp.ui.theme.ComicInkOutline
import com.example.bluetoothapp.ui.theme.ComicInnerBevel
import com.example.bluetoothapp.ui.theme.ComicOrange
import com.example.bluetoothapp.ui.theme.ComicOrangeContainer
import com.example.bluetoothapp.ui.theme.ComicPanelSurface
import com.example.bluetoothapp.ui.theme.ComicPaperWhite
import com.example.bluetoothapp.ui.theme.ComicStandbyBadgeSlate
import com.example.bluetoothapp.ui.theme.ComicSteelBlueGray
import com.example.bluetoothapp.ui.theme.OnComicEmerald
import com.example.bluetoothapp.ui.theme.OnComicGold
import com.example.bluetoothapp.ui.theme.OnComicOrange
import java.util.Locale

// Set to false before Google Play release to hide temporary field-testing controls.
private const val SHOW_DEBUG_CONTROLS = false

private data class ProtectedGearItemUi(
    val monitored: MonitoredDevice,
    val displayName: String,
    val isConnected: Boolean,
    val isActivelyWatching: Boolean,
)

@Composable
fun HomeTab(
    pairedDevices: List<PairedDeviceInfo>,
    monitoredDevices: List<MonitoredDevice>,
    activeSessions: Map<String, ActiveSessionUi>,
    hasAllRequiredPermissions: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    batteryTipDismissed: Boolean,
    onDismissBatteryTip: () -> Unit,
    onRequestPermissionClick: () -> Unit,
    onOpenBatterySettingsClick: () -> Unit,
    onNavigateToAddDevice: () -> Unit,
    onDisarmDevice: (MonitoredDevice) -> Unit,
    onSelectCategory: (MonitoredDevice, String) -> Unit,
    onEditCarChecklist: (MonitoredDevice, String) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(
        start = 16.dp,
        top = 12.dp,
        end = 16.dp,
        bottom = 110.dp,
    ),
    alertLevels: Map<String, Int> = emptyMap(),
    onAlertLevelChange: (String, Int) -> Unit = { _, _ -> },
    onOpenLogsClick: () -> Unit = {},
    onRefreshClick: () -> Unit = {},
) {
    var alertProfileDialogMac by remember { mutableStateOf<String?>(null) }
    val pairedByMac = remember(pairedDevices) {
        pairedDevices.associateBy { it.macAddress }
    }
    val protectedGear = remember(monitoredDevices, pairedByMac, activeSessions) {
        monitoredDevices
            .filter { it.isMonitored }
            .map { monitored ->
                val pairedInfo = pairedByMac[monitored.macAddress]
                ProtectedGearItemUi(
                    monitored = monitored,
                    displayName = pairedInfo?.name ?: monitored.deviceName,
                    isConnected = pairedInfo?.isConnected == true,
                    isActivelyWatching = activeSessions.containsKey(monitored.macAddress),
                )
            }
            .sortedWith(
                compareByDescending<ProtectedGearItemUi> { it.isActivelyWatching }
                    .thenByDescending { it.isConnected }
                    .thenBy { it.displayName.lowercase() },
            )
    }

    val dialogGearItem = alertProfileDialogMac?.let { targetMac ->
        protectedGear.firstOrNull { it.monitored.macAddress == targetMac }
    }
    if (dialogGearItem != null) {
        val normalizedMac = dialogGearItem.monitored.macAddress.trim().uppercase(Locale.US)
        val currentLevel = (alertLevels[normalizedMac] ?: DeviceAlertProfileStore.LEVEL_STANDARD)
            .coerceIn(DeviceAlertProfileStore.LEVEL_STANDARD, DeviceAlertProfileStore.LEVEL_STRICT)

        DeviceAlertProfileDialog(
            deviceName = dialogGearItem.displayName,
            deviceType = dialogGearItem.monitored.deviceType,
            selectedLevel = currentLevel,
            onSelectLevel = { level ->
                onAlertLevelChange(dialogGearItem.monitored.macAddress, level)
            },
            onDismiss = { alertProfileDialogMac = null },
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .consumeWindowInsets(contentPadding),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "hero_comic_status_panel") {
            ComicHeroStatusPanel(
                hasAllRequiredPermissions = hasAllRequiredPermissions,
                activeSessions = activeSessions,
                protectedCount = protectedGear.size,
            )
        }

        if (SHOW_DEBUG_CONTROLS || protectedGear.isNotEmpty()) {
            item(key = "home_quick_action_row") {
                HomeQuickActionRow(
                    showDebugControls = SHOW_DEBUG_CONTROLS,
                    onOpenLogsClick = onOpenLogsClick,
                    onRefreshClick = onRefreshClick,
                    onAddDeviceClick = onNavigateToAddDevice,
                )
            }
        }

        if (!hasAllRequiredPermissions) {
            item(key = "missing_permissions_guidance") {
                MissingPermissionsComicCard(
                    onGrantPermissionsClick = onRequestPermissionClick,
                )
            }
        } else if (!isIgnoringBatteryOptimizations && !batteryTipDismissed) {
            item(key = "battery_optimization_guidance") {
                BatteryOptimizationComicCard(
                    onOpenBatterySettingsClick = onOpenBatterySettingsClick,
                    onDismissClick = onDismissBatteryTip,
                )
            }
        }

        if (protectedGear.isEmpty()) {
            item(key = "empty_home_state") {
                EmptyProtectedGearComicCard(
                    onAddDeviceClick = onNavigateToAddDevice,
                )
            }
        } else {
            item(key = "protected_section_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, start = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.home_section_protected_gear),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = ComicSteelBlueGray,
                    )
                    ComicBadgePill(
                        text = stringResource(R.string.home_section_armed_count, protectedGear.size),
                        containerColor = ComicGold,
                        contentColor = OnComicGold,
                    )
                }
            }

            items(
                items = protectedGear,
                key = { it.monitored.macAddress },
            ) { item ->
                val normalizedMac = item.monitored.macAddress.trim().uppercase(Locale.US)
                val deviceLevel = (alertLevels[normalizedMac] ?: DeviceAlertProfileStore.LEVEL_STANDARD)
                    .coerceIn(
                        DeviceAlertProfileStore.LEVEL_STANDARD,
                        DeviceAlertProfileStore.LEVEL_STRICT,
                    )

                ProtectedGearComicCard(
                    item = item,
                    alertLevel = deviceLevel,
                    onOpenAlertProfile = { alertProfileDialogMac = item.monitored.macAddress },
                    onDisarm = { onDisarmDevice(item.monitored) },
                    onSelectCategory = { newType ->
                        onSelectCategory(item.monitored, newType)
                    },
                    onEditCarChecklist = {
                        onEditCarChecklist(item.monitored, item.displayName)
                    },
                )
            }
        }
    }
}

private enum class HeroPanelState {
    MISSING_PERMISSIONS,
    ACTIVE_WATCH,
    READY,
}

@Composable
private fun ComicHeroStatusPanel(
    hasAllRequiredPermissions: Boolean,
    activeSessions: Map<String, ActiveSessionUi>,
    protectedCount: Int,
    modifier: Modifier = Modifier,
) {
    val state = when {
        !hasAllRequiredPermissions -> HeroPanelState.MISSING_PERMISSIONS
        activeSessions.isNotEmpty() -> HeroPanelState.ACTIVE_WATCH
        else -> HeroPanelState.READY
    }

    val panelContainer by animateColorAsState(
        targetValue = when (state) {
            HeroPanelState.MISSING_PERMISSIONS -> ComicCrimsonContainer
            HeroPanelState.ACTIVE_WATCH -> ComicOrangeContainer
            HeroPanelState.READY -> ComicPanelSurface
        },
        animationSpec = tween(durationMillis = 260),
        label = "heroPanelBg",
    )

    val panelBorder by animateColorAsState(
        targetValue = when (state) {
            HeroPanelState.MISSING_PERMISSIONS -> ComicCrimson
            HeroPanelState.ACTIVE_WATCH -> ComicGold
            HeroPanelState.READY -> ComicInkOutline
        },
        animationSpec = tween(durationMillis = 260),
        label = "heroPanelBorder",
    )

    ComicPanelCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = panelContainer,
        borderColor = panelBorder,
        innerBorderColor = if (state == HeroPanelState.READY) ComicInnerBevel else null,
    ) {
        when (state) {
            HeroPanelState.MISSING_PERMISSIONS -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                ) {
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .fillMaxHeight()
                            .background(ComicCrimson),
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ComicHeroShieldBadge(
                            iconRes = R.drawable.ic_shield_alert,
                            badgeFill = ComicCrimson,
                            iconTint = Color.White,
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.home_hero_setup_incomplete_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = ComicPaperWhite,
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = stringResource(R.string.home_hero_setup_incomplete_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = ComicPaperWhite.copy(alpha = 0.88f),
                            )
                        }
                    }
                }
            }

            HeroPanelState.ACTIVE_WATCH -> {
                val activeNames = activeSessions.values.joinToString(", ") { it.deviceName }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ComicRadarPulse(
                        coreColor = ComicGold,
                        ringColor = ComicOrange,
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.home_hero_active_watch_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = ComicGold,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = stringResource(R.string.home_hero_active_watch_body, activeNames),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = ComicPaperWhite,
                        )
                    }
                }
            }

            HeroPanelState.READY -> {
                val watchHeadline = when (protectedCount) {
                    0 -> stringResource(R.string.home_hero_watch_count_zero)
                    1 -> stringResource(R.string.home_hero_watch_count_one)
                    else -> stringResource(R.string.home_hero_watch_count_many, protectedCount)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ComicHeroShieldBadge(
                        iconRes = R.drawable.ic_shield_check,
                        badgeFill = ComicGold,
                        iconTint = OnComicGold,
                    )

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(
                                        color = ComicEmerald,
                                        shape = CircleShape,
                                    ),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.home_hero_protection_active_badge),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = ComicEmerald,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(modifier = Modifier.height(5.dp))

                        Text(
                            text = watchHeadline,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = ComicPaperWhite,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeQuickActionRow(
    showDebugControls: Boolean,
    onOpenLogsClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onAddDeviceClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showDebugControls) {
            ComicActionButton(
                onClick = onOpenLogsClick,
                containerColor = ComicElevatedSlate,
                contentColor = ComicPaperWhite,
                cornerRadius = 50.dp,
                shadowOffset = 2.dp,
                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 7.dp),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_action_logs),
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.action_logs),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            ComicActionButton(
                onClick = onRefreshClick,
                containerColor = ComicElevatedSlate,
                contentColor = ComicGold,
                cornerRadius = 50.dp,
                shadowOffset = 2.dp,
                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 7.dp),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_action_refresh),
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.action_refresh),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        ComicActionButton(
            onClick = onAddDeviceClick,
            containerColor = ComicGold,
            contentColor = OnComicGold,
            cornerRadius = 50.dp,
            shadowOffset = 2.dp,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_nav_add),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = stringResource(R.string.action_add_device),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun ComicHeroShieldBadge(
    iconRes: Int,
    badgeFill: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
) {
    val corner = 14.dp
    val shadow = 2.dp
    Surface(
        modifier = modifier
            .padding(end = shadow, bottom = shadow)
            .drawBehind {
                val offsetPx = shadow.toPx()
                val radiusPx = corner.toPx().coerceAtMost(size.minDimension / 2f)
                drawRoundRect(
                    color = ComicInkOutline,
                    topLeft = Offset(offsetPx, offsetPx),
                    size = Size(size.width, size.height),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                )
            }
            .size(48.dp),
        shape = RoundedCornerShape(corner),
        color = badgeFill,
        border = BorderStroke(2.dp, ComicInkOutline),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(25.dp),
            )
        }
    }
}

@Composable
private fun ComicRadarPulse(
    coreColor: Color,
    ringColor: Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "comicRadar")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "comicRadarWave",
    )
    Canvas(modifier = modifier.size(46.dp)) {
        val maxRadius = size.minDimension / 2f
        val secondWave = (progress + 0.5f) % 1f
        drawCircle(
            color = ringColor.copy(alpha = (1f - progress) * 0.70f),
            radius = maxRadius * (0.25f + (0.75f * progress)),
            style = Stroke(width = 2.4.dp.toPx()),
        )
        drawCircle(
            color = coreColor.copy(alpha = (1f - secondWave) * 0.70f),
            radius = maxRadius * (0.25f + (0.75f * secondWave)),
            style = Stroke(width = 2.4.dp.toPx()),
        )
        drawCircle(
            color = ComicInkOutline,
            radius = maxRadius * 0.28f,
        )
        drawCircle(
            color = coreColor,
            radius = maxRadius * 0.21f,
        )
    }
}

@Composable
private fun MissingPermissionsComicCard(
    onGrantPermissionsClick: () -> Unit,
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
        ) {
            Text(
                text = stringResource(R.string.home_permissions_card_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = ComicPaperWhite,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.home_permissions_card_body),
                style = MaterialTheme.typography.bodySmall,
                color = ComicSteelBlueGray,
            )
            Spacer(modifier = Modifier.height(12.dp))
            ComicActionButton(
                onClick = onGrantPermissionsClick,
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

@Composable
private fun BatteryOptimizationComicCard(
    onOpenBatterySettingsClick: () -> Unit,
    onDismissClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dismissBatteryTipCd = stringResource(R.string.cd_dismiss_battery_tip)

    ComicPanelCard(
        modifier = modifier.fillMaxWidth(),
        innerBorderColor = ComicInnerBevel,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = stringResource(R.string.home_battery_tip_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = ComicSteelBlueGray,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 8.dp),
                )
                IconButton(
                    onClick = onDismissClick,
                    modifier = Modifier
                        .size(34.dp)
                        .semantics { contentDescription = dismissBatteryTipCd },
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_action_close),
                        contentDescription = null,
                        tint = ComicSteelBlueGray,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            ComicActionButton(
                onClick = onOpenBatterySettingsClick,
                containerColor = ComicElevatedSlate,
                contentColor = ComicPaperWhite,
                cornerRadius = 11.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_battery_settings_button),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
    }
}

@Composable
private fun EmptyProtectedGearComicCard(
    onAddDeviceClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ComicPanelCard(
        modifier = modifier.fillMaxWidth(),
        innerBorderColor = ComicInnerBevel,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ComicHeroShieldBadge(
                iconRes = R.drawable.ic_shield_check,
                badgeFill = ComicGold,
                iconTint = OnComicGold,
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.home_empty_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = ComicPaperWhite,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.home_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = ComicSteelBlueGray,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(20.dp))

            ComicActionButton(
                onClick = onAddDeviceClick,
                containerColor = ComicGold,
                contentColor = OnComicGold,
                cornerRadius = 15.dp,
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_nav_add),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_add_device),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
    }
}

@Composable
private fun ProtectedGearComicCard(
    item: ProtectedGearItemUi,
    alertLevel: Int,
    onOpenAlertProfile: () -> Unit,
    onDisarm: () -> Unit,
    onSelectCategory: (String) -> Unit,
    onEditCarChecklist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedType = item.monitored.deviceType

    ComicPanelCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = if (item.isActivelyWatching) ComicGold else ComicInkOutline,
        innerBorderColor = if (item.isActivelyWatching) null else ComicInnerBevel,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ComicGearIconBadge(
                    deviceType = selectedType,
                    isHighlightedGold = true,
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                ) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = ComicPaperWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    ComicDeviceStatusPill(
                        isActivelyWatching = item.isActivelyWatching,
                        isConnected = item.isConnected,
                    )
                }

                ComicLevelBadgeButton(
                    level = alertLevel,
                    onClick = onOpenAlertProfile,
                )

                Spacer(modifier = Modifier.width(8.dp))

                Switch(
                    checked = true,
                    onCheckedChange = { isChecked ->
                        if (!isChecked) onDisarm()
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = OnComicGold,
                        checkedTrackColor = ComicGold,
                        checkedBorderColor = ComicInkOutline,
                        uncheckedThumbColor = ComicSteelBlueGray,
                        uncheckedTrackColor = ComicStandbyBadgeSlate,
                        uncheckedBorderColor = ComicInkOutline,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(
                thickness = 1.dp,
                color = ComicInnerBevel.copy(alpha = 0.75f),
            )
            Spacer(modifier = Modifier.height(12.dp))

            // 4-Column Comic Category Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GEAR_CATEGORY_OPTIONS.forEach { option ->
                    ComicCategoryTile(
                        option = option,
                        selected = selectedType == option.key,
                        onClick = { onSelectCategory(option.key) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = protectionModeLabel(selectedType),
                style = MaterialTheme.typography.bodySmall,
                color = ComicSteelBlueGray,
            )

            if (selectedType == "CAR") {
                Spacer(modifier = Modifier.height(12.dp))
                val checklistText = item.monitored.customChecklist?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.default_car_checklist)

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = ComicChecklistInset,
                    border = BorderStroke(1.5.dp, ComicInkOutline),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.home_car_exit_checklist_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = ComicGold,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = checklistText,
                                style = MaterialTheme.typography.bodySmall,
                                color = ComicPaperWhite,
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        ComicActionButton(
                            onClick = onEditCarChecklist,
                            containerColor = ComicElevatedSlate,
                            contentColor = ComicGold,
                            cornerRadius = 10.dp,
                            shadowOffset = 2.dp,
                            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 7.dp),
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_action_edit),
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.action_edit),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComicDeviceStatusPill(
    isActivelyWatching: Boolean,
    isConnected: Boolean,
    modifier: Modifier = Modifier,
) {
    when {
        isActivelyWatching -> {
            ComicBadgePill(
                text = stringResource(R.string.device_status_watching),
                containerColor = ComicCrimson,
                contentColor = Color.White,
                leadingDotColor = ComicGold,
                modifier = modifier,
            )
        }

        isConnected -> {
            ComicBadgePill(
                text = stringResource(R.string.device_status_connected),
                containerColor = ComicEmerald,
                contentColor = OnComicEmerald,
                leadingDotColor = OnComicEmerald,
                modifier = modifier,
            )
        }

        else -> {
            ComicBadgePill(
                text = stringResource(R.string.device_status_armed),
                containerColor = ComicElevatedSlate,
                contentColor = ComicSteelBlueGray,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun ComicCategoryTile(
    option: GearCategoryOption,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) ComicGold else ComicElevatedSlate,
        animationSpec = tween(durationMillis = 180),
        label = "comicCatBg",
    )
    val contentTint by animateColorAsState(
        targetValue = if (selected) OnComicGold else ComicPaperWhite,
        animationSpec = tween(durationMillis = 180),
        label = "comicCatFg",
    )

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.5.dp, ComicInkOutline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painter = painterResource(id = option.iconRes),
                contentDescription = null,
                tint = contentTint,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = stringResource(option.labelRes),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = contentTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ComicLevelBadgeButton(
    level: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clamped = level.coerceIn(
        DeviceAlertProfileStore.LEVEL_STANDARD,
        DeviceAlertProfileStore.LEVEL_STRICT,
    )
    val (fillColor, textColor) = levelBadgeColors(clamped)
    val corner = 10.dp
    val shadow = 2.dp
    val levelCd = stringResource(R.string.cd_alert_intensity_level, clamped)

    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        Surface(
            onClick = onClick,
            modifier = modifier
                .padding(end = shadow, bottom = shadow)
                .drawBehind {
                    val offsetPx = shadow.toPx()
                    val radiusPx = corner.toPx().coerceAtMost(size.minDimension / 2f)
                    drawRoundRect(
                        color = ComicInkOutline,
                        topLeft = Offset(offsetPx, offsetPx),
                        size = Size(size.width, size.height),
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                    )
                }
                .semantics {
                    contentDescription = levelCd
                },
            shape = RoundedCornerShape(corner),
            color = fillColor,
            contentColor = textColor,
            border = BorderStroke(1.5.dp, ComicInkOutline),
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.alert_level_badge_short, clamped),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = textColor,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

private fun levelBadgeColors(level: Int): Pair<Color, Color> {
    return when (level) {
        DeviceAlertProfileStore.LEVEL_MODERATE -> ComicOrange to OnComicOrange
        DeviceAlertProfileStore.LEVEL_STRICT -> ComicCrimson to Color.White
        else -> ComicElevatedSlate to ComicPaperWhite
    }
}

@StringRes
private fun baseDistancePhraseResForType(deviceType: String): Int {
    return when (deviceType) {
        "CAR" -> R.string.alert_distance_phrase_car
        "WATCH" -> R.string.alert_distance_phrase_watch
        else -> R.string.alert_distance_phrase_default
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeviceAlertProfileDialog(
    deviceName: String,
    deviceType: String,
    selectedLevel: Int,
    onSelectLevel: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val basePhrase = stringResource(baseDistancePhraseResForType(deviceType))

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
                    text = stringResource(R.string.alert_profile_dialog_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = ComicGold,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.alert_profile_dialog_subtitle, deviceName),
                    style = MaterialTheme.typography.bodySmall,
                    color = ComicSteelBlueGray,
                )

                Spacer(modifier = Modifier.height(14.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AlertProfileOptionRow(
                        level = DeviceAlertProfileStore.LEVEL_STANDARD,
                        title = stringResource(R.string.alert_level_1_title),
                        description = stringResource(R.string.alert_level_1_desc, basePhrase),
                        selected = selectedLevel == DeviceAlertProfileStore.LEVEL_STANDARD,
                        onClick = { onSelectLevel(DeviceAlertProfileStore.LEVEL_STANDARD) },
                    )
                    AlertProfileOptionRow(
                        level = DeviceAlertProfileStore.LEVEL_MODERATE,
                        title = stringResource(R.string.alert_level_2_title),
                        description = stringResource(R.string.alert_level_2_desc, basePhrase),
                        selected = selectedLevel == DeviceAlertProfileStore.LEVEL_MODERATE,
                        onClick = { onSelectLevel(DeviceAlertProfileStore.LEVEL_MODERATE) },
                    )
                    AlertProfileOptionRow(
                        level = DeviceAlertProfileStore.LEVEL_STRICT,
                        title = stringResource(R.string.alert_level_3_title),
                        description = if (deviceType == "CAR") {
                            stringResource(R.string.alert_level_3_desc_car, basePhrase)
                        } else {
                            stringResource(R.string.alert_level_3_desc_default, basePhrase)
                        },
                        selected = selectedLevel == DeviceAlertProfileStore.LEVEL_STRICT,
                        onClick = { onSelectLevel(DeviceAlertProfileStore.LEVEL_STRICT) },
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ComicActionButton(
                        onClick = onDismiss,
                        containerColor = ComicGold,
                        contentColor = OnComicGold,
                        cornerRadius = 12.dp,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_done),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertProfileOptionRow(
    level: Int,
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (badgeFill, badgeText) = levelBadgeColors(level)
    val rowBackground by animateColorAsState(
        targetValue = if (selected) ComicElevatedSlate else ComicChecklistInset,
        animationSpec = tween(durationMillis = 160),
        label = "alertProfileRowBg",
    )
    val rowBorder by animateColorAsState(
        targetValue = if (selected) ComicGold else ComicInkOutline,
        animationSpec = tween(durationMillis = 160),
        label = "alertProfileRowBorder",
    )

    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = rowBackground,
        border = BorderStroke(if (selected) 2.dp else 1.5.dp, rowBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeFill,
                        contentColor = badgeText,
                        border = BorderStroke(1.5.dp, ComicInkOutline),
                    ) {
                        Text(
                            text = stringResource(R.string.alert_level_badge_short, level),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = badgeText,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(9.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (selected) ComicGold else ComicPaperWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (selected) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        modifier = Modifier.size(22.dp),
                        shape = CircleShape,
                        color = ComicGold,
                        contentColor = OnComicGold,
                        border = BorderStroke(1.5.dp, ComicInkOutline),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_action_check),
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = ComicSteelBlueGray,
            )
        }
    }
}
