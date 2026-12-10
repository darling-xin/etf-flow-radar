package com.etfflow.radar.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.etfflow.radar.ui.screens.DashboardScreen
import com.etfflow.radar.ui.screens.SettingsScreen
import com.etfflow.radar.ui.screens.StockConnectScreen
import com.etfflow.radar.ui.screens.TablesScreen
import com.etfflow.radar.ui.screens.TopRankingsScreen
import com.etfflow.radar.ui.theme.EtfRadarTheme
import com.etfflow.radar.ui.theme.LocalRadarColors
import com.etfflow.radar.worker.NotificationHelper

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* granted or denied gracefully */ }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()
        handleIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsState()
            val state by viewModel.uiState.collectAsState()

            EtfRadarTheme(themeMode = settings.themeMode) {
                val colors = LocalRadarColors.current
                Scaffold(
                    containerColor = colors.pageBg,
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = colors.cardBg,
                                titleContentColor = colors.textPrimary
                            ),
                            title = {
                                Column {
                                    Text("ETF Flow Radar", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = state.manifest?.latestTradeDate?.let { "最新数据：$it" } ?: "港股创新药 · 宽基 · 南北向",
                                        fontSize = 11.sp,
                                        color = colors.textMuted
                                    )
                                }
                            },
                            actions = {
                                IconButton(onClick = { viewModel.refreshAll(force = true) }) {
                                    Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = colors.textSecondary)
                                }
                            }
                        )
                    },
                    bottomBar = {
                        NavigationBar(containerColor = colors.cardBg) {
                            MainTab.entries.forEach { tab ->
                                val icon = when (tab) {
                                    MainTab.DASHBOARD -> Icons.Default.BarChart
                                    MainTab.STOCK_CONNECT -> Icons.Default.SwapHoriz
                                    MainTab.TABLES -> Icons.Default.Layers
                                    MainTab.TOP12 -> Icons.Default.EmojiEvents
                                    MainTab.SETTINGS -> Icons.Default.Settings
                                }
                                NavigationBarItem(
                                    selected = state.activeTab == tab,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = { Icon(icon, contentDescription = tab.label) },
                                    label = { Text(tab.label, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            state.error?.let { err ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(colors.upSoft)
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(err, fontSize = 11.sp, color = colors.up)
                                }
                            }

                            when (state.activeTab) {
                                MainTab.DASHBOARD -> DashboardScreen(
                                    state = state,
                                    onSelectBasket = { viewModel.selectBasket(it) },
                                    onRefreshIntraday = { viewModel.refreshIntraday() },
                                    onOpenStockConnect = { viewModel.selectTab(MainTab.STOCK_CONNECT) }
                                )
                                MainTab.STOCK_CONNECT -> StockConnectScreen(data = state.stockConnect)
                                MainTab.TABLES -> TablesScreen(
                                    baskets = state.manifest?.baskets ?: emptyList(),
                                    selectedBasketId = state.selectedBasketId,
                                    onSelectBasket = { viewModel.selectBasket(it) },
                                    crossBasket = state.crossBasket,
                                    matrix = state.matrixCache[state.selectedBasketId]
                                )
                                MainTab.TOP12 -> TopRankingsScreen(data = state.top12)
                                MainTab.SETTINGS -> SettingsScreen(
                                    settings = settings,
                                    onTestAndSaveUrl = { url, cb -> viewModel.updateBaseUrl(url, cb) },
                                    onSelectTheme = { viewModel.updateThemeMode(it) },
                                    onSaveThresholds = { hk, bs, bt, sb, ad ->
                                        viewModel.updateThresholds(hk, bs, bt, sb, ad)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val tab = intent?.getStringExtra(NotificationHelper.EXTRA_TAB)
        val basketId = intent?.getStringExtra(NotificationHelper.EXTRA_BASKET_ID)
        if (tab != null || basketId != null) {
            viewModel.handleDeepLink(tab, basketId)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
