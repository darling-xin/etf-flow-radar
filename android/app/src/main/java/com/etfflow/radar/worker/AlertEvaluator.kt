package com.etfflow.radar.worker

import com.etfflow.radar.data.local.UserSettings
import com.etfflow.radar.data.model.AlertsPayload
import com.etfflow.radar.data.model.SeriesAggregator
import kotlin.math.abs

data class EvaluatedAlert(
    val title: String,
    val body: String,
    val targetTab: String,
    val targetBasketId: String
)

object AlertEvaluator {

    private val BROAD_LABELS = mapOf(
        "hs300" to "沪深300",
        "sz50" to "上证50",
        "zz500" to "中证500",
        "zz1000" to "中证1000",
        "zza500" to "中证A500",
        "kc50" to "科创50",
        "cyb" to "创业板指"
    )

    fun evaluate(alerts: AlertsPayload, settings: UserSettings): EvaluatedAlert? {
        val tradeDate = alerts.latestTradeDate ?: return null
        if (tradeDate.isBlank() || tradeDate <= settings.lastNotifiedDate) {
            return null
        }

        val reasons = mutableListOf<String>()
        var targetTab = "dashboard"
        var targetBasket = "hk_biopharma"

        val hk = alerts.metrics.hkBiopharmaYi
        if (abs(hk) >= settings.hkBiopharmaThresholdYi) {
            reasons.add("港股创新药 ${SeriesAggregator.formatYi(hk)}亿")
            targetTab = "dashboard"
            targetBasket = "hk_biopharma"
        }

        for ((bid, label) in BROAD_LABELS) {
            val v = alerts.metrics.basketValues[bid] ?: 0.0
            if (abs(v) >= settings.broadSingleThresholdYi) {
                reasons.add("$label ${SeriesAggregator.formatYi(v)}亿")
                if (reasons.size == 1) {
                    targetBasket = bid
                }
            }
        }

        val broadTotal = alerts.metrics.broadTotalYi
        if (abs(broadTotal) >= settings.broadTotalThresholdYi) {
            reasons.add("7宽基合计 ${SeriesAggregator.formatYi(broadTotal)}亿")
        }

        val sb = alerts.metrics.southboundNetBuyYi
        if (abs(sb) >= settings.southboundThresholdYi) {
            reasons.add("南向资金 ${SeriesAggregator.formatYi(sb)}亿港元")
            if (reasons.size == 1) {
                targetTab = "stock_connect"
            }
        }

        if (reasons.isEmpty() && !settings.alwaysNotifyDailySummary) {
            return null
        }

        val title = if (reasons.isNotEmpty()) {
            "$tradeDate 资金异动：${reasons.first()}"
        } else {
            "$tradeDate 盘后资金简报"
        }
        val body = buildString {
            if (reasons.size > 1) {
                append("触发多项：").append(reasons.joinToString(" · ")).append('\n')
            }
            append(alerts.summary)
        }

        return EvaluatedAlert(
            title = title,
            body = body,
            targetTab = targetTab,
            targetBasketId = targetBasket
        )
    }
}
