package com.saqib.nexus

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun HeroCard(
    samples: List<Sample>,
    nowMs: Long,
    connState: ConnState,
    wifiLevel: Int?,
    lastUpdatedMs: Long?
) {
    val liveColor = when (connState) {
        ConnState.LIVE -> Green
        ConnState.RECONNECTING -> Orange
        else -> TextDim
    }
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(listOf(Color(0xFF172A44), Color(0xFF111D2F)))
            )
            .border(1.dp, Line, RoundedCornerShape(24.dp))
            .padding(17.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Laptop Live", color = TextMain, fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        when (connState) {
                            ConnState.LIVE -> "Performance history"
                            ConnState.RECONNECTING -> "Cached data"
                            ConnState.CONNECTING -> "Connecting..."
                            ConnState.OFFLINE -> "Setup needed"
                        },
                        color = liveColor, fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = liveColor.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Row(
                            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(7.dp).clip(CircleShape)
                                    .background(liveColor)
                            )
                            Spacer(Modifier.width(6.dp))
                            SignalBars(wifiLevel, connState)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when (connState) {
                                    ConnState.LIVE -> "Live"
                                    ConnState.RECONNECTING -> "Cached"
                                    ConnState.CONNECTING -> "Connecting"
                                    ConnState.OFFLINE -> "Offline"
                                },
                                color = liveColor, fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Text(
                        lastUpdatedText(nowMs, lastUpdatedMs),
                        color = TextDim, fontSize = 11.sp
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier.width(36.dp).height(70.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("100%", color = TextDim, fontSize = 10.sp)
                    Text("50%", color = TextDim, fontSize = 10.sp)
                    Text("0%", color = TextDim, fontSize = 10.sp)
                }
                Spacer(Modifier.width(8.dp))
                if (samples.size < 2) {
                    Box(
                        Modifier.weight(1f).height(70.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Collecting data...", color = TextDim, fontSize = 13.sp)
                    }
                } else {
                    HeroGraph(samples, nowMs, Modifier.weight(1f))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Blue))
                Spacer(Modifier.width(5.dp))
                Text("CPU", color = TextDim, fontSize = 11.sp)
                Spacer(Modifier.width(12.dp))
                Box(Modifier.size(8.dp).clip(CircleShape).background(Green))
                Spacer(Modifier.width(5.dp))
                Text("RAM", color = TextDim, fontSize = 11.sp)
                Spacer(Modifier.weight(1f))
                val maxCpu = samples.maxOfOrNull { it.cpu }
                Text(
                    when {
                        maxCpu == null -> "Last 1 hour"
                        maxCpu >= 70f -> "Spike ${maxCpu.toInt()}% \u2022 Last 1 hour"
                        else -> "Max CPU ${maxCpu.toInt()}% \u2022 Last 1 hour"
                    },
                    color = if (maxCpu != null && maxCpu >= 70f) Orange else TextDim,
                    fontSize = 11.sp, fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun HeroGraph(samples: List<Sample>, nowMs: Long, modifier: Modifier = Modifier) {
    Canvas(modifier.height(70.dp)) {
        val span = (nowMs - samples.first().time).coerceAtLeast(1L)
        val window = (span * 1.05f).toLong().coerceIn(10 * 60_000L, 60 * 60_000L)
        val start = nowMs - window
        fun xOf(time: Long): Float =
            ((time - start).toFloat() / window.toFloat() * size.width)
                .coerceIn(0f, size.width)
        fun yOf(value: Float): Float =
            size.height - (value.coerceIn(0f, 100f) / 100f * size.height)
        fun linePath(selector: (Sample) -> Float): Path {
            val path = Path()
            samples.forEachIndexed { i, sample ->
                if (i == 0) path.moveTo(xOf(sample.time), yOf(selector(sample)))
                else path.lineTo(xOf(sample.time), yOf(selector(sample)))
            }
            return path
        }
        fun areaPath(selector: (Sample) -> Float): Path {
            val path = linePath(selector)
            path.lineTo(xOf(samples.last().time), size.height)
            path.lineTo(xOf(samples.first().time), size.height)
            path.close()
            return path
        }
        listOf(0f, 50f, 100f).forEach { v ->
            drawLine(
                color = Line.copy(alpha = 0.55f),
                start = Offset(0f, yOf(v)),
                end = Offset(size.width, yOf(v)), strokeWidth = 1f
            )
        }
        drawPath(areaPath { it.ram }, color = Green.copy(alpha = 0.16f))
        drawPath(areaPath { it.cpu }, color = Blue.copy(alpha = 0.20f))
        drawPath(
            linePath { it.ram }, color = Green,
            style = Stroke(
                width = 2.5.dp.toPx(), cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
        drawPath(
            linePath { it.cpu }, color = Blue,
            style = Stroke(
                width = 2.5.dp.toPx(), cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
        samples.maxByOrNull { it.cpu }?.let { spike ->
            if (spike.cpu >= 70f) {
                drawCircle(
                    color = Orange, radius = 4.dp.toPx(),
                    center = Offset(xOf(spike.time), yOf(spike.cpu))
                )
            }
        }
    }
}

@Composable
fun MetricCard(
    icon: NexusIcon,
    label: String,
    percent: Double?,
    subtext: String,
    color: Color,
    history: List<Float>,
    modifier: Modifier = Modifier
) {
    Card(
        modifier.height(132.dp).border(1.dp, Line, RoundedCornerShape(24.dp)),
        colors = CardDefaults.cardColors(containerColor = CardBg, contentColor = TextMain),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconChip(icon, color)
                Spacer(Modifier.width(8.dp))
                Text(
                    label, color = TextDim, fontSize = 13.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp
                )
            }
            Column {
                Text(
                    pct(percent), color = TextMain, fontSize = 32.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(subtext, color = TextDim, fontSize = 13.sp)
            }
            Sparkline(history, percent, color)
        }
    }
}

@Composable
fun Sparkline(history: List<Float>, percent: Double?, color: Color) {
    Canvas(Modifier.fillMaxWidth().height(24.dp)) {
        val fallback = (percent ?: 0.0).toFloat()
        val data = if (history.size >= 2) history.takeLast(24)
            else listOf(fallback, fallback)
        val min = data.min()
        val max = data.max()
        val range = (max - min).coerceAtLeast(2f)
        val mid = (min + max) / 2f
        fun xOf(i: Int): Float =
            if (data.size == 1) 0f else i.toFloat() / (data.size - 1) * size.width
        fun yOf(v: Float): Float =
            size.height * (0.50f - ((v - mid) / range).coerceIn(-0.5f, 0.5f) * 0.72f)
        val line = Path()
        data.forEachIndexed { i, v ->
            if (i == 0) line.moveTo(xOf(i), yOf(v)) else line.lineTo(xOf(i), yOf(v))
        }
        val area = Path()
        area.addPath(line)
        area.lineTo(size.width, size.height)
        area.lineTo(0f, size.height)
        area.close()
        drawPath(area, color = color.copy(alpha = 0.18f))
        drawPath(
            line, color = color,
            style = Stroke(
                width = 2.dp.toPx(), cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
fun NetworkRow(wifi: Boolean?, internet: Boolean?, cached: Boolean = false) {
    Card(
        Modifier.fillMaxWidth().height(76.dp)
            .border(1.dp, Line, RoundedCornerShape(24.dp)),
        colors = CardDefaults.cardColors(containerColor = CardBg, contentColor = TextMain),
        shape = RoundedCornerShape(24.dp)
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NetHalf(NexusIcon.WIFI, "WI-FI", wifi, cached, Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(42.dp).background(Line))
            Spacer(Modifier.width(12.dp))
            NetHalf(NexusIcon.GLOBE, "INTERNET", internet, cached, Modifier.weight(1f))
        }
    }
}

@Composable
fun NetHalf(icon: NexusIcon, label: String, on: Boolean?, cached: Boolean, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        IconChip(icon, if (cached) Orange else if (on == true) Green else Red)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                label, color = TextDim, fontSize = 12.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp
            )
            Text(
                when {
                    cached && on == true -> "Was on"
                    cached && on == false -> "Was off"
                    on == true -> "Connected"
                    on == false -> "Offline"
                    else -> "--"
                },
                color = if (cached) TextDim else TextMain, fontSize = 14.sp,
                fontWeight = FontWeight.Bold, maxLines = 1
            )
        }
    }
}
