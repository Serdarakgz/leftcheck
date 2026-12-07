package com.example.bluetoothapp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
fun DeviceCategoryIcon(
    deviceType: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier.defaultMinSize(minWidth = 24.dp, minHeight = 24.dp),
    ) {
        val strokeWidth = size.minDimension * 0.085f
        val stroke = Stroke(
            width = strokeWidth,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )

        when (deviceType) {
            "EARBUDS" -> drawEarbudsIcon(tint = tint, stroke = stroke, strokeWidth = strokeWidth)
            "WATCH" -> drawWatchIcon(tint = tint, stroke = stroke, strokeWidth = strokeWidth)
            "CAR" -> drawCarIcon(tint = tint, stroke = stroke)
            else -> drawOtherTagIcon(tint = tint, stroke = stroke)
        }
    }
}

private fun DrawScope.drawEarbudsIcon(
    tint: Color,
    stroke: Stroke,
    strokeWidth: Float,
) {
    val w = size.width
    val h = size.height

    // Left wireless earbud capsule + short stem
    drawRoundRect(
        color = tint,
        topLeft = Offset(w * 0.16f, h * 0.18f),
        size = Size(w * 0.26f, h * 0.28f),
        cornerRadius = CornerRadius(w * 0.13f, w * 0.13f),
        style = stroke,
    )
    drawLine(
        color = tint,
        start = Offset(w * 0.25f, h * 0.46f),
        end = Offset(w * 0.25f, h * 0.80f),
        strokeWidth = strokeWidth * 1.15f,
        cap = StrokeCap.Round,
    )

    // Right symmetrical wireless earbud capsule + short stem
    drawRoundRect(
        color = tint,
        topLeft = Offset(w * 0.58f, h * 0.18f),
        size = Size(w * 0.26f, h * 0.28f),
        cornerRadius = CornerRadius(w * 0.13f, w * 0.13f),
        style = stroke,
    )
    drawLine(
        color = tint,
        start = Offset(w * 0.75f, h * 0.46f),
        end = Offset(w * 0.75f, h * 0.80f),
        strokeWidth = strokeWidth * 1.15f,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawWatchIcon(
    tint: Color,
    stroke: Stroke,
    strokeWidth: Float,
) {
    val w = size.width
    val h = size.height

    // Top strap lug
    val topLug = Path().apply {
        moveTo(w * 0.37f, h * 0.26f)
        lineTo(w * 0.40f, h * 0.10f)
        lineTo(w * 0.60f, h * 0.10f)
        lineTo(w * 0.63f, h * 0.26f)
    }
    drawPath(path = topLug, color = tint, style = stroke)

    // Bottom strap lug
    val bottomLug = Path().apply {
        moveTo(w * 0.37f, h * 0.74f)
        lineTo(w * 0.40f, h * 0.90f)
        lineTo(w * 0.60f, h * 0.90f)
        lineTo(w * 0.63f, h * 0.74f)
    }
    drawPath(path = bottomLug, color = tint, style = stroke)

    // Rounded square smartwatch case
    drawRoundRect(
        color = tint,
        topLeft = Offset(w * 0.25f, h * 0.26f),
        size = Size(w * 0.50f, h * 0.48f),
        cornerRadius = CornerRadius(w * 0.13f, w * 0.13f),
        style = stroke,
    )

    // Watch dial hands
    drawLine(
        color = tint,
        start = Offset(w * 0.50f, h * 0.50f),
        end = Offset(w * 0.50f, h * 0.38f),
        strokeWidth = strokeWidth * 0.9f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = tint,
        start = Offset(w * 0.50f, h * 0.50f),
        end = Offset(w * 0.60f, h * 0.50f),
        strokeWidth = strokeWidth * 0.9f,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawCarIcon(
    tint: Color,
    stroke: Stroke,
) {
    val w = size.width
    val h = size.height

    // Cabin roof
    val cabinPath = Path().apply {
        moveTo(w * 0.22f, h * 0.48f)
        lineTo(w * 0.32f, h * 0.27f)
        lineTo(w * 0.68f, h * 0.27f)
        lineTo(w * 0.78f, h * 0.48f)
    }
    drawPath(path = cabinPath, color = tint, style = stroke)

    // Lower car body
    drawRoundRect(
        color = tint,
        topLeft = Offset(w * 0.12f, h * 0.48f),
        size = Size(w * 0.76f, h * 0.21f),
        cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
        style = stroke,
    )

    // Two wheel arches / wheels
    val wheelRadius = w * 0.095f
    drawCircle(
        color = tint,
        radius = wheelRadius,
        center = Offset(w * 0.28f, h * 0.73f),
        style = stroke,
    )
    drawCircle(
        color = tint,
        radius = wheelRadius,
        center = Offset(w * 0.72f, h * 0.73f),
        style = stroke,
    )
}

private fun DrawScope.drawOtherTagIcon(
    tint: Color,
    stroke: Stroke,
) {
    val w = size.width
    val h = size.height

    // Hexagonal / shield tag emblem on left
    val shieldTag = Path().apply {
        moveTo(w * 0.35f, h * 0.18f)
        lineTo(w * 0.56f, h * 0.28f)
        lineTo(w * 0.56f, h * 0.60f)
        lineTo(w * 0.35f, h * 0.80f)
        lineTo(w * 0.14f, h * 0.60f)
        lineTo(w * 0.14f, h * 0.28f)
        close()
    }
    drawPath(path = shieldTag, color = tint, style = stroke)

    drawCircle(
        color = tint,
        radius = w * 0.045f,
        center = Offset(w * 0.35f, h * 0.47f),
    )

    // Two curved wireless signal arcs on right
    drawArc(
        color = tint,
        startAngle = -38f,
        sweepAngle = 76f,
        useCenter = false,
        topLeft = Offset(w * 0.36f, h * 0.28f),
        size = Size(w * 0.36f, h * 0.42f),
        style = stroke,
    )
    drawArc(
        color = tint,
        startAngle = -38f,
        sweepAngle = 76f,
        useCenter = false,
        topLeft = Offset(w * 0.42f, h * 0.18f),
        size = Size(w * 0.46f, h * 0.62f),
        style = stroke,
    )
}
