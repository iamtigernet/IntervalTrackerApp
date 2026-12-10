package com.example.intervaltracker

import android.app.Application
import com.example.intervaltracker.util.NotificationHelper
import org.osmdroid.config.Configuration

class IntervalTrackerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createNotificationChannels(this)
        Configuration.getInstance().userAgentValue = packageName
    }
}
