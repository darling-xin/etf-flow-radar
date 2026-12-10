package com.etfflow.radar.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

enum class PeriodFreq(val code: String, val label: String) {
    D("D", "日K"),
    W("W", "周K"),
    M("M", "月K"),
    Q("Q", "季K"),
    Y("Y", "年K")
}

@Serializable
data class BasketManifestItem(
    val id: String,
    val name: String,
    val group: String,
    val featured: Boolean = false,
    @SerialName("index_code") val indexCode: String = "",
    @SerialName("benchmark_type") val benchmarkType: String = "index",
    @SerialName("benchmark_code") val benchmarkCode: String = "",
    @SerialName("benchmark_name") val benchmarkName: String = "",
    @SerialName("etf_count") val etfCount: Int = 0,
    @SerialName("latest_flow_yi") val latestFlowYi: Double = 0.0,
    @SerialName("latest_pct_chg") val latestPctChg: Double? = null,
    @SerialName("total_aum_yi") val totalAumYi: Double = 0.0
)

@Serializable
data class WatchlistMeta(
    val code: String,
    val name: String,
    @SerialName("basket_id") val basketId: String,
    val featured: Boolean = false
)

@Serializable
data class AlertThresholdsDto(
    @SerialName("hk_biopharma_abs_yi") val hkBiopharmaAbsYi: Double = 5.0,
    @SerialName("single_broad_abs_yi") val singleBroadAbsYi: Double = 50.0,
    @SerialName("all_broad_abs_yi") val allBroadAbsYi: Double = 80.0,
    @SerialName("southbound_abs_yi") val southboundAbsYi: Double = 100.0
)

@Serializable
data class SouthboundLatest(
    val date: String = "",
    @SerialName("net_buy_yi") val netBuyYi: Double? = null,
    @SerialName("sh_net_yi") val shNetYi: Double? = null,
    @SerialName("sz_net_yi") val szNetYi: Double? = null,
    @SerialName("total_amt_yi") val totalAmtYi: Double? = null,
    @SerialName("cum_net_yi") val cumNetYi: Double? = null
)

@Serializable
data class NorthboundLatest(
    val date: String = "",
    @SerialName("net_buy_yi") val netBuyYi: Double? = null,
    @SerialName("total_amt_yi") val totalAmtYi: Double? = null,
    @SerialName("sh_amt_yi") val shAmtYi: Double? = null,
    @SerialName("sz_amt_yi") val szAmtYi: Double? = null,
    @SerialName("activity_ratio_20d") val activityRatio20d: Double? = null
)

@Serializable
data class StockConnectSummary(
    val southbound: SouthboundLatest? = null,
    val northbound: NorthboundLatest? = null,
    @SerialName("northbound_cutoff_date") val northboundCutoffDate: String = "2024-08-19"
)

@Serializable
data class ManifestData(
    @SerialName("latest_trade_date") val latestTradeDate: String? = null,
    @SerialName("history_start_date") val historyStartDate: String? = null,
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("data_version") val dataVersion: String = "",
    @SerialName("default_basket_id") val defaultBasketId: String = "hk_biopharma",
    val baskets: List<BasketManifestItem> = emptyList(),
    @SerialName("stock_connect_summary") val stockConnectSummary: StockConnectSummary? = null,
    @SerialName("intraday_watchlist") val intradayWatchlist: List<WatchlistMeta> = emptyList(),
    @SerialName("alert_thresholds") val alertThresholds: AlertThresholdsDto = AlertThresholdsDto()
)

@Serializable
data class BreakdownItem(
    val code: String,
    val name: String,
    val category: String = "",
    @SerialName("net_flow_yi") val netFlowYi: Double = 0.0,
    @SerialName("share_change_yi") val shareChangeYi: Double = 0.0,
    @SerialName("shares_yi") val sharesYi: Double = 0.0,
    @SerialName("aum_yi") val aumYi: Double = 0.0,
    @SerialName("pct_chg") val pctChg: Double? = null,
    @SerialName("amount_yi") val amountYi: Double? = null,
    @SerialName("is_estimated") val isEstimated: Int = 0
)

data class SeriesRecord(
    val date: String,
    val open: Double?,
    val high: Double?,
    val low: Double?,
    val close: Double?,
    val pctChg: Double?,
    val netFlowYi: Double,
    val totalAumYi: Double,
    val isEstimated: Boolean
)

@Serializable
data class BasketSeriesPayload(
    @SerialName("basket_id") val basketId: String,
    @SerialName("basket_name") val basketName: String,
    val group: String,
    val featured: Boolean = false,
    @SerialName("benchmark_type") val benchmarkType: String = "index",
    @SerialName("benchmark_code") val benchmarkCode: String = "",
    @SerialName("benchmark_name") val benchmarkName: String = "",
    @SerialName("etf_count") val etfCount: Int = 0,
    @SerialName("latest_date") val latestDate: String? = null,
    val records: List<JsonArray> = emptyList(),
    val breakdown: List<BreakdownItem> = emptyList()
) {
    fun parsedRecords(): List<SeriesRecord> = records.mapNotNull { arr ->
        if (arr.size < 9) return@mapNotNull null
        val d = arr[0].jsonPrimitive.contentOrNull ?: return@mapNotNull null
        SeriesRecord(
            date = d,
            open = arr[1].jsonPrimitive.doubleOrNull,
            high = arr[2].jsonPrimitive.doubleOrNull,
            low = arr[3].jsonPrimitive.doubleOrNull,
            close = arr[4].jsonPrimitive.doubleOrNull,
            pctChg = arr[5].jsonPrimitive.doubleOrNull,
            netFlowYi = arr[6].jsonPrimitive.doubleOrNull ?: 0.0,
            totalAumYi = arr[7].jsonPrimitive.doubleOrNull ?: 0.0,
            isEstimated = (arr[8].jsonPrimitive.intOrNull ?: 0) == 1
        )
    }
}

@Serializable
data class MatrixEtfMeta(
    val code: String,
    val name: String
)

@Serializable
data class MatrixRow(
    val period: String,
    @SerialName("total_change_yi") val totalChangeYi: Double = 0.0,
    val cells: Map<String, List<Double?>> = emptyMap()
)

@Serializable
data class BasketMatrixPayload(
    @SerialName("basket_id") val basketId: String,
    @SerialName("basket_name") val basketName: String,
    @SerialName("etf_count") val etfCount: Int = 0,
    val etfs: List<MatrixEtfMeta> = emptyList(),
    val periods: Map<String, List<MatrixRow>> = emptyMap()
)

@Serializable
data class CrossBasketColumn(
    val id: String,
    val name: String,
    val group: String,
    val featured: Boolean = false
)

@Serializable
data class CrossBasketRow(
    val period: String,
    @SerialName("broad_total") val broadTotal: Double = 0.0,
    val values: Map<String, Double> = emptyMap()
)

@Serializable
data class CrossBasketPayload(
    val columns: List<CrossBasketColumn> = emptyList(),
    val periods: Map<String, List<CrossBasketRow>> = emptyMap()
)

@Serializable
data class Top12Item(
    val code: String,
    val name: String,
    val category: String,
    @SerialName("net_flow_yi") val netFlowYi: Double = 0.0,
    @SerialName("share_change_yi") val shareChangeYi: Double = 0.0,
    @SerialName("aum_yi") val aumYi: Double = 0.0,
    @SerialName("pct_chg") val pctChg: Double? = null
)

@Serializable
data class Top12Day(
    @SerialName("inflow_top12") val inflowTop12: List<Top12Item> = emptyList(),
    @SerialName("outflow_top12") val outflowTop12: List<Top12Item> = emptyList()
)

@Serializable
data class Top12Payload(
    val dates: List<String> = emptyList(),
    @SerialName("by_date") val byDate: Map<String, Top12Day> = emptyMap()
)

data class SouthboundRecord(
    val date: String,
    val netBuyYi: Double?,
    val shNetYi: Double?,
    val szNetYi: Double?,
    val totalAmtYi: Double?,
    val cumNetYi: Double?
)

data class NorthboundRecord(
    val date: String,
    val netBuyYi: Double?,
    val totalAmtYi: Double?,
    val shAmtYi: Double?,
    val szAmtYi: Double?,
    val activityRatio20d: Double?
)

data class HkBenchPoint(
    val date: String,
    val close: Double?,
    val pctChg: Double?
)

@Serializable
data class StockConnectPayload(
    @SerialName("northbound_cutoff_date") val northboundCutoffDate: String = "2024-08-19",
    @SerialName("northbound_note") val northboundNote: String = "",
    @SerialName("latest_southbound") val latestSouthbound: SouthboundLatest? = null,
    @SerialName("latest_northbound") val latestNorthbound: NorthboundLatest? = null,
    val southbound: List<JsonArray> = emptyList(),
    val northbound: List<JsonArray> = emptyList(),
    @SerialName("hk_benchmarks") val hkBenchmarks: Map<String, List<JsonArray>> = emptyMap()
) {
    fun parsedSouthbound(): List<SouthboundRecord> = southbound.mapNotNull { arr ->
        if (arr.size < 6) return@mapNotNull null
        val d = arr[0].jsonPrimitive.contentOrNull ?: return@mapNotNull null
        SouthboundRecord(
            date = d,
            netBuyYi = arr[1].jsonPrimitive.doubleOrNull,
            shNetYi = arr[2].jsonPrimitive.doubleOrNull,
            szNetYi = arr[3].jsonPrimitive.doubleOrNull,
            totalAmtYi = arr[4].jsonPrimitive.doubleOrNull,
            cumNetYi = arr[5].jsonPrimitive.doubleOrNull
        )
    }

    fun parsedNorthbound(): List<NorthboundRecord> = northbound.mapNotNull { arr ->
        if (arr.size < 6) return@mapNotNull null
        val d = arr[0].jsonPrimitive.contentOrNull ?: return@mapNotNull null
        NorthboundRecord(
            date = d,
            netBuyYi = arr[1].jsonPrimitive.doubleOrNull,
            totalAmtYi = arr[2].jsonPrimitive.doubleOrNull,
            shAmtYi = arr[3].jsonPrimitive.doubleOrNull,
            szAmtYi = arr[4].jsonPrimitive.doubleOrNull,
            activityRatio20d = arr[5].jsonPrimitive.doubleOrNull
        )
    }

    fun parsedBenchmark(key: String): List<HkBenchPoint> =
        (hkBenchmarks[key] ?: emptyList()).mapNotNull { arr ->
            if (arr.size < 3) return@mapNotNull null
            val d = arr[0].jsonPrimitive.contentOrNull ?: return@mapNotNull null
            HkBenchPoint(
                date = d,
                close = arr[1].jsonPrimitive.doubleOrNull,
                pctChg = arr[2].jsonPrimitive.doubleOrNull
            )
        }
}

@Serializable
data class AlertMetrics(
    @SerialName("hk_biopharma_yi") val hkBiopharmaYi: Double = 0.0,
    @SerialName("broad_total_yi") val broadTotalYi: Double = 0.0,
    @SerialName("southbound_net_buy_yi") val southboundNetBuyYi: Double = 0.0,
    @SerialName("northbound_total_amt_yi") val northboundTotalAmtYi: Double = 0.0,
    @SerialName("basket_values") val basketValues: Map<String, Double> = emptyMap()
)

@Serializable
data class AlertsPayload(
    @SerialName("latest_trade_date") val latestTradeDate: String? = null,
    @SerialName("updated_at") val updatedAt: String = "",
    val metrics: AlertMetrics = AlertMetrics(),
    @SerialName("top_inflow") val topInflow: Top12Item? = null,
    @SerialName("top_outflow") val topOutflow: Top12Item? = null,
    val summary: String = ""
)

@Serializable
data class IntradayItem(
    val code: String,
    val name: String,
    @SerialName("basket_id") val basketId: String = "other",
    val featured: Boolean = false,
    val price: Double = 0.0,
    @SerialName("prev_close") val prevClose: Double = 0.0,
    @SerialName("pct_chg") val pctChg: Double = 0.0,
    @SerialName("amount_yi") val amountYi: Double = 0.0,
    @SerialName("avg5d_amount_yi") val avg5dAmountYi: Double? = null,
    @SerialName("volume_ratio") val volumeRatio: Double? = null,
    @SerialName("is_surge") val isSurge: Boolean = false
)

@Serializable
data class IntradayResponse(
    @SerialName("is_trading") val isTrading: Boolean = false,
    @SerialName("trading_progress") val tradingProgress: Double = 1.0,
    @SerialName("updated_at") val updatedAt: String = "",
    val items: List<IntradayItem> = emptyList()
)
