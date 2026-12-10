package com.etfflow.radar

import com.etfflow.radar.data.model.PeriodFreq
import com.etfflow.radar.data.model.SeriesAggregator
import com.etfflow.radar.data.model.SeriesRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeriesAggregatorTest {

    @Test
    fun periodKeys_matchEtlRules() {
        assertEquals("2026-12-04", SeriesAggregator.getPeriodKey("2026-12-04", PeriodFreq.D))
        assertEquals("2026-11-30", SeriesAggregator.getPeriodKey("2026-12-04", PeriodFreq.W))
        assertEquals("2026-12", SeriesAggregator.getPeriodKey("2026-12-04", PeriodFreq.M))
        assertEquals("2026-Q4", SeriesAggregator.getPeriodKey("2026-12-04", PeriodFreq.Q))
        assertEquals("2026", SeriesAggregator.getPeriodKey("2026-12-04", PeriodFreq.Y))
    }

    @Test
    fun aggregateMonthly_sumsFlowsAndComputesOhlc() {
        val records = listOf(
            SeriesRecord("2026-11-02", 10.0, 11.0, 9.5, 10.5, 5.0, 12.34, 100.0, false),
            SeriesRecord("2026-11-30", 10.5, 12.0, 10.0, 11.5, 9.52, -2.34, 110.0, false),
            SeriesRecord("2026-12-01", 11.5, 12.5, 11.2, 12.0, 4.35, 5.50, 120.0, true)
        )

        val monthly = SeriesAggregator.aggregateCandles(records, PeriodFreq.M)
        assertEquals(2, monthly.size)

        val nov = monthly[0]
        assertEquals("2026-11", nov.period)
        assertEquals(10.0, nov.open!!, 0.001)
        assertEquals(12.0, nov.high!!, 0.001)
        assertEquals(9.5, nov.low!!, 0.001)
        assertEquals(11.5, nov.close!!, 0.001)
        assertEquals(10.0, nov.netFlowYi, 0.001)
        assertNull(nov.ma30)

        val dec = monthly[1]
        assertEquals("2026-12", dec.period)
        assertEquals(5.50, dec.netFlowYi, 0.001)
        assertEquals(true, dec.isEstimated)
    }
}
