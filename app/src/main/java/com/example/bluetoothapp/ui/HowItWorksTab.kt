package com.example.bluetoothapp.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.res.stringResource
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
    contentPadding: PaddingValues = PaddingValues(
        start = 16.dp,
        top = 12.dp,
        end = 16.dp,
        bottom = 108.dp,
    ),
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .consumeWindowInsets(contentPadding),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "guide_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
            ) {
                Text(
                    text = stringResource(R.string.how_it_works_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = ComicPaperWhite,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = stringResource(R.string.how_it_works_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ComicSteelBlueGray,
                )
            }
        }

        item(key = "guide_step_1") {
            ComicGuideStepCard(
                stepNumber = "1",
                title = stringResource(R.string.guide_step_1_title),
                body = stringResource(R.string.guide_step_1_body),
            )
        }

        item(key = "guide_step_2") {
            ComicGuideStepCard(
                stepNumber = "2",
                title = stringResource(R.string.guide_step_2_title),
                body = stringResource(R.string.guide_step_2_body),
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
                title = stringResource(R.string.guide_step_4_title),
                body = stringResource(R.string.guide_step_4_body),
            )
        }

        item(key = "guide_step_5_radar") {
            ComicGuideStepCard(
                stepNumber = "5",
                title = stringResource(R.string.guide_step_5_title),
                body = stringResource(R.string.guide_step_5_body),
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
                title = stringResource(R.string.guide_step_3_title),
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = stringResource(R.string.guide_step_3_intro),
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
                    title = stringResource(R.string.guide_profile_car_title),
                    description = stringResource(R.string.guide_profile_car_desc),
                )
                DistanceProfileRow(
                    iconRes = R.drawable.ic_gear_earbuds,
                    title = stringResource(R.string.guide_profile_earbuds_title),
                    description = stringResource(R.string.guide_profile_earbuds_desc),
                )
                DistanceProfileRow(
                    iconRes = R.drawable.ic_gear_watch,
                    title = stringResource(R.string.guide_profile_watch_title),
                    description = stringResource(R.string.guide_profile_watch_desc),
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
                text = stringResource(R.string.guide_intensity_card_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = ComicPaperWhite,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.guide_intensity_card_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = ComicSteelBlueGray,
            )

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IntensityLevelGuideRow(
                    badgeLabel = stringResource(R.string.alert_level_badge_short, 1),
                    badgeFill = ComicPanelSurface,
                    badgeTextColor = ComicPaperWhite,
                    title = stringResource(R.string.alert_level_1_title),
                    description = stringResource(R.string.guide_intensity_lv1_desc),
                )
                IntensityLevelGuideRow(
                    badgeLabel = stringResource(R.string.alert_level_badge_short, 2),
                    badgeFill = ComicOrange,
                    badgeTextColor = OnComicOrange,
                    title = stringResource(R.string.alert_level_2_title),
                    description = stringResource(R.string.guide_intensity_lv2_desc),
                )
                IntensityLevelGuideRow(
                    badgeLabel = stringResource(R.string.alert_level_badge_short, 3),
                    badgeFill = ComicCrimson,
                    badgeTextColor = Color.White,
                    title = stringResource(R.string.alert_level_3_title),
                    description = stringResource(R.string.guide_intensity_lv3_desc),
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
                    text = stringResource(R.string.guide_pill_offline),
                    containerColor = ComicElevatedSlate,
                    contentColor = ComicPaperWhite,
                    leadingDotColor = ComicEmerald,
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp),
                )
                ComicBadgePill(
                    text = stringResource(R.string.guide_pill_no_gps),
                    containerColor = ComicElevatedSlate,
                    contentColor = ComicPaperWhite,
                    leadingDotColor = ComicGold,
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp),
                )
                ComicBadgePill(
                    text = stringResource(R.string.guide_pill_low_battery),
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
                    text = stringResource(R.string.guide_privacy_summary_body),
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
