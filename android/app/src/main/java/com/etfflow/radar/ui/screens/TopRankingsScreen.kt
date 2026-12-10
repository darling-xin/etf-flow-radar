package com.etfflow.radar.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.etfflow.radar.data.model.SeriesAggregator
import com.etfflow.radar.data.model.Top12Item
import com.etfflow.radar.data.model.Top12Payload
import com.etfflow.radar.ui.theme.LocalRadarColors

private val CATEGORIES = listOf("全部", "港股创新药", "宽基", "行业主题", "债券", "跨境")

@Composable
fun TopRankingsScreen(data: Top12Payload?) {
    val colors = LocalRadarColors.current
    if (data == null || data.dates.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            Text("暂无全市场 TOP 12 数据", color = colors.textMuted)
        }
        return
    }

    var selectedDate by remember(data.dates) { mutableStateOf(data.dates.first()) }
    var category by remember { mutableStateOf("全部") }
    var isInflow by remember { mutableStateOf(true) }

    val day = data.byDate[selectedDate] ?: data.byDate[data.dates.first()]
    val rawList = if (isInflow) (day?.inflowTop12 ?: emptyList()) else (day?.outflowTop12 ?: emptyList())
    val list = if (category == "全部") rawList else rawList.filter { it.category == category }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(true to "净流入 TOP 12", false to "净赎回 TOP 12").forEach { (inf, label) ->
                val active = isInflow == inf
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) (if (inf) colors.up else colors.down) else colors.cardBg)
                        .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                        .clickable { isInflow = inf }
                        .padding(vertical = 8.dp),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (active) Color.White else colors.textPrimary)
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            data.dates.forEach { d ->
                val active = d == selectedDate
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) colors.textPrimary else colors.cardBg)
                        .border(1.dp, colors.border, RoundedCornerShape(6.dp))
                        .clickable { selectedDate = d }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(d, fontSize = 11.sp, color = if (active) colors.cardBg else colors.textSecondary)
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CATEGORIES.forEach { c ->
                val active = c == category
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) colors.accent else colors.cardBg)
                        .border(1.dp, colors.border, RoundedCornerShape(6.dp))
                        .clickable { category = c }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(c, fontSize = 11.sp, color = if (active) Color.White else colors.textSecondary)
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list) { item: Top12Item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardBg)
                        .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${item.code} · ${item.category} · 规模 ${item.aumYi}亿", fontSize = 11.sp, color = colors.textMuted)
                    }
                    Text(
                        text = "${SeriesAggregator.formatYi(item.netFlowYi)} 亿",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isInflow) colors.up else colors.down
                    )
                }
            }
        }
    }
}
