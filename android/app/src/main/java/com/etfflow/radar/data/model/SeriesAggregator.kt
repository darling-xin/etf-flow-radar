package com.etfflow.radar.data.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

data class AggregatedCandle(
    val period: String,
    val open: Double?,
    val high: Double?,
    val low: Double?,
    val close: Double?,
    val pctChg: Double?,
    val netFlowYi: Double,
    val totalAumYi: Double,
    val isEstimated: Boolean,
    val ma30: Double?,
    val ma60: Double?,
    val ma250: Double?
)

data class AggregatedSouthbound(
    val period: String,
    val netBuyYi: Double,
    val shNetYi: Double,
    val szNetYi: Double,
    val totalAmtYi: Double,
    val cumNetYi: Double?,
    val benchClose: Double?
)

object SeriesAggregator {

    fun getPeriodKey(dateStr: String, freq: PeriodFreq): String {
        return when (freq) {
            PeriodFreq.D -> dateStr
            PeriodFreq.M -> dateStr.take(7)
            PeriodFreq.Y -> dateStr.take(4)
            PeriodFreq.Q -> {
                val y = dateStr.substring(0, 4)
                val m = dateStr.substring(5, 7).toInt()
                val q = (m - 1) / 3 + 1
                "$y-Q$q"
            }
            PeriodFreq.W -> {
                val dt = LocalDate.parse(dateStr)
                dt.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()
            }
        }
    }

    fun aggregateCandles(records: List<SeriesRecord>, freq: PeriodFreq): List<AggregatedCandle> {
        if (records.isEmpty()) return emptyList()

        val buckets = LinkedHashMap<String, MutableList<SeriesRecord>>()
        for (rec in records) {
            val k = getPeriodKey(rec.date, freq)
            buckets.getOrPut(k) { mutableListOf() }.add(rec)
        }

        val rawList = ArrayList<AggregatedCandle>(buckets.size)
        var prevClose: Double? = null

        for ((period, rows) in buckets) {
            var open: Double? = null
            var high: Double? = null
            var low: Double? = null
            var close: Double? = null
            var netFlow = 0.0
            var totalAum = 0.0
            var est = false

            for (r in rows) {
                if (open == null && r.open != null) open = r.open
                if (r.high != null) high = if (high == null) r.high else max(high, r.high)
                if (r.low != null) low = if (low == null) r.low else min(low, r.low)
                if (r.close != null) close = r.close
                netFlow += r.netFlowYi
                totalAum = r.totalAumYi
                if (r.isEstimated) est = true
            }

            val pctChg: Double? = when {
                freq == PeriodFreq.D && rows.size == 1 && rows[0].pctChg != null -> rows[0].pctChg
                close != null && prevClose != null && prevClose != 0.0 ->
                    round2((close - prevClose) / prevClose * 100.0)
                close != null && open != null && open != 0.0 ->
                    round2((close - open) / open * 100.0)
                else -> null
            }
            if (close != null) prevClose = close

            rawList.add(
                AggregatedCandle(
                    period = period,
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    pctChg = pctChg,
                    netFlowYi = round2(netFlow),
                    totalAumYi = round2(totalAum),
                    isEstimated = est,
                    ma30 = null,
                    ma60 = null,
                    ma250 = null
                )
            )
        }

        val ma30 = computeMa(rawList, 30)
        val ma60 = computeMa(rawList, 60)
        val ma250 = computeMa(rawList, 250)

        return rawList.mapIndexed { idx, c ->
            c.copy(ma30 = ma30[idx], ma60 = ma60[idx], ma250 = ma250[idx])
        }
    }

    private fun computeMa(candles: List<AggregatedCandle>, windowSize: Int): List<Double?> {
        val result = MutableList<Double?>(candles.size) { null }
        val win = ArrayDeque<Double>()
        var sum = 0.0
        for (i in candles.indices) {
            val c = candles[i].close ?: continue
            win.addLast(c)
            sum += c
            if (win.size > windowSize) {
                sum -= win.removeFirst()
            }
            if (win.size == windowSize) {
                result[i] = round2(sum / windowSize)
            }
        }
        return result
    }

    fun aggregateSouthbound(
        records: List<SouthboundRecord>,
        benchmark: List<HkBenchPoint>,
        freq: PeriodFreq
    ): List<AggregatedSouthbound> {
        val benchMap = HashMap<String, Double>(benchmark.size)
        for (b in benchmark) {
            if (b.close != null) benchMap[b.date] = b.close
        }

        data class Acc(
            var netBuy: Double = 0.0,
            var shNet: Double = 0.0,
            var szNet: Double = 0.0,
            var totalAmt: Double = 0.0,
            var cumNet: Double? = null,
            var benchClose: Double? = null
        )

        val buckets = LinkedHashMap<String, Acc>()
        for (r in records) {
            val k = getPeriodKey(r.date, freq)
            val acc = buckets.getOrPut(k) { Acc() }
            acc.netBuy += r.netBuyYi ?: 0.0
            acc.shNet += r.shNetYi ?: 0.0
            acc.szNet += r.szNetYi ?: 0.0
            acc.totalAmt += r.totalAmtYi ?: 0.0
            if (r.cumNetYi != null) acc.cumNet = r.cumNetYi
            val bc = benchMap[r.date]
            if (bc != null) acc.benchClose = bc
        }

        return buckets.entries.map { (k, a) ->
            AggregatedSouthbound(
                period = k,
                netBuyYi = round2(a.netBuy),
                shNetYi = round2(a.shNet),
                szNetYi = round2(a.szNet),
                totalAmtYi = round2(a.totalAmt),
                cumNetYi = a.cumNet,
                benchClose = a.benchClose
            )
        }
    }

    fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

    fun formatYi(value: Double?, showPlus: Boolean = true): String {
        if (value == null || value.isNaN()) return "--"
        val prefix = if (showPlus && value > 0) "+" else ""
        return prefix + String.format(Locale.US, "%.2f", value)
    }
}
