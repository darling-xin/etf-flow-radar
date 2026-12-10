package com.etfflow.radar.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.etfflow.radar.data.local.ThemeMode
import com.etfflow.radar.data.local.UserSettings
import com.etfflow.radar.ui.theme.LocalRadarColors
import com.etfflow.radar.worker.EvaluatedAlert
import com.etfflow.radar.worker.NotificationHelper
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: UserSettings,
    onTestAndSaveUrl: (String, (Result<String>) -> Unit) -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onSaveThresholds: (Double, Double, Double, Double, Boolean) -> Unit
) {
    val colors = LocalRadarColors.current
    val context = LocalContext.current

    var urlText by remember(settings.baseUrl) { mutableStateOf(settings.baseUrl) }
    var testMsg by remember { mutableStateOf<String?>(null) }

    var hkThresh by remember(settings.hkBiopharmaThresholdYi) { mutableDoubleStateOf(settings.hkBiopharmaThresholdYi) }
    var broadSingleThresh by remember(settings.broadSingleThresholdYi) { mutableDoubleStateOf(settings.broadSingleThresholdYi) }
    var broadTotalThresh by remember(settings.broadTotalThresholdYi) { mutableDoubleStateOf(settings.broadTotalThresholdYi) }
    var sbThresh by remember(settings.southboundThresholdYi) { mutableDoubleStateOf(settings.southboundThresholdYi) }
    var alwaysDaily by remember(settings.alwaysNotifyDailySummary) { mutableStateOf(settings.alwaysNotifyDailySummary) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Data source URL
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.cardBg)
                .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("静态数据源托管地址", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            OutlinedTextField(
                value = urlText,
                onValueChange = { urlText = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("CDN / Cloudflare Pages / 本地 URL") }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    testMsg = "正在测试连通性..."
                    onTestAndSaveUrl(urlText) { res ->
                        testMsg = res.getOrElse { "失败：${it.message}" }
                    }
                }) {
                    Text("测试并保存", fontSize = 12.sp)
                }
                OutlinedButton(onClick = { urlText = UserSettings.DEFAULT_BASE_URL }) {
                    Text("默认 CDN 源", fontSize = 12.sp)
                }
                OutlinedButton(onClick = { urlText = UserSettings.LOCAL_DEV_URL }) {
                    Text("本地调试", fontSize = 12.sp)
                }
            }
            testMsg?.let { Text(it, fontSize = 11.sp, color = colors.accent) }
        }

        // 2. Theme mode
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.cardBg)
                .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("外观主题", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    ThemeMode.LIGHT to "浅色财经",
                    ThemeMode.DARK to "深色护眼",
                    ThemeMode.SYSTEM to "跟随系统"
                ).forEach { (mode, label) ->
                    val active = settings.themeMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) colors.accent else colors.subtleBg)
                            .clickable { onSelectTheme(mode) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, fontSize = 12.sp, color = if (active) androidx.compose.ui.graphics.Color.White else colors.textPrimary)
                    }
                }
            }
        }

        // 3. Nightly Alert Thresholds & Battery guide
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.cardBg)
                .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("晚间 23:30 原生异动通知阈值", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)

            ThresholdSlider("港股创新药单日阈值", hkThresh, 1f..30f, "亿") { hkThresh = it }
            ThresholdSlider("单宽基单日阈值", broadSingleThresh, 10f..200f, "亿") { broadSingleThresh = it }
            ThresholdSlider("7宽基合计单日阈值", broadTotalThresh, 20f..300f, "亿") { broadTotalThresh = it }
            ThresholdSlider("南向资金单日阈值", sbThresh, 20f..300f, "亿港元") { sbThresh = it }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("每日盘后简报必推（无视阈值）", fontSize = 12.sp, color = colors.textPrimary)
                Switch(checked = alwaysDaily, onCheckedChange = { alwaysDaily = it })
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    onSaveThresholds(hkThresh, broadSingleThresh, broadTotalThresh, sbThresh, alwaysDaily)
                    testMsg = "阈值设置已保存"
                }) {
                    Text("保存阈值", fontSize = 12.sp)
                }
                OutlinedButton(onClick = {
                    NotificationHelper.showAlertNotification(
                        context,
                        EvaluatedAlert(
                            title = "测试通知：港股创新药单日净流入 +6.80亿",
                            body = "港股创新药 +6.80亿 | 沪深300 +52.40亿 | 南向 +118.20亿",
                            targetTab = "dashboard",
                            targetBasketId = "hk_biopharma"
                        ),
                        notificationId = 9999
                    )
                }) {
                    Text("立即测试通知", fontSize = 12.sp)
                }
            }

            Spacer(Modifier.height(4.dp))
            OutlinedButton(onClick = {
                val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                runCatching { context.startActivity(intent) }.onFailure {
                    val appIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    context.startActivity(appIntent)
                }
            }) {
                Text("防杀后台：前往电池优化白名单", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ThresholdSlider(
    label: String,
    value: Double,
    range: ClosedFloatingPointRange<Float>,
    unit: String,
    onChange: (Double) -> Unit
) {
    val colors = LocalRadarColors.current
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 12.sp, color = colors.textSecondary)
            Text("${value.roundToInt()} $unit", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.accent)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt().toDouble()) },
            valueRange = range
        )
    }
}
