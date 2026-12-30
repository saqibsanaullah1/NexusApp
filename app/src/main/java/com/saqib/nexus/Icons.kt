package com.saqib.nexus

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun NexusIconView(icon: NexusIcon, color: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = 1.8.dp.toPx()
        val stroke = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(w * x, h * y)
        when (icon) {
            NexusIcon.CPU -> {
                drawRoundRect(
                    color, topLeft = p(0.30f, 0.30f),
                    size = Size(w * 0.40f, h * 0.40f),
                    cornerRadius = CornerRadius(w * 0.06f, h * 0.06f), style = stroke
                )
                drawRoundRect(
                    color.copy(alpha = 0.40f), topLeft = p(0.42f, 0.42f),
                    size = Size(w * 0.16f, h * 0.16f),
                    cornerRadius = CornerRadius(w * 0.03f, h * 0.03f)
                )
                listOf(0.38f, 0.50f, 0.62f).forEach { t ->
                    drawLine(color, p(t, 0.16f), p(t, 0.30f), sw, StrokeCap.Round)
                    drawLine(color, p(t, 0.70f), p(t, 0.84f), sw, StrokeCap.Round)
                    drawLine(color, p(0.16f, t), p(0.30f, t), sw, StrokeCap.Round)
                    drawLine(color, p(0.70f, t), p(0.84f, t), sw, StrokeCap.Round)
                }
            }
            NexusIcon.RAM -> {
                drawRoundRect(
                    color, topLeft = p(0.10f, 0.30f),
                    size = Size(w * 0.80f, h * 0.34f),
                    cornerRadius = CornerRadius(w * 0.05f, h * 0.05f), style = stroke
                )
                listOf(0.30f, 0.50f, 0.70f).forEach { t ->
                    drawLine(color, p(t, 0.30f), p(t, 0.64f), sw, StrokeCap.Round)
                }
                listOf(0.20f, 0.35f, 0.50f, 0.65f, 0.80f).forEach { t ->
                    drawLine(color, p(t, 0.64f), p(t, 0.78f), sw, StrokeCap.Round)
                }
            }
            NexusIcon.BATTERY -> {
                drawRoundRect(
                    color, topLeft = p(0.10f, 0.32f),
                    size = Size(w * 0.68f, h * 0.36f),
                    cornerRadius = CornerRadius(w * 0.07f, h * 0.07f), style = stroke
                )
                drawLine(color, p(0.85f, 0.42f), p(0.85f, 0.58f), sw * 1.5f, StrokeCap.Round)
                drawRoundRect(
                    color.copy(alpha = 0.75f), topLeft = p(0.16f, 0.38f),
                    size = Size(w * 0.34f, h * 0.24f),
                    cornerRadius = CornerRadius(w * 0.03f, h * 0.03f)
                )
            }
            NexusIcon.DISK -> {
                drawCircle(color, radius = w * 0.34f, center = p(0.50f, 0.50f), style = stroke)
                drawCircle(color, radius = w * 0.09f, center = p(0.50f, 0.50f), style = stroke)
                drawArc(
                    color, startAngle = -60f, sweepAngle = 70f, useCenter = false,
                    topLeft = p(0.16f, 0.16f), size = Size(w * 0.68f, h * 0.68f),
                    style = Stroke(sw * 1.3f, cap = StrokeCap.Round)
                )
            }
            NexusIcon.WIFI -> {
                listOf(0.20f, 0.33f, 0.46f).forEach { r ->
                    drawArc(
                        color, startAngle = 215f, sweepAngle = 110f, useCenter = false,
                        topLeft = Offset(w * 0.50f - w * r, h * 0.82f - h * r),
                        size = Size(w * r * 2f, h * r * 2f), style = stroke
                    )
                }
                drawCircle(color, radius = w * 0.055f, center = p(0.50f, 0.82f))
            }
            NexusIcon.GLOBE -> {
                drawCircle(color, radius = w * 0.36f, center = p(0.50f, 0.50f), style = stroke)
                drawOval(
                    color, topLeft = p(0.32f, 0.14f),
                    size = Size(w * 0.36f, h * 0.72f), style = stroke
                )
                drawLine(color, p(0.14f, 0.50f), p(0.86f, 0.50f), sw, StrokeCap.Round)
            }
            NexusIcon.BELL -> {
                val dome = Path().apply {
                    moveTo(w * 0.30f, h * 0.70f)
                    lineTo(w * 0.30f, h * 0.48f)
                    cubicTo(w * 0.30f, h * 0.30f, w * 0.40f, h * 0.20f, w * 0.50f, h * 0.20f)
                    cubicTo(w * 0.60f, h * 0.20f, w * 0.70f, h * 0.30f, w * 0.70f, h * 0.48f)
                    lineTo(w * 0.70f, h * 0.70f)
                }
                drawPath(dome, color, style = stroke)
                drawLine(color, p(0.50f, 0.12f), p(0.50f, 0.20f), sw, StrokeCap.Round)
                drawLine(color, p(0.24f, 0.70f), p(0.76f, 0.70f), sw, StrokeCap.Round)
                drawCircle(color, radius = w * 0.055f, center = p(0.50f, 0.82f))
            }
            NexusIcon.GEAR -> {
                drawCircle(color, radius = w * 0.27f, center = p(0.50f, 0.50f), style = stroke)
                drawCircle(color, radius = w * 0.07f, center = p(0.50f, 0.50f))
                for (i in 0..7) {
                    val angle = i * Math.PI / 4.0
                    val cx = cos(angle).toFloat()
                    val cy = sin(angle).toFloat()
                    drawLine(
                        color,
                        Offset(w * (0.50f + 0.34f * cx), h * (0.50f + 0.34f * cy)),
                        Offset(w * (0.50f + 0.44f * cx), h * (0.50f + 0.44f * cy)),
                        sw * 1.2f, StrokeCap.Round
                    )
                }
            }
            NexusIcon.HOME -> {
                val roof = Path().apply {
                    moveTo(w * 0.18f, h * 0.48f)
                    lineTo(w * 0.50f, h * 0.20f)
                    lineTo(w * 0.82f, h * 0.48f)
                }
                drawPath(roof, color, style = stroke)
                val walls = Path().apply {
                    moveTo(w * 0.28f, h * 0.42f)
                    lineTo(w * 0.28f, h * 0.82f)
                    lineTo(w * 0.72f, h * 0.82f)
                    lineTo(w * 0.72f, h * 0.42f)
                }
                drawPath(walls, color, style = stroke)
                val door = Path().apply {
                    moveTo(w * 0.44f, h * 0.82f)
                    lineTo(w * 0.44f, h * 0.62f)
                    lineTo(w * 0.56f, h * 0.62f)
                    lineTo(w * 0.56f, h * 0.82f)
                }
                drawPath(door, color, style = stroke)
            }
            NexusIcon.CHAT -> {
                drawRoundRect(
                    color, topLeft = p(0.16f, 0.20f),
                    size = Size(w * 0.68f, h * 0.48f),
                    cornerRadius = CornerRadius(w * 0.14f, h * 0.14f), style = stroke
                )
                val tail = Path().apply {
                    moveTo(w * 0.34f, h * 0.68f)
                    lineTo(w * 0.34f, h * 0.84f)
                    lineTo(w * 0.52f, h * 0.68f)
                }
                drawPath(tail, color, style = stroke)
                listOf(0.36f, 0.50f, 0.64f).forEach { t ->
                    drawCircle(color, radius = w * 0.045f, center = p(t, 0.44f))
                }
            }
        }
    }
}

@Composable
fun IconChip(icon: NexusIcon, color: Color) {
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(11.dp))
            .background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) { NexusIconView(icon, color, Modifier.size(21.dp)) }
}

@Composable
fun SignalBars(level: Int?, state: ConnState) {
    val active = when {
        level != null -> level.coerceIn(0, 4)
        state == ConnState.LIVE -> 4
        else -> 0
    }
    val activeColor = if (state == ConnState.RECONNECTING) Orange else Green
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        listOf(6, 9, 12, 15).forEachIndexed { i, h ->
            Box(
                Modifier.width(4.dp).height(h.dp)
                    .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                    .background(if (i < active) activeColor else Line)
            )
        }
    }
}
