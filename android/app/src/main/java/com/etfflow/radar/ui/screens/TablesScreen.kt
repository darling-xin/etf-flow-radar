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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.etfflow.radar.data.model.BasketManifestItem
import com.etfflow.radar.data.model.BasketMatrixPayload
import com.etfflow.radar.data.model.CrossBasketPayload
import com.etfflow.radar.data.model.PeriodFreq
import com.etfflow.radar.data.model.SeriesAggregator
import com.etfflow.radar.ui.theme.LocalRadarColors
import kotlin.math.abs

private data class CellDetail(
    val etfName: String,
    val code: String,
    val period: String,
    val endShares: Double?,
    val changeShares: Double?,
    val changePct: Double?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TablesScreen(
    baskets: List<BasketManifestItem>,
    selectedBasketId: String,
    onSelectBasket: (String) -> Unit,
    crossBasket: CrossBasketPayload?,
    matrix: BasketMatrixPayload?
) {
    val colors = LocalRadarColors.current
    var showMatrix by remember { mutableStateOf(true) }
    var freq by remember { mutableStateOf(PeriodFreq.D) }
    var selectedCell by remember { mutableStateOf<CellDetail?>(null) }

    val horizScroll = rememberScrollState()

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(10.dp))

        // Segmented Mode Switch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.subtleBg)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(true to "ETF 份额矩阵", false to "跨篮子汇总").forEach { (isMat, label) ->
                val active = showMatrix == isMat
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (active) colors.cardBg else Color.Transparent)
                        .clickable { showMatrix = isMat }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) colors.accent else colors.textSecondary
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PeriodFreq.entries.forEach { f ->
                val active = freq == f
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (active) colors.textPrimary else colors.cardBg)
                        .clickable { freq = f }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        f.label.replace("K", ""),
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) colors.cardBg else colors.textSecondary
                    )
                }
            }
            if (showMatrix) {
                baskets.forEach { b ->
                    val active = b.id == selectedBasketId
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) colors.accent else colors.cardBg)
                            .clickable { onSelectBasket(b.id) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            b.name,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) Color.White else colors.textSecondary
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (showMatrix) {
            if (matrix == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.cardBg)
                        .padding(24.dp)
                ) {
                    Text("正在加载份额矩阵...", color = colors.textMuted, fontSize = 13.sp)
                }
            } else {
                val rows = (matrix.periods[freq.code] ?: emptyList()).take(40)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.cardBg)
                ) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.subtleBg)
                    ) {
                        Box(modifier = Modifier.width(86.dp).padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Text("日期", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
                        }
                        Row(modifier = Modifier.weight(1f).horizontalScroll(horizScroll)) {
                            matrix.etfs.forEach { e ->
                                Column(
                                    modifier = Modifier.width(80.dp).padding(vertical = 8.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(e.name, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = colors.textPrimary)
                                    Text(e.code, fontSize = 9.sp, color = colors.textMuted)
                                }
                            }
                            Box(modifier = Modifier.width(82.dp).padding(vertical = 8.dp, horizontal = 4.dp), contentAlignment = Alignment.Center) {
                                Text("合计(${matrix.etfCount})", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                            }
                        }
                    }

                    LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        itemsIndexed(rows) { idx, r ->
                            if (idx > 0) {
                                HorizontalDivider(thickness = 0.5.dp, color = colors.border)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.width(86.dp).padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Text(r.period, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = colors.textSecondary)
                                }
                                Row(modifier = Modifier.weight(1f).horizontalScroll(horizScroll)) {
                                    matrix.etfs.forEach { e ->
                                        val cell = r.cells[e.code]
                                        val endS = cell?.getOrNull(0)
                                        val chgS = cell?.getOrNull(1)
                                        val pctS = cell?.getOrNull(2)
                                        val chgCol = when {
                                            chgS == null -> colors.textMuted
                                            chgS > 0.05 -> colors.up
                                            chgS < -0.05 -> colors.down
                                            else -> colors.textMuted
                                        }
                                        Column(
                                            modifier = Modifier
                                                .width(80.dp)
                                                .clickable {
                                                    selectedCell = CellDetail(e.name, e.code, r.period, endS, chgS, pctS)
                                                }
                                                .padding(vertical = 8.dp, horizontal = 4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(endS?.let { String.format("%.1f", it) } ?: "--", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                                            Text(
                                                text = when {
                                                    chgS == null -> "--"
                                                    abs(chgS) < 0.05 -> "不变"
                                                    else -> SeriesAggregator.formatYi(chgS)
                                                },
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = chgCol
                                            )
                                        }
                                    }
                                    // Strict Chinese Red=Inflow / Green=Outflow on total column
                                    Box(
                                        modifier = Modifier
                                            .width(82.dp)
                                            .background(
                                                when {
                                                    r.totalChangeYi > 0 -> colors.upSoft
                                                    r.totalChangeYi < 0 -> colors.downSoft
                                                    else -> colors.cardBg
                                                }
                                            )
                                            .padding(vertical = 12.dp, horizontal = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            SeriesAggregator.formatYi(r.totalChangeYi),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (r.totalChangeYi > 0) colors.up else if (r.totalChangeYi < 0) colors.down else colors.textMuted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (crossBasket == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.cardBg)
                        .padding(24.dp)
                ) {
                    Text("正在加载跨篮子汇总...", color = colors.textMuted, fontSize = 13.sp)
                }
            } else {
                val rows = (crossBasket.periods[freq.code] ?: emptyList()).take(40)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.cardBg)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.subtleBg)
                    ) {
                        Box(modifier = Modifier.width(86.dp).padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Text("日期", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
                        }
                        Row(modifier = Modifier.weight(1f).horizontalScroll(horizScroll)) {
                            crossBasket.columns.forEach { c ->
                                Text(
                                    c.name,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (c.featured) colors.accent else colors.textPrimary,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(84.dp).padding(horizontal = 8.dp, vertical = 10.dp)
                                )
                            }
                            Text(
                                "7宽基合计",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(88.dp).padding(horizontal = 8.dp, vertical = 10.dp)
                            )
                        }
                    }

                    LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        itemsIndexed(rows) { idx, r ->
                            if (idx > 0) {
                                HorizontalDivider(thickness = 0.5.dp, color = colors.border)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.width(86.dp).padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    Text(r.period, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = colors.textSecondary)
                                }
                                Row(modifier = Modifier.weight(1f).horizontalScroll(horizScroll)) {
                                    crossBasket.columns.forEach { c ->
                                        val v = r.values[c.id] ?: 0.0
                                        Text(
                                            SeriesAggregator.formatYi(v),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (v > 0) colors.up else if (v < 0) colors.down else colors.textMuted,
                                            textAlign = TextAlign.End,
                                            modifier = Modifier.width(84.dp).padding(horizontal = 8.dp, vertical = 10.dp)
                                        )
                                    }
                                    Text(
                                        SeriesAggregator.formatYi(r.broadTotal),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (r.broadTotal > 0) colors.up else if (r.broadTotal < 0) colors.down else colors.textMuted,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier
                                            .width(88.dp)
                                            .background(
                                                if (r.broadTotal > 0) colors.upSoft
                                                else if (r.broadTotal < 0) colors.downSoft
                                                else colors.cardBg
                                            )
                                            .padding(horizontal = 8.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }

    selectedCell?.let { detail ->
        ModalBottomSheet(onDismissRequest = { selectedCell = null }, containerColor = colors.cardBg) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("${detail.etfName} (${detail.code})", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                Text("交易周期 ${detail.period}", fontSize = 12.sp, color = colors.textMuted)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.pageBg)
                            .padding(12.dp)
                    ) {
                        Text("期末份额", fontSize = 11.sp, color = colors.textMuted)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${detail.endShares?.let { String.format("%.2f", it) } ?: "--"}亿",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.pageBg)
                            .padding(12.dp)
                    ) {
                        Text("净申赎", fontSize = 11.sp, color = colors.textMuted)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${SeriesAggregator.formatYi(detail.changeShares)}亿",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if ((detail.changeShares ?: 0.0) >= 0) colors.up else colors.down
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.pageBg)
                            .padding(12.dp)
                    ) {
                        Text("变化率", fontSize = 11.sp, color = colors.textMuted)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            detail.changePct?.let { "${if (it > 0) "+" else ""}$it%" } ?: "--",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accent
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
