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
        config.userAgentValue = "IntervalTracker/1.1 (Android; +https://github.com/iamtigernet/IntervalTrackerApp)"
    }
}
