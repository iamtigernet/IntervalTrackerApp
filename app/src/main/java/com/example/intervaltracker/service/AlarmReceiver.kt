package com.example.intervaltracker.service

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.intervaltracker.data.AppDatabase
import com.example.intervaltracker.data.LocationPointEntity
import com.example.intervaltracker.data.PreferencesManager
import com.example.intervaltracker.util.NotificationHelper
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val prefs = PreferencesManager(context)
        if (!prefs.isServiceRunning()) return

        // Schedule next wakeup first so intervals stay consistent
        AlarmScheduler.scheduleNext(context, prefs.getSavedIntervalMinutes())

        try {
            LocationReminderService.recordOnce(context, isInitial = false)
        } catch (_: Exception) {
            // Fallback on Android 12+ if background FGS start is restricted
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    fallbackRecordLastLocation(context)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fallbackRecordLastLocation(context: Context) {
        val now = System.currentTimeMillis()
        val timeText = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(now))
        val client = LocationServices.getFusedLocationProviderClient(context)
        val loc = try {
            client.lastLocation.await()
        } catch (_: Exception) {
            null
        }
        if (loc != null) {
            AppDatabase.getInstance(context.applicationContext).locationDao().insertPoint(
                LocationPointEntity(
                    latitude = loc.latitude,
                    longitude = loc.longitude,
                    accuracy = loc.accuracy,
                    timestamp = now,
                    isManual = false
                )
            )
            val summary = String.format(Locale.US, "%.5f, %.5f (精度 %.0fm)", loc.latitude, loc.longitude, loc.accuracy)
            NotificationHelper.showReminderNotification(context.applicationContext, timeText, summary)
        } else {
            NotificationHelper.showReminderNotification(context.applicationContext, timeText, "提醒时间到，请在设置中允许后台定位")
        }
    }
}
