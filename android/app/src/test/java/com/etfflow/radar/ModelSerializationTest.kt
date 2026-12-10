package com.etfflow.radar

import com.etfflow.radar.data.model.BasketSeriesPayload
import com.etfflow.radar.data.model.ManifestData
import com.etfflow.radar.data.model.StockConnectPayload
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelSerializationTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun decodesManifestSeriesAndStockConnectPayloads() {
        val manifestJson = """
            {
              "latest_trade_date":"2026-12-10",
              "default_basket_id":"hk_biopharma",
              "baskets":[{"id":"hk_biopharma","name":"港股创新药","group":"featured","featured":true,"etf_count":42,"latest_flow_yi":-3.7,"total_aum_yi":337.87}]
            }
        """.trimIndent()
        val manifest = json.decodeFromString<ManifestData>(manifestJson)
        assertEquals("hk_biopharma", manifest.defaultBasketId)
        assertEquals(42, manifest.baskets.first().etfCount)

        val seriesJson = """
            {
              "basket_id":"hk_biopharma",
              "basket_name":"港股创新药",
              "group":"featured",
              "records":[["2026-12-10",100.0,103.5,99.5,102.0,2.0,-3.7,337.87,0]],
              "breakdown":[{"code":"513120","name":"广发港股创新药ETF","net_flow_yi":-2.1,"share_change_yi":-1.68,"shares_yi":150.0,"aum_yi":187.5}]
            }
        """.trimIndent()
        val series = json.decodeFromString<BasketSeriesPayload>(seriesJson)
        val parsed = series.parsedRecords()
        assertEquals(1, parsed.size)
        assertEquals(-3.7, parsed[0].netFlowYi, 0.001)

        val scJson = """
            {
              "northbound_cutoff_date":"2024-08-19",
              "southbound":[["2026-12-10",-76.36,-23.31,-53.05,600.5,35000.0]],
              "northbound":[["2026-12-10",null,2126.74,1100.0,1026.74,1.12]]
            }
        """.trimIndent()
        val sc = json.decodeFromString<StockConnectPayload>(scJson)
        assertEquals(-76.36, sc.parsedSouthbound().first().netBuyYi!!, 0.001)
        assertNull(sc.parsedNorthbound().first().netBuyYi)
        assertEquals(2126.74, sc.parsedNorthbound().first().totalAmtYi!!, 0.001)
    }
}
