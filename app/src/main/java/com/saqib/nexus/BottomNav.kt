package com.saqib.nexus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun BottomNav(page: Page, unread: Int, onSelect: (Page) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                .background(Panel).border(1.dp, Line, RoundedCornerShape(28.dp))
                .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                Triple(Page.HOME, NexusIcon.HOME, "Home"),
                Triple(Page.CHAT, NexusIcon.CHAT, "Chat"),
                Triple(Page.ALERTS, NexusIcon.BELL, "Alerts")
            ).forEach { (target, icon, label) ->
                val selected = page == target
                Column(
                    Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(22.dp))
                        .background(
                            if (selected) Brush.linearGradient(listOf(Blue, Cyan))
                            else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                        )
                        .clickable { onSelect(target) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box {
                        NexusIconView(
                            icon,
                            if (selected) Color.White else TextDim,
                            Modifier.size(20.dp)
                        )
                        if (target == Page.ALERTS && unread > 0) {
                            Box(
                                Modifier.align(Alignment.TopEnd).size(8.dp)
                                    .clip(CircleShape).background(Red)
                            )
                        }
                    }
                    Text(
                        label,
                        color = if (selected) Color.White else TextDim,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}
