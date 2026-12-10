package com.etfflow.radar

import android.app.Application
import com.etfflow.radar.worker.NightlyAlertWorker
import com.etfflow.radar.worker.NotificationHelper

class EtfRadarApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannel(this)
        NightlyAlertWorker.scheduleNextWindow(this)
    }
}
