package com.example.intervaltracker

import android.app.Application
import com.example.intervaltracker.util.NotificationHelper
import org.osmdroid.config.Configuration

class IntervalTrackerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createNotificationChannels(this)
        val config = Configuration.getInstance()
        config.load(this, getSharedPreferences("osmdroid_prefs", MODE_PRIVATE))
        config.userAgentValue = "IntervalTracker/1.2 (Android)"
        config.tileFileSystemCacheMaxBytes = 50L * 1024L * 1024L
        config.tileDownloadThreads = 2
        config.tileFileSystemThreads = 1
    }
}
