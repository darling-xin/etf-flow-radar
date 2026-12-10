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
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(2.dp)) }

        // Toggle Southbound vs Northbound
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val sbLatest = data.latestSouthbound
                val nbLatest = data.latestNorthbound
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardBg)
                        .border(1.5.dp, if (isSouth) colors.accent else colors.border, RoundedCornerShape(12.dp))
                        .clickable { isSouth = true }
                        .padding(12.dp)
                ) {
                    Text("南向资金 (港股通)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Text(
                        text = "${SeriesAggregator.formatYi(sbLatest?.netBuyYi)} 亿",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = if ((sbLatest?.netBuyYi ?: 0.0) >= 0) colors.up else colors.down
                    )
                    Text("沪 ${SeriesAggregator.formatYi(sbLatest?.shNetYi)} · 深 ${SeriesAggregator.formatYi(sbLatest?.szNetYi)}", fontSize = 10.sp, color = colors.textMuted)
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardBg)
                        .border(1.5.dp, if (!isSouth) colors.accent else colors.border, RoundedCornerShape(12.dp))
                        .clickable { isSouth = false }
                        .padding(12.dp)
                ) {
                    Text("北向成交 (陆股通)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Text(
                        text = "${nbLatest?.totalAmtYi?.let { String.format("%.1f", it) } ?: "--"} 亿",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text("20日均额 ${nbLatest?.activityRatio20d ?: "--"}x", fontSize = 10.sp, color = colors.accent)
                }
            }
        }

        if (isSouth) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardBg)
                        .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Text("南向净买入与港股基准联动", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("hk_biopharma" to "港股创新药", "hstech" to "恒生科技", "hsi" to "恒生指数").forEach { (k, label) ->
                            val active = benchKey == k
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (active) colors.accent else colors.subtleBg)
                                    .clickable { benchKey = k }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(label, fontSize = 11.sp, color = if (active) Color.White else colors.textSecondary)
                            }
                        }
                        PeriodFreq.entries.forEach { f ->
                            val active = freq == f
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (active) colors.textPrimary else colors.subtleBg)
                                    .clickable { freq = f }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(f.label.replace("K", ""), fontSize = 11.sp, color = if (active) colors.cardBg else colors.textSecondary)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    SouthboundChart(items = sbAgg)
                }
            }

            items(sbRecords.reversed().take(20)) { r ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.cardBg)
                        .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(r.date, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                        Text("沪 ${SeriesAggregator.formatYi(r.shNetYi)} · 深 ${SeriesAggregator.formatYi(r.szNetYi)}", fontSize = 10.sp, color = colors.textMuted)
                    }
                    Text(
                        text = "${SeriesAggregator.formatYi(r.netBuyYi)} 亿港元",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if ((r.netBuyYi ?: 0.0) >= 0) colors.up else colors.down
                    )
                }
            }
        } else {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accentSoft)
                        .border(1.dp, colors.accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Text("北向披露口径说明 (2024-08-19 切换)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.accent)
                    Spacer(Modifier.height(4.dp))
                    Text(data.northboundNote, fontSize = 11.sp, color = colors.textSecondary)
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardBg)
                        .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Text("北向每日总成交额 & 历史净买入", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    NorthboundChart(items = nbRecords, cutoffDate = data.northboundCutoffDate)
                }
            }

            items(nbRecords.reversed().take(20)) { r ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.cardBg)
                        .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(r.date, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                        Text("沪股通 ${r.shAmtYi ?: "--"} · 深股通 ${r.szAmtYi ?: "--"}", fontSize = 10.sp, color = colors.textMuted)
                    }
                    Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                        Text("${r.totalAmtYi?.let { String.format("%.1f", it) } ?: "--"} 亿", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        Text("活跃度 ${r.activityRatio20d ?: "--"}x", fontSize = 10.sp, color = colors.accent)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
