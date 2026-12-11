package com.example.intervaltracker.service

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import com.example.intervaltracker.data.AppDatabase
import com.example.intervaltracker.data.LocationPointEntity
import com.example.intervaltracker.data.PreferencesManager
import com.example.intervaltracker.util.LocationFetcher
import com.example.intervaltracker.util.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LocationReminderService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var prefsManager: PreferencesManager
    private lateinit var locationManager: LocationManager
    private var watchdogJob: Job? = null
    private var nativeKeepAliveRegistered = false

    private val keepAliveListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (prefsManager.isServiceRunning() && nextTriggerMillis > 0L) {
                if (System.currentTimeMillis() >= nextTriggerMillis) {
                    checkAndTriggerIfDue(force = false)
                }
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

    @Volatile
    private var nextTriggerMillis: Long = 0L

    override fun onCreate() {
        super.onCreate()
        prefsManager = PreferencesManager(this)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTracking()
                return START_NOT_STICKY
            }

            ACTION_TRIGGER_REMINDER -> {
                checkAndTriggerIfDue(force = true)
            }

            ACTION_UPDATE_INTERVAL -> {
                if (prefsManager.isServiceRunning()) {
                    rescheduleNext()
                    startWatchdog()
                    registerNativeLocationKeepAlive()
                }
            }

            ACTION_START, null -> {
                if (intent?.action == ACTION_START && TrackerState.isServiceAlive.value) {
                    return START_STICKY
                }
                val intervalMinutes = intent?.getIntExtra(
                    EXTRA_INTERVAL_MINUTES,
                    prefsManager.getSavedIntervalMinutes()
                ) ?: prefsManager.getSavedIntervalMinutes()

                prefsManager.setIntervalMinutes(intervalMinutes)
                prefsManager.setServiceRunning(true)

                rescheduleNext()
                startWatchdog()
                registerNativeLocationKeepAlive()

                if (intent?.action == ACTION_START) {
                    triggerLocationAndNotify(isInitial = true)
                }
            }
        }
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun registerNativeLocationKeepAlive() {
        if (nativeKeepAliveRegistered) return
        runCatching {
            if (locationManager.isProviderEnabled(LocationManager.PASSIVE_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.PASSIVE_PROVIDER,
                    30_000L,
                    0f,
                    keepAliveListener,
                    Looper.getMainLooper()
                )
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    60_000L,
                    0f,
                    keepAliveListener,
                    Looper.getMainLooper()
                )
            }
            nativeKeepAliveRegistered = true
        }
    }

    private fun unregisterNativeLocationKeepAlive() {
        if (!nativeKeepAliveRegistered) return
        runCatching {
            locationManager.removeUpdates(keepAliveListener)
        }
        nativeKeepAliveRegistered = false
    }

    private fun startWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = serviceScope.launch {
            while (isActive) {
                delay(15_000L)
                if (prefsManager.isServiceRunning() && nextTriggerMillis > 0L) {
                    if (System.currentTimeMillis() >= nextTriggerMillis) {
                        checkAndTriggerIfDue(force = false)
                    }
                }
            }
        }
    }

    @Synchronized
    private fun checkAndTriggerIfDue(force: Boolean) {
        if (!prefsManager.isServiceRunning()) return
        val now = System.currentTimeMillis()
        if (!force && now < nextTriggerMillis) return
        if (force && nextTriggerMillis > 0L && (now + 10_000L) < nextTriggerMillis) return

        rescheduleNext()
        triggerLocationAndNotify(isInitial = false)
    }

    private fun rescheduleNext() {
        val intervalMinutes = prefsManager.getSavedIntervalMinutes()
        val next = AlarmScheduler.scheduleNext(this, intervalMinutes)
        nextTriggerMillis = next
        TrackerState.update(alive = true, nextTriggerMillis = next)
        ensureForeground(intervalMinutes, next)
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
        watchdogJob?.cancel()
        unregisterNativeLocationKeepAlive()
        AlarmScheduler.cancel(this)
        prefsManager.setServiceRunning(false)
        nextTriggerMillis = 0L
        TrackerState.update(alive = false, nextTriggerMillis = null)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        watchdogJob?.cancel()
        unregisterNativeLocationKeepAlive()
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
