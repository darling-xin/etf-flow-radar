package com.etfflow.radar.data.remote

import com.etfflow.radar.data.model.IntradayItem
import com.etfflow.radar.data.model.IntradayResponse
import com.etfflow.radar.data.model.SeriesAggregator
import com.etfflow.radar.data.model.WatchlistMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.nio.charset.Charset
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

class IntradayDirectClient {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun fetchIntraday(
        watchlist: List<WatchlistMeta>,
        fallbackBaseUrl: String
    ): IntradayResponse = withContext(Dispatchers.IO) {
        val targets = watchlist.ifEmpty { DEFAULT_WATCHLIST }
        val direct = runCatching { fetchDirect(targets) }.getOrNull()
        if (direct != null && direct.items.isNotEmpty()) {
            return@withContext direct
        }
        // Fallback to Cloudflare Pages Function /api/intraday
        val codes = targets.joinToString(",") { it.code }
        val req = Request.Builder()
            .url("${fallbackBaseUrl.trimEnd('/')}/api/intraday?codes=$codes")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Intraday fallback failed: HTTP ${resp.code}")
            }
            val body = resp.body?.string() ?: throw IllegalStateException("Empty intraday body")
            json.decodeFromString<IntradayResponse>(body)
        }
    }

    private suspend fun fetchDirect(targets: List<WatchlistMeta>): IntradayResponse = coroutineScope {
        val metaMap = targets.associateBy { it.code }
        val qtCodes = targets.joinToString(",") { toPrefixed(it.code) }
        val req = Request.Builder()
            .url("https://qt.gtimg.cn/q=$qtCodes")
            .header("Referer", "https://gu.qq.com/")
            .build()

        val rawText = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("qt HTTP ${resp.code}")
            val bytes = resp.body?.bytes() ?: error("qt empty")
            runCatching { String(bytes, Charset.forName("GBK")) }.getOrElse { String(bytes, Charsets.UTF_8) }
        }

        val avgMap = targets.map { item ->
            async { item.code to fetch5DayAvgAmount(item.code) }
        }.awaitAll().toMap()

        val (isTrading, progress, timeStr) = tradingProgressCn()
        val items = mutableListOf<IntradayItem>()

        for (line in rawText.split(";")) {
            val match = QT_REGEX.find(line) ?: continue
            val code = match.groupValues[2]
            val parts = match.groupValues[3].split("~")
            if (parts.size < 38) continue

            val meta = metaMap[code]
            val name = meta?.name ?: parts[1].ifBlank { code }
            val price = parts[3].toDoubleOrNull() ?: 0.0
            val prevClose = parts[4].toDoubleOrNull() ?: 0.0
            val pctChg = parts[32].toDoubleOrNull()
                ?: if (prevClose > 0) (price - prevClose) / prevClose * 100.0 else 0.0
            val amountYi = SeriesAggregator.round2((parts[37].toDoubleOrNull() ?: 0.0) / 10000.0)
            val avg5d = avgMap[code]
            val expected = if (avg5d != null) avg5d * max(0.05, progress) else null
            val ratio = if (expected != null && expected > 0.0) SeriesAggregator.round2(amountYi / expected) else null

            items.add(
                IntradayItem(
                    code = code,
                    name = name,
                    basketId = meta?.basketId ?: "other",
                    featured = meta?.featured ?: false,
                    price = (price * 1000.0).toLong() / 1000.0,
                    prevClose = (prevClose * 1000.0).toLong() / 1000.0,
                    pctChg = SeriesAggregator.round2(pctChg),
                    amountYi = amountYi,
                    avg5dAmountYi = avg5d,
                    volumeRatio = ratio,
                    isSurge = ratio != null && ratio >= 1.8
                )
            )
        }

        IntradayResponse(
            isTrading = isTrading,
            tradingProgress = SeriesAggregator.round2(progress),
            updatedAt = timeStr,
            items = items
        )
    }

    private fun fetch5DayAvgAmount(code: String): Double? {
        val sym = toPrefixed(code)
        val url = "https://money.finance.sina.com.cn/quotes_service/api/json_v2.php/CN_MarketData.getKLineData?symbol=$sym&scale=240&ma=no&datalen=6"
        return runCatching {
            val req = Request.Builder().url(url).header("Referer", "https://finance.sina.com.cn/").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val raw = resp.body?.string() ?: return null
                val arr = json.parseToJsonElement(raw).jsonArray
                if (arr.size < 2) return null
                val hist = arr.dropLast(1).takeLast(5)
                val amts = hist.mapNotNull { el ->
                    val obj = el.jsonObject
                    val amt = obj["amount"]?.jsonPrimitive?.content?.toDoubleOrNull()
                    if (amt != null && amt > 0) {
                        amt / 1e8
                    } else {
                        val c = obj["close"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: return@mapNotNull null
                        val v = obj["volume"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: return@mapNotNull null
                        (c * v) / 1e8
                    }
                }.filter { it > 0 }
                if (amts.isEmpty()) null else SeriesAggregator.round2(amts.average())
            }
        }.getOrNull()
    }

    private fun toPrefixed(code: String): String =
        if (code.startsWith("5") || code.startsWith("6")) "sh$code" else "sz$code"

    private fun tradingProgressCn(): Triple<Boolean, Double, String> {
        val cn = ZonedDateTime.now(ZoneId.of("Asia/Shanghai"))
        val timeStr = cn.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
        if (cn.dayOfWeek == DayOfWeek.SATURDAY || cn.dayOfWeek == DayOfWeek.SUNDAY) {
            return Triple(false, 1.0, timeStr)
        }
        val totalMin = cn.hour * 60 + cn.minute
        val mStart = 9 * 60 + 30
        val mEnd = 11 * 60 + 30
        val aStart = 13 * 60
        return when {
            totalMin in (9 * 60 + 25)..mEnd -> {
                val elapsed = max(5, totalMin - mStart)
                Triple(true, min(0.5, elapsed / 240.0), timeStr)
            }
            totalMin in (mEnd + 1) until aStart -> Triple(true, 0.5, timeStr)
            totalMin in aStart..(15 * 60 + 5) -> {
                val elapsed = 120 + min(120, totalMin - aStart)
                Triple(true, min(1.0, elapsed / 240.0), timeStr)
            }
            else -> Triple(false, 1.0, timeStr)
        }
    }

    companion object {
        private val QT_REGEX = Regex("""v_(sh|sz)(\d{6})="([^"]+)"""")
        val DEFAULT_WATCHLIST = listOf(
            WatchlistMeta("513120", "广发港股创新药ETF", "hk_biopharma", true),
            WatchlistMeta("159567", "银华港股创新药ETF", "hk_biopharma", true),
            WatchlistMeta("510300", "沪深300ETF华泰柏瑞", "hs300", false),
            WatchlistMeta("510310", "沪深300ETF易方达", "hs300", false),
            WatchlistMeta("510050", "上证50ETF华夏", "sz50", false),
            WatchlistMeta("510500", "中证500ETF南方", "zz500", false),
            WatchlistMeta("512100", "中证1000ETF南方", "zz1000", false),
            WatchlistMeta("512050", "中证A500ETF华夏", "zza500", false),
            WatchlistMeta("588000", "科创50ETF华夏", "kc50", false),
            WatchlistMeta("159915", "创业板ETF易方达", "cyb", false)
        )
    }
}
