package com.etfflow.radar.ui.components

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.etfflow.radar.data.model.AggregatedCandle
import com.etfflow.radar.data.model.SeriesAggregator
import com.etfflow.radar.ui.theme.LocalRadarColors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class VisibleStats(
    val latestPeriod: String,
    val latestFlowYi: Double,
    val visibleSumYi: Double,
    val startPeriod: String,
    val endPeriod: String,
    val count: Int
)

@Composable
fun CandlestickFlowChart(
    candles: List<AggregatedCandle>,
    showMa30: Boolean,
    showMa60: Boolean,
    showMa250: Boolean,
    onVisibleStatsChanged: (VisibleStats) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalRadarColors.current
    if (candles.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth().height(260.dp)) {
            Text("暂无 K 线数据", color = colors.textMuted, fontSize = 12.sp)
        }
        return
    }

    var visibleCount by remember(candles.size) {
        mutableIntStateOf(min(80, candles.size).coerceAtLeast(15))
    }
    var endIndex by remember(candles.size) {
        mutableIntStateOf(candles.lastIndex)
    }
    var crosshairIndex by remember { mutableStateOf<Int?>(null) }

    val startIndex = (endIndex - visibleCount + 1).coerceAtLeast(0)
    val safeEnd = endIndex.coerceIn(startIndex, candles.lastIndex)
    val slice = candles.subList(startIndex, safeEnd + 1)

    LaunchedEffect(startIndex, safeEnd, candles) {
        val latest = candles.last()
        val sum = slice.sumOf { it.netFlowYi }
        onVisibleStatsChanged(
            VisibleStats(
                latestPeriod = latest.period,
                latestFlowYi = latest.netFlowYi,
                visibleSumYi = SeriesAggregator.round2(sum),
                startPeriod = slice.first().period,
                endPeriod = slice.last().period,
                count = slice.size
            )
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        val activeIdx = crosshairIndex?.coerceIn(0, slice.lastIndex)
        val activeCandle = activeIdx?.let { slice[it] }
        if (activeCandle != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .background(colors.subtleBg, RoundedCornerShape(8.dp))
                    .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${activeCandle.period} 收 ${activeCandle.close?.let { String.format("%.2f", it) } ?: "--"} (${activeCandle.pctChg?.let { "${if (it > 0) "+" else ""}$it%" } ?: "--"})",
                    fontSize = 11.sp,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "净流入 ${SeriesAggregator.formatYi(activeCandle.netFlowYi)} 亿",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (activeCandle.netFlowYi >= 0) colors.up else colors.down
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(290.dp)
                .pointerInput(candles.size) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        crosshairIndex = null
                        if (zoom != 1f) {
                            val newCount = (visibleCount / zoom).roundToInt().coerceIn(20, candles.size)
                            visibleCount = newCount
                        }
                        if (pan.x != 0f && size.width > 0) {
                            val barPx = size.width.toFloat() / visibleCount.coerceAtLeast(1)
                            val deltaBars = (-pan.x / barPx).roundToInt()
                            if (deltaBars != 0) {
                                val minEnd = (visibleCount - 1).coerceAtMost(candles.lastIndex)
                                endIndex = (endIndex + deltaBars).coerceIn(minEnd, candles.lastIndex)
                            }
                        }
                    }
                }
                .pointerInput(slice.size) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { offset ->
                            if (size.width > 0 && slice.isNotEmpty()) {
                                val idx = ((offset.x / size.width) * slice.size).toInt().coerceIn(0, slice.lastIndex)
                                crosshairIndex = idx
                            }
                        },
                        onDrag = { change, _ ->
                            if (size.width > 0 && slice.isNotEmpty()) {
                                val idx = ((change.position.x / size.width) * slice.size).toInt().coerceIn(0, slice.lastIndex)
                                crosshairIndex = idx
                            }
                        },
                        onDragEnd = { crosshairIndex = null },
                        onDragCancel = { crosshairIndex = null }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val leftPad = 10f
                val rightPad = 90f
                val chartW = (size.width - leftPad - rightPad).coerceAtLeast(40f)
                val kTop = 12f
                val kHeight = size.height * 0.58f
                val fTop = kTop + kHeight + 22f
                val fHeight = size.height - fTop - 22f

                // Price bounds
                var minP = Double.MAX_VALUE
                var maxP = -Double.MAX_VALUE
                for (c in slice) {
                    val hi = c.high ?: c.close
                    val lo = c.low ?: c.close
                    if (hi != null) maxP = max(maxP, hi)
                    if (lo != null) minP = min(minP, lo)
                    if (showMa30 && c.ma30 != null) {
                        maxP = max(maxP, c.ma30)
                        minP = min(minP, c.ma30)
                    }
                    if (showMa60 && c.ma60 != null) {
                        maxP = max(maxP, c.ma60)
                        minP = min(minP, c.ma60)
                    }
                    if (showMa250 && c.ma250 != null) {
                        maxP = max(maxP, c.ma250)
                        minP = min(minP, c.ma250)
                    }
                }
                if (minP == Double.MAX_VALUE || maxP <= minP) {
                    minP = 0.0
                    maxP = 1.0
                }
                val pPad = (maxP - minP) * 0.05
                val pMin = minP - pPad
                val pMax = maxP + pPad
                val pSpan = (pMax - pMin).coerceAtLeast(1e-6)

                fun priceToY(p: Double): Float = kTop + ((pMax - p) / pSpan * kHeight).toFloat()

                // Grid lines & right labels
                val labelPaint = Paint().apply {
                    color = colors.textMuted.toArgb()
                    textSize = 24f
                    isAntiAlias = true
                }
                for (step in 0..3) {
                    val ratio = step / 3f
                    val y = kTop + kHeight * ratio
                    drawLine(colors.gridLine, Offset(leftPad, y), Offset(leftPad + chartW, y), strokeWidth = 1f)
                    val valP = pMax - pSpan * ratio
                    drawContext.canvas.nativeCanvas.drawText(
                        String.format("%.1f", valP),
                        leftPad + chartW + 8f,
                        y + 8f,
                        labelPaint
                    )
                }

                // Candlesticks
                val stepW = chartW / slice.size.coerceAtLeast(1)
                val candleW = (stepW * 0.66f).coerceIn(2f, 18f)

                slice.forEachIndexed { idx, c ->
                    val cx = leftPad + stepW * (idx + 0.5f)
                    val o = c.open ?: c.close
                    val cl = c.close
                    val h = c.high ?: cl
                    val l = c.low ?: cl
                    if (o != null && cl != null && h != null && l != null) {
                        val isUp = cl >= o
                        val col = if (isUp) colors.up else colors.down
                        drawLine(col, Offset(cx, priceToY(h)), Offset(cx, priceToY(l)), strokeWidth = 2f)
                        val yO = priceToY(o)
                        val yC = priceToY(cl)
                        val topY = min(yO, yC)
                        val bodyH = max(2f, kotlin.math.abs(yO - yC))
                        drawRect(
                            color = col,
                            topLeft = Offset(cx - candleW / 2f, topY),
                            size = Size(candleW, bodyH)
                        )
                    }
                }

                // Draw MAs
                fun drawMa(color: androidx.compose.ui.graphics.Color, selector: (AggregatedCandle) -> Double?) {
                    val path = Path()
                    var started = false
                    slice.forEachIndexed { idx, c ->
                        val v = selector(c)
                        if (v != null) {
                            val x = leftPad + stepW * (idx + 0.5f)
                            val y = priceToY(v)
                            if (!started) {
                                path.moveTo(x, y)
                                started = true
                            } else {
                                path.lineTo(x, y)
                            }
                        } else {
                            started = false
                        }
                    }
                    if (started) {
                        drawPath(path, color = color, style = Stroke(width = 2.2f))
                    }
                }

                if (showMa30) drawMa(colors.ma30) { it.ma30 }
                if (showMa60) drawMa(colors.ma60) { it.ma60 }
                if (showMa250) drawMa(colors.ma250) { it.ma250 }

                // Flow bars
                val maxAbsFlow = slice.maxOf { kotlin.math.abs(it.netFlowYi) }.coerceAtLeast(1.0)
                val zeroY = fTop + fHeight / 2f
                drawLine(colors.gridLine, Offset(leftPad, zeroY), Offset(leftPad + chartW, zeroY), strokeWidth = 1.5f)

                slice.forEachIndexed { idx, c ->
                    val cx = leftPad + stepW * (idx + 0.5f)
                    val barH = ((kotlin.math.abs(c.netFlowYi) / maxAbsFlow) * (fHeight / 2f)).toFloat().coerceAtLeast(1.5f)
                    val isPos = c.netFlowYi >= 0
                    drawRect(
                        color = if (isPos) colors.up else colors.down,
                        topLeft = Offset(cx - candleW / 2f, if (isPos) zeroY - barH else zeroY),
                        size = Size(candleW, barH)
                    )
                }

                // Bottom date labels (start & end)
                drawContext.canvas.nativeCanvas.drawText(
                    slice.first().period,
                    leftPad,
                    size.height - 2f,
                    labelPaint
                )
                drawContext.canvas.nativeCanvas.drawText(
                    slice.last().period,
                    leftPad + chartW - 110f,
                    size.height - 2f,
                    labelPaint
                )

                // Crosshair
                if (activeIdx != null) {
                    val cx = leftPad + stepW * (activeIdx + 0.5f)
                    drawLine(
                        color = colors.accent,
                        start = Offset(cx, kTop),
                        end = Offset(cx, fTop + fHeight),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    )
                }
            }
        }
    }
}
