package com.example.bluetoothapp.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.bluetoothapp.ui.theme.ComicDockInnerRim
import com.example.bluetoothapp.ui.theme.ComicDockSurface
import com.example.bluetoothapp.ui.theme.ComicElevatedSlate
import com.example.bluetoothapp.ui.theme.ComicGold
import com.example.bluetoothapp.ui.theme.ComicInkOutline
import com.example.bluetoothapp.ui.theme.ComicSteelBlueGray
import com.example.bluetoothapp.ui.theme.OnComicGold

enum class LeftCheckTab {
    HOME,
    ADD_DEVICE,
}

@Composable
fun FloatingNavIsland(
    selectedTab: LeftCheckTab,
    armedCount: Int,
    onSelectTab: (LeftCheckTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dockCorner = 28.dp
    val shadowOffset = 4.dp

    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(start = 24.dp, end = 24.dp, bottom = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .padding(end = shadowOffset, bottom = shadowOffset)
                .drawBehind {
                    val offsetPx = shadowOffset.toPx()
                    val radiusPx = dockCorner.toPx()
                    drawRoundRect(
                        color = ComicInkOutline,
                        topLeft = Offset(offsetPx, offsetPx),
                        size = Size(size.width, size.height),
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                    )
                },
        ) {
            Surface(
                shape = RoundedCornerShape(dockCorner),
                color = ComicDockSurface,
                border = BorderStroke(2.dp, ComicInkOutline),
            ) {
                Row(
                    modifier = Modifier
                        .padding(2.dp)
                        .border(
                            width = 1.dp,
                            color = ComicDockInnerRim,
                            shape = RoundedCornerShape(26.dp),
                        )
                        .padding(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ComicNavIslandTabPill(
                        label = "Home",
                        iconRes = R.drawable.ic_nav_home,
                        selected = selectedTab == LeftCheckTab.HOME,
                        badgeCount = armedCount.takeIf { it > 0 },
                        onClick = { onSelectTab(LeftCheckTab.HOME) },
                    )
                    ComicNavIslandTabPill(
                        label = "Add Device",
                        iconRes = R.drawable.ic_nav_add,
                        selected = selectedTab == LeftCheckTab.ADD_DEVICE,
                        badgeCount = null,
                        onClick = { onSelectTab(LeftCheckTab.ADD_DEVICE) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ComicNavIslandTabPill(
    label: String,
    @DrawableRes iconRes: Int,
    selected: Boolean,
    badgeCount: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillColor by animateColorAsState(
        targetValue = if (selected) ComicGold else Color.Transparent,
        animationSpec = tween(durationMillis = 200),
        label = "comicDockPillBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) OnComicGold else ComicSteelBlueGray,
        animationSpec = tween(durationMillis = 200),
        label = "comicDockPillFg",
    )

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = pillColor,
        contentColor = contentColor,
        border = if (selected) BorderStroke(1.5.dp, ComicInkOutline) else null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            )
            if (badgeCount != null) {
                Spacer(modifier = Modifier.width(7.dp))
                Surface(
                    shape = CircleShape,
                    color = if (selected) ComicCrimson else ComicElevatedSlate,
                    contentColor = Color.White,
                    border = BorderStroke(1.2.dp, ComicInkOutline),
                ) {
                    Text(
                        text = badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}
