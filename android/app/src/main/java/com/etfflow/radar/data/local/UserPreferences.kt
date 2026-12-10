package com.etfflow.radar.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "etf_radar_prefs")

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

data class UserSettings(
    val baseUrl: String = DEFAULT_BASE_URL,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val defaultBasketId: String = "hk_biopharma",
    val hkBiopharmaThresholdYi: Double = 5.0,
    val broadSingleThresholdYi: Double = 50.0,
    val broadTotalThresholdYi: Double = 80.0,
    val southboundThresholdYi: Double = 100.0,
    val alwaysNotifyDailySummary: Boolean = false,
    val lastNotifiedDate: String = ""
) {
    companion object {
        // 默认直连 GitHub 仓库对应的 jsDelivr 国内加速 CDN（开箱即用，也可改回自建 Cloudflare Pages 或本地地址）
        const val DEFAULT_BASE_URL = "https://fastly.jsdelivr.net/gh/darling-xin/etf-flow-radar@main/web/public"
        const val LEGACY_PLACEHOLDER_URL = "https://etf-flow-radar.pages.dev"
        const val LOCAL_DEV_URL = "http://10.0.2.2:5173"
    }
}

class UserPreferences(private val context: Context) {

    private object Keys {
        val BASE_URL = stringPreferencesKey("base_url")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_BASKET_ID = stringPreferencesKey("default_basket_id")
        val HK_THRESHOLD = doublePreferencesKey("hk_biopharma_threshold_yi")
        val BROAD_SINGLE_THRESHOLD = doublePreferencesKey("broad_single_threshold_yi")
        val BROAD_TOTAL_THRESHOLD = doublePreferencesKey("broad_total_threshold_yi")
        val SOUTHBOUND_THRESHOLD = doublePreferencesKey("southbound_threshold_yi")
        val ALWAYS_NOTIFY_DAILY = booleanPreferencesKey("always_notify_daily")
        val LAST_NOTIFIED_DATE = stringPreferencesKey("last_notified_date")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.LIGHT.name
        val theme = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.LIGHT)
        val savedUrl = prefs[Keys.BASE_URL]?.trim()?.trimEnd('/')
        val effectiveUrl = when {
            savedUrl.isNullOrBlank() -> UserSettings.DEFAULT_BASE_URL
            savedUrl == UserSettings.LEGACY_PLACEHOLDER_URL -> UserSettings.DEFAULT_BASE_URL
            else -> savedUrl
        }
        UserSettings(
            baseUrl = effectiveUrl,
            themeMode = theme,
            defaultBasketId = prefs[Keys.DEFAULT_BASKET_ID] ?: "hk_biopharma",
            hkBiopharmaThresholdYi = prefs[Keys.HK_THRESHOLD] ?: 5.0,
            broadSingleThresholdYi = prefs[Keys.BROAD_SINGLE_THRESHOLD] ?: 50.0,
            broadTotalThresholdYi = prefs[Keys.BROAD_TOTAL_THRESHOLD] ?: 80.0,
            southboundThresholdYi = prefs[Keys.SOUTHBOUND_THRESHOLD] ?: 100.0,
            alwaysNotifyDailySummary = prefs[Keys.ALWAYS_NOTIFY_DAILY] ?: false,
            lastNotifiedDate = prefs[Keys.LAST_NOTIFIED_DATE] ?: ""
        )
    }

    suspend fun current(): UserSettings = settingsFlow.first()

    suspend fun updateBaseUrl(url: String) {
        context.dataStore.edit { it[Keys.BASE_URL] = url.trim().trimEnd('/') }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun updateThresholds(
        hkYi: Double,
        broadSingleYi: Double,
        broadTotalYi: Double,
        southboundYi: Double,
        alwaysDaily: Boolean
    ) {
        context.dataStore.edit {
            it[Keys.HK_THRESHOLD] = hkYi
            it[Keys.BROAD_SINGLE_THRESHOLD] = broadSingleYi
            it[Keys.BROAD_TOTAL_THRESHOLD] = broadTotalYi
            it[Keys.SOUTHBOUND_THRESHOLD] = southboundYi
            it[Keys.ALWAYS_NOTIFY_DAILY] = alwaysDaily
        }
    }

    suspend fun markNotifiedDate(tradeDate: String) {
        context.dataStore.edit { it[Keys.LAST_NOTIFIED_DATE] = tradeDate }
    }
}
