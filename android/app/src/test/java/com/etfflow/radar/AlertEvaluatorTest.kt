package com.etfflow.radar

import com.etfflow.radar.data.local.UserSettings
import com.etfflow.radar.data.model.AlertMetrics
import com.etfflow.radar.data.model.AlertsPayload
import com.etfflow.radar.worker.AlertEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AlertEvaluatorTest {

    private fun sampleAlerts(date: String, hk: Double, hs300: Double, broadTotal: Double, sb: Double) =
        AlertsPayload(
            latestTradeDate = date,
            metrics = AlertMetrics(
                hkBiopharmaYi = hk,
                broadTotalYi = broadTotal,
                southboundNetBuyYi = sb,
                basketValues = mapOf("hs300" to hs300)
            ),
            summary = "港股创新药 $hk | 沪深300 $hs300"
        )

    @Test
    fun evaluatesThresholdsAndDeduplicatesDate() {
        val settings = UserSettings(
            hkBiopharmaThresholdYi = 5.0,
            broadSingleThresholdYi = 50.0,
            broadTotalThresholdYi = 80.0,
            southboundThresholdYi = 100.0,
            alwaysNotifyDailySummary = false,
            lastNotifiedDate = "2026-12-09"
        )

        // Same date already notified -> null
        assertNull(AlertEvaluator.evaluate(sampleAlerts("2026-12-09", 12.0, 60.0, 90.0, 120.0), settings))

        // Below all thresholds -> null
        assertNull(AlertEvaluator.evaluate(sampleAlerts("2026-12-10", 2.0, 10.0, 20.0, 30.0), settings))

        // HK biopharma surge triggers notification pointing to hk_biopharma
        val triggered = AlertEvaluator.evaluate(sampleAlerts("2026-12-10", -6.5, 10.0, 20.0, 30.0), settings)
        assertNotNull(triggered)
        assertEquals("dashboard", triggered!!.targetTab)
        assertEquals("hk_biopharma", triggered.targetBasketId)
    }
}
