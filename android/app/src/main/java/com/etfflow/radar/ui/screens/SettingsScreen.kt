package com.etfflow.radar.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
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
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Nightly Alert Thresholds & Battery guide
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.cardBg)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("晚间异动提醒", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(colors.accentSoft)
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text("23:30 自动核验", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = colors.accent)
                }
            }

            ThresholdSlider("港股创新药单日阈值", hkThresh, 1f..30f, "亿") { hkThresh = it }
            ThresholdSlider("单宽基单日阈值", broadSingleThresh, 10f..200f, "亿") { broadSingleThresh = it }
            ThresholdSlider("7宽基合计阈值", broadTotalThresh, 20f..300f, "亿") { broadTotalThresh = it }
            ThresholdSlider("南向资金阈值", sbThresh, 20f..300f, "亿港元") { sbThresh = it }

            HorizontalDivider(thickness = 0.5.dp, color = colors.border)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("每日盘后必发简报", fontSize = 13.sp, color = colors.textPrimary)
                Switch(
                    checked = alwaysDaily,
                    onCheckedChange = { alwaysDaily = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = colors.accent,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = colors.subtleBg
                    )
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        onSaveThresholds(hkThresh, broadSingleThresh, broadTotalThresh, sbThresh, alwaysDaily)
                        testMsg = "阈值设置已保存"
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = Color.White)
                ) {
                    Text("保存阈值", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
                Button(
                    onClick = {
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
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentSoft, contentColor = colors.accent)
                ) {
                    Text("发送测试通知", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = colors.border)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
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
                    }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("电池优化白名单", fontSize = 13.sp, color = colors.textPrimary)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(colors.accentSoft)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("建议开启", fontSize = 10.sp, color = colors.accent)
                    }
                    Icon(
                        Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // 2. Theme mode
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.cardBg)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("外观与主题", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.subtleBg)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    ThemeMode.LIGHT to "浅色晨光",
                    ThemeMode.DARK to "深色护眼",
                    ThemeMode.SYSTEM to "跟随系统"
                ).forEach { (mode, label) ->
                    val active = settings.themeMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) colors.accent else Color.Transparent)
                            .clickable { onSelectTheme(mode) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) Color.White else colors.textSecondary
                        )
                    }
                }
            }
        }

        // 3. Data source URL
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.cardBg)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("数据源配置", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            OutlinedTextField(
                value = urlText,
                onValueChange = { urlText = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.subtleBg,
                    unfocusedContainerColor = colors.subtleBg,
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = Color.Transparent
                ),
                label = { Text("数据源地址") }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (urlText == UserSettings.DEFAULT_BASE_URL) colors.accentSoft else colors.subtleBg)
                        .clickable { urlText = UserSettings.DEFAULT_BASE_URL }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        "默认 CDN",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (urlText == UserSettings.DEFAULT_BASE_URL) colors.accent else colors.textSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (urlText == UserSettings.LOCAL_DEV_URL) colors.accentSoft else colors.subtleBg)
                        .clickable { urlText = UserSettings.LOCAL_DEV_URL }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        "本地调试",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (urlText == UserSettings.LOCAL_DEV_URL) colors.accent else colors.textSecondary
                    )
                }
            }
            Button(
                onClick = {
                    testMsg = "正在测试连通性..."
                    onTestAndSaveUrl(urlText) { res ->
                        testMsg = res.getOrElse { "失败：${it.message}" }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = Color.White)
            ) {
                Text("测试连通并保存", fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            testMsg?.let { msg ->
                val isErr = msg.startsWith("失败")
                Text(
                    msg,
                    fontSize = 12.sp,
                    color = if (isErr) colors.up else colors.down
                )
            }
        }

        Spacer(Modifier.height(12.dp))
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
            Text("${value.roundToInt()} $unit", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.accent)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt().toDouble()) },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.subtleBg
            )
        )
    }
}
