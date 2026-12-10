package com.etfflow.radar.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.etfflow.radar.data.local.ThemeMode
import com.etfflow.radar.data.local.UserPreferences
import com.etfflow.radar.data.local.UserSettings
import com.etfflow.radar.data.model.BasketMatrixPayload
import com.etfflow.radar.data.model.BasketSeriesPayload
import com.etfflow.radar.data.model.CrossBasketPayload
import com.etfflow.radar.data.model.IntradayResponse
import com.etfflow.radar.data.model.ManifestData
import com.etfflow.radar.data.model.StockConnectPayload
import com.etfflow.radar.data.model.Top12Payload
import com.etfflow.radar.data.remote.IntradayDirectClient
import com.etfflow.radar.data.remote.StaticDataRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MainTab(val route: String, val label: String) {
    DASHBOARD("dashboard", "看板"),
    STOCK_CONNECT("stock_connect", "南北向"),
    TABLES("tables", "明细表"),
    TOP12("top12", "TOP12"),
    SETTINGS("settings", "设置")
}

data class RadarUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val activeTab: MainTab = MainTab.DASHBOARD,
    val selectedBasketId: String = "hk_biopharma",
    val manifest: ManifestData? = null,
    val seriesCache: Map<String, BasketSeriesPayload> = emptyMap(),
    val matrixCache: Map<String, BasketMatrixPayload> = emptyMap(),
    val crossBasket: CrossBasketPayload? = null,
    val top12: Top12Payload? = null,
    val stockConnect: StockConnectPayload? = null,
    val intraday: IntradayResponse? = null,
    val intradayLoading: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = UserPreferences(application)
    private val repo = StaticDataRepository(application)
    private val intradayClient = IntradayDirectClient()

    val settings: StateFlow<UserSettings> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    private val _uiState = MutableStateFlow(RadarUiState())
    val uiState: StateFlow<RadarUiState> = _uiState.asStateFlow()

    init {
        refreshAll(force = false)
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun handleDeepLink(tabRoute: String?, basketId: String?) {
        val tab = MainTab.entries.firstOrNull { it.route == tabRoute }
        if (tab != null) selectTab(tab)
        if (!basketId.isNullOrBlank() && basketId != "stock_connect") {
            selectBasket(basketId)
        }
    }

    fun selectBasket(basketId: String) {
        _uiState.update { it.copy(selectedBasketId = basketId) }
        viewModelScope.launch {
            val baseUrl = prefs.current().baseUrl
            loadBasketData(baseUrl, basketId, force = false)
        }
    }

    fun refreshAll(force: Boolean = true) {
        viewModelScope.launch {
            val s = prefs.current()
            _uiState.update { it.copy(loading = true, error = null) }
            try {
                val manifest = repo.fetchManifest(s.baseUrl, forceRefresh = force)
                val targetBasket = _uiState.value.selectedBasketId.ifBlank { manifest.defaultBasketId }
                _uiState.update { it.copy(manifest = manifest, selectedBasketId = targetBasket) }

                loadBasketData(s.baseUrl, targetBasket, force = force)
                val cb = runCatching { repo.fetchCrossBasket(s.baseUrl, forceRefresh = force) }.getOrNull()
                val t12 = runCatching { repo.fetchTop12(s.baseUrl, forceRefresh = force) }.getOrNull()
                val sc = runCatching { repo.fetchStockConnect(s.baseUrl, forceRefresh = force) }.getOrNull()

                _uiState.update {
                    it.copy(
                        loading = false,
                        crossBasket = cb ?: it.crossBasket,
                        top12 = t12 ?: it.top12,
                        stockConnect = sc ?: it.stockConnect
                    )
                }
                refreshIntraday()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        loading = false,
                        error = "加载失败（${s.baseUrl}）：${e.message ?: "网络异常"}"
                    )
                }
            }
        }
    }

    private suspend fun loadBasketData(baseUrl: String, basketId: String, force: Boolean) {
        val cur = _uiState.value
        if (force || !cur.seriesCache.containsKey(basketId)) {
            runCatching { repo.fetchBasketSeries(baseUrl, basketId, forceRefresh = force) }
                .onSuccess { payload ->
                    _uiState.update { it.copy(seriesCache = it.seriesCache + (basketId to payload)) }
                }
        }
        if (force || !cur.matrixCache.containsKey(basketId)) {
            runCatching { repo.fetchBasketMatrix(baseUrl, basketId, forceRefresh = force) }
                .onSuccess { payload ->
                    _uiState.update { it.copy(matrixCache = it.matrixCache + (basketId to payload)) }
                }
        }
    }

    fun refreshIntraday() {
        viewModelScope.launch {
            val s = prefs.current()
            val watchlist = _uiState.value.manifest?.intradayWatchlist ?: emptyList()
            _uiState.update { it.copy(intradayLoading = true) }
            runCatching { intradayClient.fetchIntraday(watchlist, s.baseUrl) }
                .onSuccess { res -> _uiState.update { it.copy(intraday = res, intradayLoading = false) } }
                .onFailure { _uiState.update { it.copy(intradayLoading = false) } }
        }
    }

    fun updateBaseUrl(url: String, onDone: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val clean = url.trim().trimEnd('/')
            val res = repo.testConnection(clean)
            if (res.isSuccess) {
                prefs.updateBaseUrl(clean)
                refreshAll(force = true)
                val dt = res.getOrNull()?.latestTradeDate ?: "--"
                onDone(Result.success("连接成功，最新交易日：$dt"))
            } else {
                onDone(Result.failure(res.exceptionOrNull() ?: IllegalStateException("连接失败")))
            }
        }
    }

    fun saveBaseUrlOnly(url: String) {
        viewModelScope.launch {
            prefs.updateBaseUrl(url)
            refreshAll(force = true)
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefs.updateThemeMode(mode) }
    }

    fun updateThresholds(
        hkYi: Double,
        broadSingleYi: Double,
        broadTotalYi: Double,
        southboundYi: Double,
        alwaysDaily: Boolean
    ) {
        viewModelScope.launch {
            prefs.updateThresholds(hkYi, broadSingleYi, broadTotalYi, southboundYi, alwaysDaily)
        }
    }

    suspend fun currentSettings(): UserSettings = prefs.settingsFlow.first()
}
