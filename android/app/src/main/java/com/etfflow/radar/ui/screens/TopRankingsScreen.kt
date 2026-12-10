package com.etfflow.radar.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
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
import com.etfflow.radar.data.model.SeriesAggregator
import com.etfflow.radar.data.model.Top12Item
import com.etfflow.radar.data.model.Top12Payload
import com.etfflow.radar.ui.theme.LocalRadarColors
import kotlin.math.abs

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
    val maxAbs = (list.maxOfOrNull { abs(it.netFlowYi) } ?: 1.0).coerceAtLeast(0.01)

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(10.dp))

        // Direction Segmented Switch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.cardBg)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(true to "净流入 TOP 12", false to "净赎回 TOP 12").forEach { (inf, label) ->
                val active = isInflow == inf
                val activeBg = if (inf) colors.upSoft else colors.downSoft
                val activeFg = if (inf) colors.up else colors.down
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (active) activeBg else Color.Transparent)
                        .clickable { isInflow = inf }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) activeFg else colors.textSecondary
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Date pills
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            data.dates.forEach { d ->
                val active = d == selectedDate
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (active) colors.textPrimary else colors.cardBg)
                        .clickable { selectedDate = d }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        d,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) colors.cardBg else colors.textSecondary
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Category pills
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CATEGORIES.forEach { c ->
                val active = c == category
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (active) colors.accent else colors.cardBg)
                        .clickable { category = c }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        c,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) Color.White else colors.textSecondary
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Ranked Leaderboard Sheet
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.cardBg)
                .padding(horizontal = 14.dp)
        ) {
            if (list.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                        Text("当前分类在该交易日暂无上榜标的", fontSize = 12.sp, color = colors.textMuted)
                    }
                }
            } else {
                itemsIndexed(list) { idx, item: Top12Item ->
                    if (idx > 0) {
                        HorizontalDivider(thickness = 0.5.dp, color = colors.border)
                    }
                    val rank = idx + 1
                    val isTop3 = rank <= 3
                    val flowCol = if (isInflow) colors.up else colors.down
                    val softCol = if (isInflow) colors.upSoft else colors.downSoft
                    val barFrac = (abs(item.netFlowYi) / maxAbs).toFloat().coerceIn(0.08f, 1f)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(if (isTop3) softCol else Color.Transparent),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$rank",
                                    fontSize = 12.sp,
                                    fontWeight = if (isTop3) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isTop3) flowCol else colors.textMuted
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.name,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(item.code, fontSize = 11.sp, color = colors.textMuted)
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (item.category == "港股创新药") colors.accentSoft else colors.subtleBg)
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            item.category,
                                            fontSize = 9.sp,
                                            color = if (item.category == "港股创新药") colors.accent else colors.textSecondary
                                        )
                                    }
                                    Text("规模 ${item.aumYi}亿", fontSize = 10.sp, color = colors.textMuted)
                                }
                            }
                        }

                        Spacer(Modifier.width(8.dp))

                        Box(
                            modifier = Modifier
                                .width(92.dp)
                                .height(28.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(barFrac)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(softCol)
                            )
                            Text(
                                text = "${SeriesAggregator.formatYi(item.netFlowYi)} 亿",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = flowCol,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}
