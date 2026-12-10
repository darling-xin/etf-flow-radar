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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
                val pageTitle = when (state.activeTab) {
                    MainTab.DASHBOARD -> "资金雷达"
                    MainTab.STOCK_CONNECT -> "南北向资金"
                    MainTab.TABLES -> "明细矩阵"
                    MainTab.TOP12 -> "全市场资金榜"
                    MainTab.SETTINGS -> "提醒与设置"
                }

                Scaffold(
                    containerColor = colors.pageBg,
                    topBar = {
                        Column {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = colors.cardBg,
                                    titleContentColor = colors.textPrimary
                                ),
                                title = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(colors.accent),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "EF",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                        Text(
                                            text = pageTitle,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textPrimary
                                        )
                                        state.manifest?.latestTradeDate?.let { dt ->
                                            Spacer(Modifier.width(2.dp))
                                            Text(
                                                text = dt,
                                                fontSize = 12.sp,
                                                color = colors.textMuted
                                            )
                                        }
                                    }
                                },
                                actions = {
                                    IconButton(onClick = { viewModel.refreshAll(force = true) }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Refresh,
                                            contentDescription = "刷新",
                                            tint = colors.textSecondary
                                        )
                                    }
                                }
                            )
                            HorizontalDivider(thickness = 0.5.dp, color = colors.border)
                        }
                    },
                    bottomBar = {
                        Column {
                            HorizontalDivider(thickness = 0.5.dp, color = colors.border)
                            NavigationBar(
                                containerColor = colors.cardBg,
                                tonalElevation = 0.dp
                            ) {
                                MainTab.entries.forEach { tab ->
                                    val icon = when (tab) {
                                        MainTab.DASHBOARD -> Icons.Outlined.GridView
                                        MainTab.STOCK_CONNECT -> Icons.Outlined.SwapHoriz
                                        MainTab.TABLES -> Icons.Outlined.TableChart
                                        MainTab.TOP12 -> Icons.Outlined.Leaderboard
                                        MainTab.SETTINGS -> Icons.Outlined.Settings
                                    }
                                    val selected = state.activeTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(tab) },
                                        icon = {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = tab.label,
                                                modifier = Modifier.size(21.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = tab.label,
                                                fontSize = 11.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = colors.accent,
                                            selectedTextColor = colors.accent,
                                            unselectedIconColor = colors.textMuted,
                                            unselectedTextColor = colors.textMuted,
                                            indicatorColor = Color.Transparent
                                        )
                                    )
                                }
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
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                ) {
                                    Text(err, fontSize = 12.sp, color = colors.up)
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
