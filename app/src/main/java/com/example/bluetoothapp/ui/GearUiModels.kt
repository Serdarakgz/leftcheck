package com.example.bluetoothapp.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.bluetoothapp.R
import com.example.bluetoothapp.ui.theme.ComicGold
import com.example.bluetoothapp.ui.theme.ComicInkOutline
import com.example.bluetoothapp.ui.theme.ComicPaperWhite
import com.example.bluetoothapp.ui.theme.ComicStandbyBadgeSlate
import com.example.bluetoothapp.ui.theme.OnComicGold
import java.util.Locale

const val MAX_CAR_CHECKLIST_LENGTH = 200

data class GearCategoryOption(
    val key: String,
    @param:StringRes val labelRes: Int,
    @param:DrawableRes val iconRes: Int,
)

val GEAR_CATEGORY_OPTIONS = listOf(
    GearCategoryOption(
        key = "EARBUDS",
        labelRes = R.string.gear_category_earbuds,
        iconRes = R.drawable.ic_gear_earbuds,
    ),
    GearCategoryOption(
        key = "WATCH",
        labelRes = R.string.gear_category_watch,
        iconRes = R.drawable.ic_gear_watch,
    ),
    GearCategoryOption(
        key = "CAR",
        labelRes = R.string.gear_category_car,
        iconRes = R.drawable.ic_gear_car,
    ),
    GearCategoryOption(
        key = "OTHER",
        labelRes = R.string.gear_category_other,
        iconRes = R.drawable.ic_gear_other,
    ),
)

@DrawableRes
fun gearIconRes(deviceType: String): Int {
    return when (deviceType) {
        "EARBUDS" -> R.drawable.ic_gear_earbuds
        "WATCH" -> R.drawable.ic_gear_watch
        "CAR" -> R.drawable.ic_gear_car
        "OTHER" -> R.drawable.ic_gear_other
        else -> R.drawable.ic_gear_other
    }
}

@StringRes
fun gearCategoryLabelRes(deviceType: String): Int {
    return GEAR_CATEGORY_OPTIONS.firstOrNull { it.key == deviceType }?.labelRes
        ?: R.string.gear_category_other
}

@Composable
fun gearCategoryLabel(deviceType: String): String {
    return stringResource(gearCategoryLabelRes(deviceType))
}

@StringRes
fun protectionModeLabelRes(deviceType: String): Int {
    return when (deviceType) {
        "CAR" -> R.string.protection_mode_car
        else -> R.string.protection_mode_default
    }
}

@Composable
fun protectionModeLabel(deviceType: String): String {
    return stringResource(protectionModeLabelRes(deviceType))
}

fun inferGearCategory(deviceName: String): String {
    val normalized = deviceName.lowercase(Locale.ROOT)
    return when {
        listOf(
            "car", "auto", "sync", "uconnect", "subaru", "toyota", "honda",
            "bmw", "audi", "mercedes", "tesla", "ford", "kia", "hyundai",
            "mazda", "volvo", "chevy", "nissan", "vw", "volkswagen", "handsfree",
        ).any { normalized.contains(it) } -> "CAR"

        listOf(
            "watch", "band", "garmin", "fitbit", "galaxy fit", "amazfit", "whoop",
        ).any { normalized.contains(it) } -> "WATCH"

        listOf(
            "ear", "bud", "pod", "beats", "sony", "bose", "jabra", "anker",
            "soundcore", "sennheiser", "headphone", "wf-", "wh-", "nothing", "audio",
            "qcy", "haylou", "baseus", "soundpeats", "edifier", "jbl", "redmi",
            "xiaomi", "huawei", "freebuds", "realme", "enco", "airpods", "marshall",
            "jlab", "skullcandy", "tozo", "cmf", "earphone", "tws",
        ).any { normalized.contains(it) } -> "EARBUDS"

        else -> "OTHER"
    }
}

@Composable
fun ComicGearIconBadge(
    deviceType: String,
    isHighlightedGold: Boolean,
    modifier: Modifier = Modifier,
    boxSize: Dp = 48.dp,
    iconSize: Dp = 24.dp,
) {
    val containerColor = if (isHighlightedGold) ComicGold else ComicStandbyBadgeSlate
    val iconTint = if (isHighlightedGold) OnComicGold else ComicPaperWhite
    val corner = 14.dp
    val shadow = 2.dp

    Box(
        modifier = modifier
            .padding(end = shadow, bottom = shadow)
            .drawBehind {
                val offsetPx = shadow.toPx()
                val radiusPx = corner.toPx()
                drawRoundRect(
                    color = ComicInkOutline,
                    topLeft = Offset(offsetPx, offsetPx),
                    size = Size(size.width, size.height),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                )
            },
    ) {
        Surface(
            modifier = Modifier.size(boxSize),
            shape = RoundedCornerShape(corner),
            color = containerColor,
            border = BorderStroke(2.dp, ComicInkOutline),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(id = gearIconRes(deviceType)),
                    contentDescription = gearCategoryLabel(deviceType),
                    tint = iconTint,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    }
}
