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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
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
import com.etfflow.radar.data.model.BasketManifestItem
import com.etfflow.radar.data.model.PeriodFreq
import com.etfflow.radar.data.model.SeriesAggregator
import com.etfflow.radar.ui.RadarUiState
import com.etfflow.radar.ui.components.CandlestickFlowChart
import com.etfflow.radar.ui.components.VisibleStats
import com.etfflow.radar.ui.theme.LocalRadarColors

@Composable
fun DashboardScreen(
    state: RadarUiState,
    onSelectBasket: (String) -> Unit,
    onRefreshIntraday: () -> Unit,
    onOpenStockConnect: () -> Unit
) {
    val colors = LocalRadarColors.current
    var freq by remember { mutableStateOf(PeriodFreq.D) }
    var showMa30 by remember { mutableStateOf(true) }
    var showMa60 by remember { mutableStateOf(true) }
    var showMa250 by remember { mutableStateOf(true) }
    var visibleStats by remember { mutableStateOf<VisibleStats?>(null) }
    var breakdownExpanded by remember { mutableStateOf(false) }

    val activeSeries = state.seriesCache[state.selectedBasketId]
    val candles = remember(activeSeries, freq) {
        activeSeries?.let { SeriesAggregator.aggregateCandles(it.parsedRecords(), freq) } ?: emptyList()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(2.dp)) }

        // 1. Intraday Watchlist strip
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.cardBg)
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (state.intraday?.isTrading == true) "盘中实时放量对照" else "盘中/收盘放量对照",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = state.intraday?.updatedAt?.takeLast(8) ?: "--:--:--",
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                        IconButton(onClick = onRefreshIntraday, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (state.intraday?.items ?: emptyList()).forEach { item ->
                        val pctCol = if (item.pctChg >= 0) colors.up else colors.down
                        Column(
                            modifier = Modifier
                                .width(148.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (item.featured) colors.accentSoft else colors.subtleBg)
                                .border(1.dp, if (item.featured) colors.accent.copy(alpha = 0.5f) else colors.border, RoundedCornerShape(8.dp))
                                .clickable { if (item.basketId != "other") onSelectBasket(item.basketId) }
                                .padding(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(item.name, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = colors.textPrimary, modifier = Modifier.weight(1f))
                                if (item.isSurge) {
                                    Icon(Icons.Default.LocalFireDepartment, contentDescription = "放量", tint = colors.up, modifier = Modifier.size(14.dp))
                                }
                            }
                            Text(
                                text = "${String.format("%.3f", item.price)} (${if (item.pctChg > 0) "+" else ""}${item.pctChg}%)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = pctCol
                            )
                            Text(
                                text = "额 ${item.amountYi}亿 · 量比 ${item.volumeRatio?.let { "${it}x" } ?: "--"}",
                                fontSize = 10.sp,
                                color = if (item.isSurge) colors.up else colors.textMuted
                            )
                        }
                    }
                }
            }
        }

        // 2. Basket Selector (Featured HK Biopharma first!)
        item {
            val baskets = state.manifest?.baskets ?: emptyList()
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                baskets.forEach { b ->
                    BasketChip(
                        item = b,
                        selected = b.id == state.selectedBasketId,
                        onClick = { onSelectBasket(b.id) }
                    )
                }
            }
        }

        // 3. Main Candlestick + Flow Chart Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.cardBg)
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${activeSeries?.basketName ?: "港股创新药"} 资金流向",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "基准：${activeSeries?.benchmarkName ?: "--"}",
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                    }
                }

                visibleStats?.let { st ->
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "当期(${st.latestPeriod}): ${SeriesAggregator.formatYi(st.latestFlowYi)}亿",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (st.latestFlowYi >= 0) colors.up else colors.down
                        )
                        Text(
                            text = "可见(${st.count}根): ${SeriesAggregator.formatYi(st.visibleSumYi)}亿",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (st.visibleSumYi >= 0) colors.up else colors.down
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Period & MA controls
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PeriodFreq.entries.forEach { f ->
                        val active = f == freq
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) colors.textPrimary else colors.subtleBg)
                                .clickable { freq = f }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(f.label, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = if (active) colors.cardBg else colors.textSecondary)
                        }
                    }
                    MaToggle("MA30", showMa30, colors.ma30) { showMa30 = !showMa30 }
                    MaToggle("MA60", showMa60, colors.ma60) { showMa60 = !showMa60 }
                    MaToggle("MA250", showMa250, colors.ma250) { showMa250 = !showMa250 }
                }

                Spacer(Modifier.height(8.dp))

                CandlestickFlowChart(
                    candles = candles,
                    showMa30 = showMa30,
                    showMa60 = showMa60,
                    showMa250 = showMa250,
                    onVisibleStatsChanged = { visibleStats = it }
                )

                Text(
                    text = "手势：单指左右拖动 · 双指捏合缩放 · 长按十字准星看单日明细",
                    fontSize = 10.sp,
                    color = colors.textMuted
                )
            }
        }

        // 4. Stock Connect Quick Card
        state.stockConnect?.let { sc ->
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardBg)
                        .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                        .clickable { onOpenStockConnect() }
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("南向净买入 (${sc.latestSouthbound?.date ?: "--"})", fontSize = 11.sp, color = colors.textMuted)
                        val sb = sc.latestSouthbound?.netBuyYi
                        Text(
                            text = "${SeriesAggregator.formatYi(sb)} 亿港元",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = if ((sb ?: 0.0) >= 0) colors.up else colors.down
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("北向总成交 (${sc.latestNorthbound?.date ?: "--"})", fontSize = 11.sp, color = colors.textMuted)
                        Text(
                            text = "${sc.latestNorthbound?.totalAmtYi?.let { String.format("%.1f", it) } ?: "--"} 亿 (${sc.latestNorthbound?.activityRatio20d ?: "--"}x)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }

        // 5. Basket Breakdown Card
        activeSeries?.let { series ->
            item {
                val items = if (breakdownExpanded) series.breakdown else series.breakdown.take(6)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.cardBg)
                        .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${series.basketName} 篮子成分 (${series.etfCount}只)",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(series.latestDate ?: "--", fontSize = 11.sp, color = colors.textMuted)
                    }
                    Spacer(Modifier.height(8.dp))
                    items.forEach { bd ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bd.name, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${bd.code} · 规模 ${bd.aumYi}亿", fontSize = 10.sp, color = colors.textMuted)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${SeriesAggregator.formatYi(bd.netFlowYi)} 亿",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (bd.netFlowYi > 0) colors.up else if (bd.netFlowYi < 0) colors.down else colors.textMuted
                                )
                                Text(
                                    text = "${SeriesAggregator.formatYi(bd.shareChangeYi)} 亿份",
                                    fontSize = 10.sp,
                                    color = colors.textMuted
                                )
                            }
                        }
                    }
                    if (series.breakdown.size > 6) {
                        TextButton(onClick = { breakdownExpanded = !breakdownExpanded }) {
                            Text(if (breakdownExpanded) "收起" else "显示全部 ${series.breakdown.size} 只", fontSize = 12.sp, color = colors.accent)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun BasketChip(item: BasketManifestItem, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalRadarColors.current
    val bg = when {
        selected && item.featured -> colors.accent
        selected -> colors.textPrimary
        item.featured -> colors.accentSoft
        else -> colors.cardBg
    }
    val fg = if (selected) Color.White else colors.textPrimary
    val flowColor = if (selected) Color.White.copy(alpha = 0.9f) else if (item.latestFlowYi >= 0) colors.up else colors.down

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, if (item.featured) colors.accent else colors.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (item.featured) {
            Icon(Icons.Default.Star, contentDescription = null, tint = if (selected) Color.White else colors.accent, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(3.dp))
        }
        Text(item.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg)
        Spacer(Modifier.width(5.dp))
        Text("${SeriesAggregator.formatYi(item.latestFlowYi)}亿", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = flowColor)
    }
}

@Composable
private fun MaToggle(label: String, active: Boolean, color: Color, onClick: () -> Unit) {
    val colors = LocalRadarColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, if (active) color else colors.border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = if (active) color else colors.textMuted)
    }
}
