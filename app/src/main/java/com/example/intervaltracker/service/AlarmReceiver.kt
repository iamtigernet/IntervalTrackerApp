package com.example.intervaltracker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.intervaltracker.data.PreferencesManager

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val prefs = PreferencesManager(context)
        if (!prefs.isServiceRunning()) return

        val triggerIntent = Intent(context, LocationReminderService::class.java).apply {
            action = LocationReminderService.ACTION_TRIGGER_REMINDER
        }
        try {
            if (TrackerState.isServiceAlive.value) {
                // Service is already resident in foreground: safe to deliver directly
                context.startService(triggerIntent)
            } else {
                // Service was killed by OS; attempt to restart as foreground service
                context.startForegroundService(triggerIntent)
            }
        } catch (_: Exception) {
            // Ignored if OS strictly blocks background FGS start when user denied battery optimization
        }
    }
}
