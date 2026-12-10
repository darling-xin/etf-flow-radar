package com.etfflow.radar.data.remote

import android.content.Context
import com.etfflow.radar.data.model.AlertsPayload
import com.etfflow.radar.data.model.BasketMatrixPayload
import com.etfflow.radar.data.model.BasketSeriesPayload
import com.etfflow.radar.data.model.CrossBasketPayload
import com.etfflow.radar.data.model.ManifestData
import com.etfflow.radar.data.model.StockConnectPayload
import com.etfflow.radar.data.model.Top12Payload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

class StaticDataRepository(context: Context) {

    private val cacheDir = File(context.filesDir, "cache_json").apply { mkdirs() }

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun fetchManifest(baseUrl: String, forceRefresh: Boolean = false): ManifestData =
        fetchJson("manifest.json", baseUrl, forceRefresh)

    suspend fun fetchBasketSeries(baseUrl: String, basketId: String, forceRefresh: Boolean = false): BasketSeriesPayload =
        fetchJson("series/$basketId.json", baseUrl, forceRefresh)

    suspend fun fetchBasketMatrix(baseUrl: String, basketId: String, forceRefresh: Boolean = false): BasketMatrixPayload =
        fetchJson("matrix/$basketId.json", baseUrl, forceRefresh)

    suspend fun fetchCrossBasket(baseUrl: String, forceRefresh: Boolean = false): CrossBasketPayload =
        fetchJson("cross_basket.json", baseUrl, forceRefresh)

    suspend fun fetchTop12(baseUrl: String, forceRefresh: Boolean = false): Top12Payload =
        fetchJson("top12.json", baseUrl, forceRefresh)

    suspend fun fetchStockConnect(baseUrl: String, forceRefresh: Boolean = false): StockConnectPayload =
        fetchJson("stock_connect.json", baseUrl, forceRefresh)

    suspend fun fetchAlerts(baseUrl: String): AlertsPayload =
        fetchJson("alerts.json", baseUrl, forceRefresh = true)

    suspend fun testConnection(baseUrl: String): Result<ManifestData> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = downloadRaw("${baseUrl.trimEnd('/')}/data/manifest.json")
            json.decodeFromString<ManifestData>(raw)
        }
    }

    private suspend inline fun <reified T> fetchJson(
        relPath: String,
        baseUrl: String,
        forceRefresh: Boolean
    ): T = withContext(Dispatchers.IO) {
        val cacheFile = File(cacheDir, relPath.replace('/', '_'))

        if (!forceRefresh && cacheFile.exists()) {
            // Try network first if cache is older than 1 hour, else fall back cleanly
            val ageMs = System.currentTimeMillis() - cacheFile.lastModified()
            if (ageMs < 3600_000L) {
                runCatching { return@withContext json.decodeFromString<T>(cacheFile.readText()) }
            }
        }

        val candidates = buildCandidateBases(baseUrl)
        val suffix = if (forceRefresh) "?t=${System.currentTimeMillis() / 60_000L}" else ""
        var lastErr: Exception? = null

        for (base in candidates) {
            val url = "${base.trimEnd('/')}/data/$relPath$suffix"
            try {
                val raw = downloadRaw(url)
                cacheFile.writeText(raw)
                return@withContext json.decodeFromString<T>(raw)
            } catch (e: Exception) {
                lastErr = e
            }
        }

        if (cacheFile.exists()) {
            return@withContext json.decodeFromString<T>(cacheFile.readText())
        }
        throw (lastErr ?: IllegalStateException("Unable to fetch $relPath"))
    }

    private fun buildCandidateBases(primary: String): List<String> {
        val clean = primary.trim().trimEnd('/')
        val isLocal = clean.contains("10.0.2.2") || clean.contains("localhost") ||
            clean.contains("127.0.0.1") || clean.contains("192.168.")
        if (isLocal) return listOf(clean)
        return (listOf(clean) + MIRROR_BASES).distinct()
    }

    companion object {
        private val MIRROR_BASES = listOf(
            "https://fastly.jsdelivr.net/gh/darling-xin/etf-flow-radar@main/web/public",
            "https://cdn.jsdelivr.net/gh/darling-xin/etf-flow-radar@main/web/public",
            "https://raw.githubusercontent.com/darling-xin/etf-flow-radar/main/web/public"
        )
    }

    private fun downloadRaw(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code} for $url")
            }
            return resp.body?.string() ?: throw IllegalStateException("Empty body for $url")
        }
    }
}
