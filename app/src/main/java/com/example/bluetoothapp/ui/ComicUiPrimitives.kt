package com.example.bluetoothapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.bluetoothapp.ui.theme.ComicInkOutline
import com.example.bluetoothapp.ui.theme.ComicMidnightBackground
import com.example.bluetoothapp.ui.theme.ComicPanelSurface
import com.example.bluetoothapp.ui.theme.ComicSunburstRayTint
import com.example.bluetoothapp.ui.theme.ComicTopHighlight
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun ComicRayBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ComicMidnightBackground),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val origin = Offset(x = size.width * 0.24f, y = size.height * 0.055f)
            val reach = hypot(size.width, size.height) * 1.25f
            val rayCount = 18
            val sweepStepDeg = 360f / rayCount
            val wedgeHalfDeg = sweepStepDeg * 0.24f

            for (i in 0 until rayCount) {
                val centerAngleDeg = i * sweepStepDeg
                val startRad = (((centerAngleDeg - wedgeHalfDeg) * PI) / 180.0).toFloat()
                val endRad = (((centerAngleDeg + wedgeHalfDeg) * PI) / 180.0).toFloat()

                val rayPath = Path().apply {
                    moveTo(origin.x, origin.y)
                    lineTo(
                        x = origin.x + (cos(startRad) * reach),
                        y = origin.y + (sin(startRad) * reach),
                    )
                    lineTo(
                        x = origin.x + (cos(endRad) * reach),
                        y = origin.y + (sin(endRad) * reach),
                    )
                    close()
                }
                drawPath(
                    path = rayPath,
                    color = ComicSunburstRayTint.copy(alpha = 0.045f),
                )
            }

            // Subtle radial spotlight glow behind top header wordmark
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ComicSunburstRayTint.copy(alpha = 0.09f),
                        Color.Transparent,
                    ),
                    center = origin,
                    radius = size.width * 0.85f,
                ),
                radius = size.width * 0.85f,
                center = origin,
            )
        }

        content()
    }
}

@Composable
fun ComicPanelCard(
    modifier: Modifier = Modifier,
    containerColor: Color = ComicPanelSurface,
    borderColor: Color = ComicInkOutline,
    cornerRadius: Dp = 18.dp,
    borderWidth: Dp = 2.dp,
    shadowOffset: Dp = 3.dp,
    innerBorderColor: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val innerShape = RoundedCornerShape((cornerRadius - 2.dp).coerceAtLeast(8.dp))

    Surface(
        modifier = modifier
            .padding(end = shadowOffset, bottom = shadowOffset)
            .drawBehind {
                val offsetPx = shadowOffset.toPx()
                val radiusPx = cornerRadius.toPx().coerceAtMost(size.minDimension / 2f)
                drawRoundRect(
                    color = ComicInkOutline,
                    topLeft = Offset(offsetPx, offsetPx),
                    size = Size(size.width, size.height),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                )
            },
        shape = shape,
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor),
    ) {
        Box(
            modifier = Modifier
                .then(
                    if (innerBorderColor != null) {
                        Modifier
                            .padding(borderWidth)
                            .border(1.dp, innerBorderColor, innerShape)
                    } else {
                        Modifier
                    },
                )
                .drawWithContent {
                    drawContent()
                    val inset = (cornerRadius * 0.7f).toPx()
                    val y = (borderWidth + 1.dp).toPx()
                    if (size.width > inset * 2f) {
                        drawLine(
                            color = ComicTopHighlight,
                            start = Offset(inset, y),
                            end = Offset(size.width - inset, y),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                },
            propagateMinConstraints = true,
            content = content,
        )
    }
}

@Composable
fun ComicActionButton(
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    borderColor: Color = ComicInkOutline,
    cornerRadius: Dp = 14.dp,
    shadowOffset: Dp = 3.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        Surface(
            onClick = onClick,
            modifier = modifier
                .padding(end = shadowOffset, bottom = shadowOffset)
                .drawBehind {
                    val offsetPx = shadowOffset.toPx()
                    val radiusPx = cornerRadius.toPx().coerceAtMost(size.minDimension / 2f)
                    drawRoundRect(
                        color = ComicInkOutline,
                        topLeft = Offset(offsetPx, offsetPx),
                        size = Size(size.width, size.height),
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                    )
                },
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            border = BorderStroke(1.8.dp, borderColor),
        ) {
            Row(
                modifier = Modifier
                    .drawWithContent {
                        drawContent()
                        val inset = (cornerRadius * 0.65f).toPx()
                        val y = 2.5.dp.toPx()
                        if (size.width > inset * 2f) {
                            drawLine(
                                color = ComicTopHighlight,
                                start = Offset(inset, y),
                                end = Offset(size.width - inset, y),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }
                    }
                    .padding(contentPadding),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

@Composable
fun ComicBadgePill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    borderColor: Color = ComicInkOutline,
    leadingDotColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.5.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingDotColor != null) {
                Box(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .background(color = leadingDotColor, shape = CircleShape)
                        .padding(3.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
        }
    }
}
