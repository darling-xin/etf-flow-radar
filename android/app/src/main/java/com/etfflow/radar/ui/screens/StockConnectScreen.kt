package com.etfflow.radar.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.etfflow.radar.data.model.PeriodFreq
import com.etfflow.radar.data.model.SeriesAggregator
import com.etfflow.radar.data.model.StockConnectPayload
import com.etfflow.radar.ui.components.NorthboundChart
import com.etfflow.radar.ui.components.SouthboundChart
import com.etfflow.radar.ui.theme.LocalRadarColors

@Composable
fun StockConnectScreen(data: StockConnectPayload?) {
    val colors = LocalRadarColors.current
    if (data == null) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            Text("正在加载南北向资金数据...", color = colors.textMuted)
        }
        return
    }

    var isSouth by remember { mutableStateOf(true) }
    var freq by remember { mutableStateOf(PeriodFreq.D) }
    var benchKey by remember { mutableStateOf("hk_biopharma") }

    val sbRecords = remember(data) { data.parsedSouthbound() }
    val nbRecords = remember(data) { data.parsedNorthbound() }
    val sbBench = remember(data, benchKey) { data.parsedBenchmark(benchKey) }
    val sbAgg = remember(sbRecords, sbBench, freq) {
        SeriesAggregator.aggregateSouthbound(sbRecords, sbBench, freq)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Spacer(Modifier.height(2.dp)) }

        // Dual Summary Switch Cards
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val sbLatest = data.latestSouthbound
                val nbLatest = data.latestNorthbound

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.cardBg)
                        .alpha(if (isSouth) 1f else 0.78f)
                        .clickable { isSouth = true }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(if (isSouth) colors.accent else Color.Transparent)
                    )
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("南向港股通", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${SeriesAggregator.formatYi(sbLatest?.netBuyYi)} 亿港元",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if ((sbLatest?.netBuyYi ?: 0.0) >= 0) colors.up else colors.down
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "沪 ${SeriesAggregator.formatYi(sbLatest?.shNetYi)}  深 ${SeriesAggregator.formatYi(sbLatest?.szNetYi)}",
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.cardBg)
                        .alpha(if (!isSouth) 1f else 0.78f)
                        .clickable { isSouth = false }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(if (!isSouth) colors.accent else Color.Transparent)
                    )
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("北向陆股通", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${nbLatest?.totalAmtYi?.let { String.format("%.1f", it) } ?: "--"} 亿",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "20日均额 ${nbLatest?.activityRatio20d ?: "--"}x",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.accent
                        )
                    }
                }
            }
        }

        if (isSouth) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.cardBg)
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("南向净买入与港股基准", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                        data.latestSouthbound?.cumNetYi?.let { cum ->
                            Text(
                                text = "累计 ${String.format("%.1f", cum)} 亿",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.up
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("hk_biopharma" to "港股创新药", "hstech" to "恒生科技", "hsi" to "恒生指数").forEach { (k, label) ->
                            val active = benchKey == k
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (active) colors.accent else colors.subtleBg)
                                    .clickable { benchKey = k }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (active) Color.White else colors.textSecondary
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.subtleBg)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        PeriodFreq.entries.forEach { f ->
                            val active = freq == f
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (active) colors.cardBg else Color.Transparent)
                                    .clickable { freq = f }
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    f.label.replace("K", ""),
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) colors.accent else colors.textSecondary
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    SouthboundChart(items = sbAgg)
                }
            }

            // Disclosure callout
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accentSoft)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        Icons.Outlined.Info,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp).padding(top = 1.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "北向口径提示：2024-08-19 起改为每日总成交额与20日活跃度追踪",
                        fontSize = 12.sp,
                        color = colors.textPrimary
                    )
                }
            }

            // Recent Trading Days Sheet
            item {
                val recent = sbRecords.reversed().take(15)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.cardBg)
                        .padding(16.dp)
                ) {
                    Text("近期交易日明细", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    recent.forEachIndexed { idx, r ->
                        if (idx > 0) {
                            HorizontalDivider(thickness = 0.5.dp, color = colors.border)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(r.date, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                                Text(
                                    "沪 ${SeriesAggregator.formatYi(r.shNetYi)}  深 ${SeriesAggregator.formatYi(r.szNetYi)}",
                                    fontSize = 11.sp,
                                    color = colors.textMuted
                                )
                            }
                            Text(
                                text = "${SeriesAggregator.formatYi(r.netBuyYi)} 亿港元",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if ((r.netBuyYi ?: 0.0) >= 0) colors.up else colors.down
                            )
                        }
                    }
                }
            }
        } else {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accentSoft)
                        .padding(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        Icons.Outlined.Info,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("北向披露口径说明 (2024-08-19 切换)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.accent)
                        Spacer(Modifier.height(3.dp))
                        Text(data.northboundNote, fontSize = 11.sp, color = colors.textSecondary)
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.cardBg)
                        .padding(16.dp)
                ) {
                    Text("北向每日总成交额与历史净买入", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                    Spacer(Modifier.height(10.dp))
                    NorthboundChart(items = nbRecords, cutoffDate = data.northboundCutoffDate)
                }
            }

            item {
                val recentNb = nbRecords.reversed().take(15)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.cardBg)
                        .padding(16.dp)
                ) {
                    Text("近期北向成交明细", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    recentNb.forEachIndexed { idx, r ->
                        if (idx > 0) {
                            HorizontalDivider(thickness = 0.5.dp, color = colors.border)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(r.date, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                                Text(
                                    "沪股通 ${r.shAmtYi ?: "--"}  深股通 ${r.szAmtYi ?: "--"}",
                                    fontSize = 11.sp,
                                    color = colors.textMuted
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "${r.totalAmtYi?.let { String.format("%.1f", it) } ?: "--"} 亿",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                Text("活跃度 ${r.activityRatio20d ?: "--"}x", fontSize = 11.sp, color = colors.accent)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
