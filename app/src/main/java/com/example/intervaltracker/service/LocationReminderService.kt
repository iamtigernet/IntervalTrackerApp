package com.example.intervaltracker.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import com.example.intervaltracker.data.AppDatabase
import com.example.intervaltracker.data.LocationPointEntity
import com.example.intervaltracker.data.PreferencesManager
import com.example.intervaltracker.util.LocationFetcher
import com.example.intervaltracker.util.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LocationReminderService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var prefsManager: PreferencesManager

    override fun onCreate() {
        super.onCreate()
        prefsManager = PreferencesManager(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTracking()
                return START_NOT_STICKY
            }

            ACTION_TRIGGER_REMINDER -> {
                val intervalMinutes = prefsManager.getSavedIntervalMinutes()
                val nextTrigger = AlarmScheduler.scheduleNext(this, intervalMinutes)
                TrackerState.update(alive = true, nextTriggerMillis = nextTrigger)
                ensureForeground(intervalMinutes, nextTrigger)
                triggerLocationAndNotify(isInitial = false)
            }

            ACTION_UPDATE_INTERVAL -> {
                val intervalMinutes = prefsManager.getSavedIntervalMinutes()
                if (prefsManager.isServiceRunning()) {
                    val nextTrigger = AlarmScheduler.scheduleNext(this, intervalMinutes)
                    TrackerState.update(alive = true, nextTriggerMillis = nextTrigger)
                    ensureForeground(intervalMinutes, nextTrigger)
                }
            }

            ACTION_START, null -> {
                val intervalMinutes = intent?.getIntExtra(
                    EXTRA_INTERVAL_MINUTES,
                    prefsManager.getSavedIntervalMinutes()
                ) ?: prefsManager.getSavedIntervalMinutes()

                prefsManager.setIntervalMinutes(intervalMinutes)
                prefsManager.setServiceRunning(true)

                val nextTrigger = AlarmScheduler.scheduleNext(this, intervalMinutes)
                TrackerState.update(alive = true, nextTriggerMillis = nextTrigger)
                ensureForeground(intervalMinutes, nextTrigger)

                if (intent?.action == ACTION_START) {
                    triggerLocationAndNotify(isInitial = true)
                }
            }
        }
        return START_STICKY
    }

    private fun ensureForeground(intervalMinutes: Int, nextTriggerMillis: Long?) {
        val notification = NotificationHelper.buildServiceNotification(
            this,
            intervalMinutes,
            nextTriggerMillis
        )
        startForeground(NotificationHelper.SERVICE_NOTIFICATION_ID, notification)
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NotificationHelper.SERVICE_NOTIFICATION_ID, notification)
    }

    private fun triggerLocationAndNotify(isInitial: Boolean) {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "Guiji::ReminderWakeLock"
        ).apply {
            setReferenceCounted(false)
            acquire(15_000L)
        }

        serviceScope.launch {
            try {
                val now = System.currentTimeMillis()
                val timeText = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(now))
                val location = LocationFetcher.fetchFreshLocation(applicationContext)

                if (location != null) {
                    AppDatabase.getInstance(applicationContext).locationDao().insertPoint(
                        LocationPointEntity(
                            latitude = location.latitude,
                            longitude = location.longitude,
                            accuracy = location.accuracy,
                            timestamp = now,
                            isManual = false
                        )
                    )
                    val summary = String.format(
                        Locale.US,
                        "%.5f, %.5f (精度 %.0fm)",
                        location.latitude,
                        location.longitude,
                        location.accuracy
                    )
                    if (!isInitial) {
                        NotificationHelper.showReminderNotification(applicationContext, timeText, summary)
                    }
                } else if (!isInitial) {
                    NotificationHelper.showReminderNotification(
                        applicationContext,
                        timeText,
                        "提醒时间到，但未获取到定位（请检查后台定位权限）"
                    )
                }
            } finally {
                if (wakeLock.isHeld) {
                    runCatching { wakeLock.release() }
                }
            }
        }
    }

    private fun stopTracking() {
        AlarmScheduler.cancel(this)
        prefsManager.setServiceRunning(false)
        TrackerState.update(alive = false, nextTriggerMillis = null)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        TrackerState.update(alive = false, nextTriggerMillis = null)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.example.intervaltracker.ACTION_START"
        const val ACTION_STOP = "com.example.intervaltracker.ACTION_STOP"
        const val ACTION_TRIGGER_REMINDER = "com.example.intervaltracker.ACTION_TRIGGER_REMINDER"
        const val ACTION_UPDATE_INTERVAL = "com.example.intervaltracker.ACTION_UPDATE_INTERVAL"
        const val EXTRA_INTERVAL_MINUTES = "extra_interval_minutes"

        fun start(context: Context, intervalMinutes: Int) {
            val intent = Intent(context, LocationReminderService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_INTERVAL_MINUTES, intervalMinutes)
            }
            context.startForegroundService(intent)
        }

        fun updateInterval(context: Context) {
            val intent = Intent(context, LocationReminderService::class.java).apply {
                action = ACTION_UPDATE_INTERVAL
            }
            context.startService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, LocationReminderService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
