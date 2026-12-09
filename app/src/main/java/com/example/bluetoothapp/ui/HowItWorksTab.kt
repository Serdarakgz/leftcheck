package com.example.bluetoothapp.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.bluetoothapp.R
import com.example.bluetoothapp.ui.theme.ComicCrimson
import com.example.bluetoothapp.ui.theme.ComicElevatedSlate
import com.example.bluetoothapp.ui.theme.ComicEmerald
import com.example.bluetoothapp.ui.theme.ComicGold
import com.example.bluetoothapp.ui.theme.ComicInkOutline
import com.example.bluetoothapp.ui.theme.ComicInnerBevel
import com.example.bluetoothapp.ui.theme.ComicOrange
import com.example.bluetoothapp.ui.theme.ComicPanelSurface
import com.example.bluetoothapp.ui.theme.ComicPaperWhite
import com.example.bluetoothapp.ui.theme.ComicSteelBlueGray
import com.example.bluetoothapp.ui.theme.OnComicGold
import com.example.bluetoothapp.ui.theme.OnComicOrange

@Composable
fun HowItWorksTab(
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 12.dp,
            end = 16.dp,
            bottom = 108.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "guide_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
            ) {
                Text(
                    text = "How It Works",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = ComicPaperWhite,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "Simple, offline protection that alerts you before you leave your gear behind.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ComicSteelBlueGray,
                )
            }
        }

        item(key = "guide_step_1") {
            ComicGuideStepCard(
                stepNumber = "1",
                title = "Silent Disconnect Watch",
                body = "The moment your earbuds, watch, or car Bluetooth disconnects, LeftCheck quietly starts watching—no annoying alarm right at your desk.",
            )
        }

        item(key = "guide_step_2") {
            ComicGuideStepCard(
                stepNumber = "2",
                title = "Walking Check • Zero GPS",
                body = "Without using GPS or internet, LeftCheck senses whether you actually walk away after disconnecting rather than just setting an item down.",
            )
        }

        item(key = "guide_step_3_profiles") {
            ComicDistanceProfilesCard()
        }

        item(key = "guide_alert_intensity_levels") {
            ComicAlertIntensityLevelsCard()
        }

        item(key = "guide_step_4") {
            ComicGuideStepCard(
                stepNumber = "4",
                title = "Transit & Auto-Reconnect Smarts",
                body = "False alerts pause while you ride in a bus or train, watching stops the instant your device reconnects, and unanswered checks escalate automatically if you drive away.",
            )
        }

        item(key = "guide_step_5_radar") {
            ComicGuideStepCard(
                stepNumber = "5",
                title = "Signal Radar & Audio Ping",
                body = "Dropped an earbud or watch nearby? Open the Radar tab to track live signal strength and peak direction—or play a safety-confirmed finder tone through connected earbuds to pinpoint them by sound.",
            )
        }

        item(key = "guide_privacy_battery_summary") {
            ComicPrivacyBatterySummaryCard()
        }
    }
}

@Composable
private fun ComicGuideStepCard(
    stepNumber: String,
    title: String,
    body: String,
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
            ComicStepHeaderRow(
                stepNumber = stepNumber,
                title = title,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = ComicSteelBlueGray,
            )
        }
    }
}

@Composable
private fun ComicDistanceProfilesCard(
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
            ComicStepHeaderRow(
                stepNumber = "3",
                title = "Tailored Distance Alerts",
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Each gear type uses a walking distance tuned to real life:",
                style = MaterialTheme.typography.bodyMedium,
                color = ComicSteelBlueGray,
            )

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DistanceProfileRow(
                    iconRes = R.drawable.ic_gear_car,
                    title = "Car (Instant on disconnect)",
                    description = "Sends your exit checklist reminder (wallet, bag, charger) the moment your car Bluetooth disconnects—no walking delay.",
                )
                DistanceProfileRow(
                    iconRes = R.drawable.ic_gear_earbuds,
                    title = "Earbuds & Gear (~15 m / ~90 m)",
                    description = "Sends a gentle silent check with a 'With Me' button at ~15 m, followed by an urgent vibrating alert if you keep walking to ~90 m.",
                )
                DistanceProfileRow(
                    iconRes = R.drawable.ic_gear_watch,
                    title = "Smartwatch (~20 m / ~95 m)",
                    description = "Gives wider indoor tolerance so leaving your watch on a charger in another room won't trigger false alerts.",
                )
            }
        }
    }
}

@Composable
private fun DistanceProfileRow(
    @DrawableRes iconRes: Int,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = ComicElevatedSlate,
        border = BorderStroke(1.dp, ComicInkOutline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Surface(
                modifier = Modifier.size(38.dp),
                shape = RoundedCornerShape(11.dp),
                color = ComicPanelSurface,
                border = BorderStroke(1.5.dp, ComicInkOutline),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(id = iconRes),
                        contentDescription = null,
                        tint = ComicGold,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = ComicPaperWhite,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = ComicSteelBlueGray,
                )
            }
        }
    }
}

@Composable
private fun ComicAlertIntensityLevelsCard(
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
                text = "Alert Intensity Levels (Lv.1 – Lv.3)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = ComicPaperWhite,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Tap the Lv.1–Lv.3 badge on any protected device card on Home to set its vibration strength:",
                style = MaterialTheme.typography.bodyMedium,
                color = ComicSteelBlueGray,
            )

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IntensityLevelGuideRow(
                    badgeLabel = "Lv.1",
                    badgeFill = ComicPanelSurface,
                    badgeTextColor = ComicPaperWhite,
                    title = "Lv.1 • Standard",
                    description = "1 strong vibration pulse on urgent alert — built for normal everyday carry.",
                )
                IntensityLevelGuideRow(
                    badgeLabel = "Lv.2",
                    badgeFill = ComicOrange,
                    badgeTextColor = OnComicOrange,
                    title = "Lv.2 • Moderate",
                    description = "2 strong vibration pulses on urgent alert — easier to feel through coats or jeans.",
                )
                IntensityLevelGuideRow(
                    badgeLabel = "Lv.3",
                    badgeFill = ComicCrimson,
                    badgeTextColor = Color.White,
                    title = "Lv.3 • Strict",
                    description = "3 strong vibration pulses + an extra 'Everything with you?' check ~220 m later for extra peace of mind.",
                )
            }
        }
    }
}

@Composable
private fun IntensityLevelGuideRow(
    badgeLabel: String,
    badgeFill: Color,
    badgeTextColor: Color,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = ComicElevatedSlate,
        border = BorderStroke(1.dp, ComicInkOutline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = badgeFill,
                contentColor = badgeTextColor,
                border = BorderStroke(1.5.dp, ComicInkOutline),
            ) {
                Text(
                    text = badgeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = badgeTextColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = ComicPaperWhite,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = ComicSteelBlueGray,
                )
            }
        }
    }
}

@Composable
private fun ComicPrivacyBatterySummaryCard(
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ComicBadgePill(
                    text = "100% Offline",
                    containerColor = ComicElevatedSlate,
                    contentColor = ComicPaperWhite,
                    leadingDotColor = ComicEmerald,
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp),
                )
                ComicBadgePill(
                    text = "No GPS",
                    containerColor = ComicElevatedSlate,
                    contentColor = ComicPaperWhite,
                    leadingDotColor = ComicGold,
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp),
                )
                ComicBadgePill(
                    text = "Low Battery",
                    containerColor = ComicElevatedSlate,
                    contentColor = ComicPaperWhite,
                    leadingDotColor = ComicOrange,
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_shield_check),
                    contentDescription = null,
                    tint = ComicEmerald,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "LeftCheck stays completely idle until a protected Bluetooth device disconnects, keeping battery use minimal and all data on your phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ComicPaperWhite,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ComicStepHeaderRow(
    stepNumber: String,
    title: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ComicStepNumberBadge(stepNumber = stepNumber)
        Spacer(modifier = Modifier.width(11.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = ComicPaperWhite,
        )
    }
}

@Composable
private fun ComicStepNumberBadge(
    stepNumber: String,
    modifier: Modifier = Modifier,
) {
    val shadow = 2.dp
    Surface(
        modifier = modifier
            .padding(end = shadow, bottom = shadow)
            .drawBehind {
                val offsetPx = shadow.toPx()
                val radiusPx = size.minDimension / 2f
                drawRoundRect(
                    color = ComicInkOutline,
                    topLeft = Offset(offsetPx, offsetPx),
                    size = Size(size.width, size.height),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                )
            },
        shape = CircleShape,
        color = ComicGold,
        contentColor = OnComicGold,
        border = BorderStroke(1.8.dp, ComicInkOutline),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stepNumber,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = OnComicGold,
            )
        }
    }
}
