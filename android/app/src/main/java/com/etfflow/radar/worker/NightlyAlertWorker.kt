package com.etfflow.radar.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.etfflow.radar.data.local.UserPreferences
import com.etfflow.radar.data.remote.StaticDataRepository
import java.time.DayOfWeek
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

class NightlyAlertWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = UserPreferences(applicationContext)
        val settings = prefs.current()
        val repo = StaticDataRepository(applicationContext)

        return try {
            val manifest = repo.fetchManifest(settings.baseUrl, forceRefresh = true)
            val latestDate = manifest.latestTradeDate
            if (!latestDate.isNullOrBlank() && latestDate > settings.lastNotifiedDate) {
                val alerts = repo.fetchAlerts(settings.baseUrl)
                val evaluated = AlertEvaluator.evaluate(alerts, settings)
                if (evaluated != null) {
                    NotificationHelper.showAlertNotification(applicationContext, evaluated)
                }
                prefs.markNotifiedDate(latestDate)
            }
            scheduleNextWindow(applicationContext)
            Result.success()
        } catch (_: Exception) {
            scheduleNextWindow(applicationContext)
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "nightly_etf_flow_alert_window"
        private val CN_ZONE: ZoneId = ZoneId.of("Asia/Shanghai")

        // 对应北京时间盘后披露与早盘兜底窗口：23:30、23:55、次日 08:45
        private val WINDOWS = listOf(
            8 to 45,
            23 to 30,
            23 to 55
        )

        fun computeDelayMillisToNextWindow(now: ZonedDateTime = ZonedDateTime.now(CN_ZONE)): Long {
            val candidates = mutableListOf<ZonedDateTime>()
            for (dayOffset in 0L..4L) {
                val date = now.toLocalDate().plusDays(dayOffset)
                val dow = date.dayOfWeek
                // 周一到周六覆盖周五晚 23:30 与周六早 08:45 兜底，避开周六晚与周日
                if (dow == DayOfWeek.SUNDAY) continue
                for ((h, m) in WINDOWS) {
                    if (dow == DayOfWeek.SATURDAY && h >= 20) continue
                    if (dow == DayOfWeek.MONDAY && h < 12) continue
                    val target = ZonedDateTime.of(date.year, date.monthValue, date.dayOfMonth, h, m, 0, 0, CN_ZONE)
                    if (target.isAfter(now.plusSeconds(30))) {
                        candidates.add(target)
                    }
                }
            }
            val next = candidates.minOrNull() ?: now.plusHours(6)
            return Duration.between(now, next).toMillis().coerceAtLeast(60_000L)
        }

        fun scheduleNextWindow(context: Context) {
            val delayMs = computeDelayMillisToNextWindow()
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val req = OneTimeWorkRequestBuilder<NightlyAlertWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                req
            )
        }
    }
}
