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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    RADAR,
    HOW_IT_WORKS,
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
            .windowInsetsPadding(
                WindowInsets.systemBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
            )
            .padding(start = 10.dp, end = 10.dp, bottom = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .padding(end = shadowOffset, bottom = shadowOffset)
                .drawBehind {
                    val offsetPx = shadowOffset.toPx()
                    val radiusPx = dockCorner.toPx().coerceAtMost(size.minDimension / 2f)
                    drawRoundRect(
                        color = ComicInkOutline,
                        topLeft = Offset(offsetPx, offsetPx),
                        size = Size(size.width, size.height),
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                    )
                },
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
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ComicNavIslandTabPill(
                    label = stringResource(R.string.nav_home),
                    iconRes = R.drawable.ic_nav_home,
                    selected = selectedTab == LeftCheckTab.HOME,
                    badgeCount = armedCount.takeIf { it > 0 },
                    onClick = { onSelectTab(LeftCheckTab.HOME) },
                )
                ComicNavIslandTabPill(
                    label = stringResource(R.string.nav_radar),
                    iconRes = R.drawable.ic_nav_radar,
                    selected = selectedTab == LeftCheckTab.RADAR,
                    badgeCount = null,
                    onClick = { onSelectTab(LeftCheckTab.RADAR) },
                )
                ComicNavIslandTabPill(
                    label = stringResource(R.string.nav_how_it_works),
                    iconRes = R.drawable.ic_nav_guide,
                    selected = selectedTab == LeftCheckTab.HOW_IT_WORKS,
                    badgeCount = null,
                    onClick = { onSelectTab(LeftCheckTab.HOW_IT_WORKS) },
                )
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

    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = RoundedCornerShape(22.dp),
            color = pillColor,
            contentColor = contentColor,
            border = if (selected) BorderStroke(1.5.dp, ComicInkOutline) else null,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        letterSpacing = 0.sp,
                    ),
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                )
                if (badgeCount != null) {
                    Spacer(modifier = Modifier.width(5.dp))
                    Surface(
                        shape = CircleShape,
                        color = if (selected) ComicCrimson else ComicElevatedSlate,
                        contentColor = Color.White,
                        border = BorderStroke(1.2.dp, ComicInkOutline),
                    ) {
                        Text(
                            text = badgeCount.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                letterSpacing = 0.sp,
                            ),
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 5.5.dp, vertical = 1.5.dp),
                        )
                    }
                }
            }
        }
    }
}
