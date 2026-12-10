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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.HorizontalDivider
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
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Spacer(Modifier.height(2.dp)) }

        // 1. Intraday Watchlist Ribbon
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.cardBg)
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (state.intraday?.isTrading == true) "盘中放量追踪" else "收盘成交对照",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (state.intraday?.isTrading == true) colors.down else colors.textMuted)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = state.intraday?.updatedAt?.takeLast(8) ?: "--:--:--",
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                        IconButton(onClick = onRefreshIntraday, modifier = Modifier.size(28.dp)) {
                            Icon(
                                Icons.Outlined.Refresh,
                                contentDescription = "刷新",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    (state.intraday?.items ?: emptyList()).forEach { item ->
                        val pctCol = if (item.pctChg >= 0) colors.up else colors.down
                        Column(
                            modifier = Modifier
                                .width(154.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (item.featured) colors.accentSoft else colors.subtleBg)
                                .clickable { if (item.basketId != "other") onSelectBasket(item.basketId) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    item.name,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                if (item.isSurge) {
                                    Spacer(Modifier.width(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(colors.upSoft)
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            "放量",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.up
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Text(
                                    text = String.format("%.3f", item.price),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "${if (item.pctChg > 0) "+" else ""}${item.pctChg}%",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = pctCol
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "量比 ${item.volumeRatio?.let { "${it}x" } ?: "--"}  额 ${item.amountYi}亿",
                                fontSize = 10.sp,
                                color = if (item.isSurge) colors.up else colors.textMuted
                            )
                        }
                    }
                }
            }
        }

        // 2. Basket Selector Pills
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

        // 3. Main Hero Chart Sheet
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
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeSeries?.basketName ?: "港股创新药",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = activeSeries?.benchmarkName ?: "--",
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                    }
                    visibleStats?.let { st ->
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "区间累计",
                                fontSize = 11.sp,
                                color = colors.textMuted
                            )
                            Text(
                                text = "${SeriesAggregator.formatYi(st.visibleSumYi)} 亿",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (st.visibleSumYi >= 0) colors.up else colors.down
                            )
                        }
                    }
                }

                visibleStats?.let { st ->
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = SeriesAggregator.formatYi(st.latestFlowYi),
                            fontSize = 30.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (st.latestFlowYi >= 0) colors.up else colors.down
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "亿",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (st.latestFlowYi >= 0) colors.up else colors.down,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "${st.latestPeriod} (${st.count}根)",
                            fontSize = 11.sp,
                            color = colors.textMuted,
                            modifier = Modifier.padding(bottom = 5.dp)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Period & MA controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.subtleBg)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        PeriodFreq.entries.forEach { f ->
                            val active = f == freq
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (active) colors.textPrimary else Color.Transparent)
                                    .clickable { freq = f }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    f.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) colors.cardBg else colors.textSecondary
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MaLegendDot("MA30", showMa30, colors.ma30) { showMa30 = !showMa30 }
                        MaLegendDot("MA60", showMa60, colors.ma60) { showMa60 = !showMa60 }
                        MaLegendDot("MA250", showMa250, colors.ma250) { showMa250 = !showMa250 }
                    }
                }

                Spacer(Modifier.height(10.dp))

                CandlestickFlowChart(
                    candles = candles,
                    showMa30 = showMa30,
                    showMa60 = showMa60,
                    showMa250 = showMa250,
                    onVisibleStatsChanged = { visibleStats = it }
                )
            }
        }

        // 4. Stock Connect Quick Strip
        state.stockConnect?.let { sc ->
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.cardBg)
                        .clickable { onOpenStockConnect() }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("南向港股通", fontSize = 11.sp, color = colors.textMuted)
                        Spacer(Modifier.height(2.dp))
                        val sb = sc.latestSouthbound?.netBuyYi
                        Text(
                            text = "${SeriesAggregator.formatYi(sb)} 亿港元",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if ((sb ?: 0.0) >= 0) colors.up else colors.down
                        )
                    }
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .width(0.5.dp)
                            .height(34.dp)
                            .background(colors.border)
                    )
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text("北向总成交", fontSize = 11.sp, color = colors.textMuted)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${sc.latestNorthbound?.totalAmtYi?.let { String.format("%.1f", it) } ?: "--"} 亿",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "活跃度 ${sc.latestNorthbound?.activityRatio20d ?: "--"}x",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.accent
                        )
                    }
                }
            }
        }

        // 5. Basket Constituent Breakdown Sheet
        activeSeries?.let { series ->
            item {
                val items = if (breakdownExpanded) series.breakdown else series.breakdown.take(6)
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
                        Text(
                            text = "成分 ETF 拆解 (${series.etfCount}只)",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(series.latestDate ?: "--", fontSize = 11.sp, color = colors.textMuted)
                    }
                    Spacer(Modifier.height(8.dp))
                    items.forEachIndexed { idx, bd ->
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    bd.name,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${bd.code}  规模 ${bd.aumYi}亿",
                                    fontSize = 11.sp,
                                    color = colors.textMuted
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${SeriesAggregator.formatYi(bd.netFlowYi)} 亿",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (bd.netFlowYi > 0) colors.up else if (bd.netFlowYi < 0) colors.down else colors.textMuted
                                )
                                Text(
                                    text = "${SeriesAggregator.formatYi(bd.shareChangeYi)} 亿份",
                                    fontSize = 11.sp,
                                    color = colors.textMuted
                                )
                            }
                        }
                    }
                    if (series.breakdown.size > 6) {
                        TextButton(onClick = { breakdownExpanded = !breakdownExpanded }) {
                            Text(
                                if (breakdownExpanded) "收起" else "查看全部 ${series.breakdown.size} 只",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.accent
                            )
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
    val bg = if (selected) colors.accent else colors.cardBg
    val fg = if (selected) Color.White else colors.textPrimary
    val flowColor = if (selected) Color.White.copy(alpha = 0.92f) else if (item.latestFlowYi >= 0) colors.up else colors.down

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(item.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg)
        Spacer(Modifier.width(5.dp))
        Text("${SeriesAggregator.formatYi(item.latestFlowYi)}亿", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = flowColor)
    }
}

@Composable
private fun MaLegendDot(label: String, active: Boolean, color: Color, onClick: () -> Unit) {
    val colors = LocalRadarColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (active) color else colors.textMuted.copy(alpha = 0.35f))
        )
        Spacer(Modifier.width(4.dp))
        Text(
            label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = if (active) colors.textPrimary else colors.textMuted
        )
    }
}
