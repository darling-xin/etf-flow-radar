package com.etfflow.radar.ui.components

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.etfflow.radar.data.model.AggregatedSouthbound
import com.etfflow.radar.data.model.NorthboundRecord
import com.etfflow.radar.ui.theme.LocalRadarColors
import kotlin.math.max
import kotlin.math.min

@Composable
fun SouthboundChart(
    items: List<AggregatedSouthbound>,
    modifier: Modifier = Modifier
) {
    val colors = LocalRadarColors.current
    val slice = items.takeLast(120)
    if (slice.isEmpty()) return

    Canvas(modifier = modifier.fillMaxWidth().height(250.dp)) {
        val leftPad = 10f
        val rightPad = 84f
        val chartW = (size.width - leftPad - rightPad).coerceAtLeast(40f)
        val topH = size.height * 0.45f
        val barTop = topH + 26f
        val barH = size.height - barTop - 22f

        val benchVals = slice.mapNotNull { it.benchClose }
        val bMin = (benchVals.minOrNull() ?: 0.0) * 0.98
        val bMax = (benchVals.maxOrNull() ?: 1.0) * 1.02
        val bSpan = (bMax - bMin).coerceAtLeast(1e-6)

        val stepW = chartW / slice.size.coerceAtLeast(1)
        val barW = (stepW * 0.65f).coerceIn(2f, 14f)

        val labelPaint = Paint().apply {
            color = colors.textMuted.toArgb()
            textSize = 24f
            isAntiAlias = true
        }

        drawLine(colors.gridLine, Offset(leftPad, 12f), Offset(leftPad + chartW, 12f))
        drawLine(colors.gridLine, Offset(leftPad, topH), Offset(leftPad + chartW, topH))

        // Benchmark line
        val path = Path()
        var started = false
        slice.forEachIndexed { i, it ->
            val v = it.benchClose
            if (v != null) {
                val x = leftPad + stepW * (i + 0.5f)
                val y = 12f + ((bMax - v) / bSpan * (topH - 16f)).toFloat()
                if (!started) {
                    path.moveTo(x, y); started = true
                } else {
                    path.lineTo(x, y)
                }
            }
        }
        if (started) {
            drawPath(path, Color(0xFF2563EB), style = Stroke(width = 3f))
        }

        // Net buy bars
        val maxAbs = slice.maxOf { kotlin.math.abs(it.netBuyYi) }.coerceAtLeast(1.0)
        val zeroY = barTop + barH / 2f
        drawLine(colors.gridLine, Offset(leftPad, zeroY), Offset(leftPad + chartW, zeroY), strokeWidth = 1.5f)

        slice.forEachIndexed { i, it ->
            val cx = leftPad + stepW * (i + 0.5f)
            val h = ((kotlin.math.abs(it.netBuyYi) / maxAbs) * (barH / 2f)).toFloat().coerceAtLeast(2f)
            val isPos = it.netBuyYi >= 0
            drawRect(
                color = if (isPos) colors.up else colors.down,
                topLeft = Offset(cx - barW / 2f, if (isPos) zeroY - h else zeroY),
                size = Size(barW, h)
            )
        }

        drawContext.canvas.nativeCanvas.drawText(slice.first().period, leftPad, size.height - 2f, labelPaint)
        drawContext.canvas.nativeCanvas.drawText(slice.last().period, leftPad + chartW - 110f, size.height - 2f, labelPaint)
    }
}

@Composable
fun NorthboundChart(
    items: List<NorthboundRecord>,
    cutoffDate: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalRadarColors.current
    val slice = items.takeLast(200)
    if (slice.isEmpty()) return

    Canvas(modifier = modifier.fillMaxWidth().height(250.dp)) {
        val leftPad = 10f
        val rightPad = 76f
        val chartW = (size.width - leftPad - rightPad).coerceAtLeast(40f)
        val topH = size.height * 0.54f
        val botTop = topH + 22f
        val botH = size.height - botTop - 22f

        val maxAmt = slice.maxOf { it.totalAmtYi ?: 0.0 }.coerceAtLeast(1.0)
        val stepW = chartW / slice.size.coerceAtLeast(1)
        val barW = (stepW * 0.65f).coerceIn(2f, 12f)

        val labelPaint = Paint().apply {
            color = colors.textMuted.toArgb()
            textSize = 24f
            isAntiAlias = true
        }

        // Total turnover bars
        slice.forEachIndexed { i, r ->
            val amt = r.totalAmtYi ?: 0.0
            val cx = leftPad + stepW * (i + 0.5f)
            val h = ((amt / maxAmt) * topH).toFloat().coerceAtLeast(1.5f)
            drawRect(
                color = Color(0xFF3B82F6).copy(alpha = 0.72f),
                topLeft = Offset(cx - barW / 2f, 10f + topH - h),
                size = Size(barW, h)
            )
        }

        // Cutoff dashed line
        val cutoffIdx = slice.indexOfFirst { it.date >= cutoffDate }
        if (cutoffIdx >= 0) {
            val x = leftPad + stepW * (cutoffIdx + 0.5f)
            drawLine(
                color = colors.accent,
                start = Offset(x, 8f),
                end = Offset(x, botTop + botH),
                strokeWidth = 2.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
            )
        }

        // Pre-cutoff net buy bars
        val maxAbsNet = slice.mapNotNull { it.netBuyYi?.let { v -> kotlin.math.abs(v) } }.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
        val zeroY = botTop + botH / 2f
        drawLine(colors.gridLine, Offset(leftPad, zeroY), Offset(leftPad + chartW, zeroY))
        slice.forEachIndexed { i, r ->
            val nb = r.netBuyYi ?: return@forEachIndexed
            val cx = leftPad + stepW * (i + 0.5f)
            val h = ((kotlin.math.abs(nb) / maxAbsNet) * (botH / 2f)).toFloat().coerceAtLeast(1.5f)
            drawRect(
                color = if (nb >= 0) colors.up else colors.down,
                topLeft = Offset(cx - barW / 2f, if (nb >= 0) zeroY - h else zeroY),
                size = Size(barW, h)
            )
        }

        drawContext.canvas.nativeCanvas.drawText(slice.first().date, leftPad, size.height - 2f, labelPaint)
        drawContext.canvas.nativeCanvas.drawText(slice.last().date, leftPad + chartW - 110f, size.height - 2f, labelPaint)
    }
}
