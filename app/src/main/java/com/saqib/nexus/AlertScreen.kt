package com.saqib.nexus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AlertHistoryScreen(
    alerts: List<AlertItem>,
    nowMs: Long,
    onBack: () -> Unit,
    onClear: () -> Unit
) {
    var filter by remember { mutableStateOf("All") }
    var expanded by remember { mutableStateOf<Set<String>>(emptySet()) }
    val recent = alerts.filter { it.time >= nowMs - 24 * 60 * 60_000L }
    val filtered = if (filter == "All") recent else recent.filter { it.level == filter }
    fun groupKey(a: AlertItem) = "${a.title}|${a.level}"
    val groupCount = recent.groupBy { groupKey(it) }.size
    val groups: List<Pair<String, List<AlertItem>>> = filtered
        .groupBy { groupKey(it) }
        .map { (key, items) -> key to items.sortedByDescending { it.time } }
        .sortedByDescending { it.second.first().time }
    Column(
        Modifier.fillMaxSize().background(Bg)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Text("\u2190", color = TextMain, fontSize = 22.sp)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "Alert History", color = TextMain, fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "$groupCount groups \u2022 ${recent.size} alerts \u2022 Last 24 hours",
                    color = TextDim, fontSize = 12.sp
                )
            }
            TextButton(onClick = onClear) {
                Text("Clear", color = Red)
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(listOf("All", "Critical", "Warning", "Info")) { name ->
                AssistChip(
                    onClick = { filter = name },
                    label = {
                        Text(
                            name,
                            color = if (filter == name) Color.White else TextMain
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = if (filter == name) Blue else CardBg,
                        labelColor = TextMain
                    )
                )
            }
        }
        if (groups.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Last 24 hours mein koi alert nahi", color = TextDim, fontSize = 15.sp)
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(groups, key = { it.first }) { (key, group) ->
                    val alert = group.first()
                    val count = group.size
                    val isExpanded = key in expanded
                    val color = when (alert.level) {
                        "Critical" -> Red
                        "Warning" -> Orange
                        else -> Blue
                    }
                    Card(
                        Modifier.fillMaxWidth()
                            .border(1.dp, Line, RoundedCornerShape(20.dp))
                            .clickable(enabled = count > 1) {
                                expanded = if (isExpanded) expanded - key else expanded + key
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = CardBg, contentColor = TextMain
                        ),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.size(40.dp).clip(CircleShape)
                                        .background(color.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        if (alert.level == "Info") "i" else "!",
                                        color = color, fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            alert.title, color = TextMain, fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (count > 1) {
                                            Spacer(Modifier.width(8.dp))
                                            Box(
                                                Modifier.clip(RoundedCornerShape(50))
                                                    .background(color.copy(alpha = 0.18f))
                                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    "\u00d7$count", color = color,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1, softWrap = false
                                                )
                                            }
                                        }
                                    }
                                    Text(alert.detail, color = TextDim, fontSize = 13.sp)
                                    Text(
                                        "${alert.component} \u2022 ${alert.level}",
                                        color = color, fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        dateTimeText(alert.time),
                                        color = TextDim, fontSize = 11.sp,
                                        maxLines = 1, softWrap = false
                                    )
                                    Text(
                                        relativeText(nowMs, alert.time),
                                        color = TextDim, fontSize = 11.sp,
                                        maxLines = 1, softWrap = false
                                    )
                                    if (count > 1) {
                                        Text(
                                            if (isExpanded) "\u25b4" else "\u25be",
                                            color = TextDim, fontSize = 14.sp
                                        )
                                    }
                                }
                            }
                            if (isExpanded && count > 1) {
                                Spacer(Modifier.height(10.dp))
                                Box(
                                    Modifier.fillMaxWidth().height(1.dp)
                                        .background(Line)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Pichle events", color = TextDim, fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                group.drop(1).take(20).forEach { old ->
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .padding(vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            Modifier.size(6.dp).clip(CircleShape)
                                                .background(color)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            old.detail, color = TextDim,
                                            fontSize = 12.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                dateTimeText(old.time),
                                                color = TextDim, fontSize = 11.sp
                                            )
                                            Text(
                                                relativeText(nowMs, old.time),
                                                color = TextDim, fontSize = 11.sp
                                            )
                                        }
                                    }
                                }
                                if (count > 21) {
                                    Text(
                                        "+${count - 21} aur purane events",
                                        color = TextDim, fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
