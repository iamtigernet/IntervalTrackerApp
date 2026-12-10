package com.example.intervaltracker.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.Looper
import com.example.intervaltracker.data.AppDatabase
import com.example.intervaltracker.data.LocationPointEntity
import com.example.intervaltracker.data.PreferencesManager
import com.example.intervaltracker.util.NotificationHelper
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

class LocationReminderService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var timerJob: Job? = null
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var prefsManager: PreferencesManager

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        prefsManager = PreferencesManager(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTracking()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                val intervalMinutes = intent?.getIntExtra(
                    EXTRA_INTERVAL_MINUTES,
                    prefsManager.getSavedIntervalMinutes()
                ) ?: prefsManager.getSavedIntervalMinutes()

                prefsManager.setIntervalMinutes(intervalMinutes)
                prefsManager.setServiceRunning(true)

                startForeground(
                    NotificationHelper.SERVICE_NOTIFICATION_ID,
                    NotificationHelper.buildServiceNotification(this, intervalMinutes)
                )
                startIntervalLoop(intervalMinutes)
            }
        }
        return START_STICKY
    }

    private fun startIntervalLoop(intervalMinutes: Int) {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            val intervalMillis = intervalMinutes * 60_000L
            // 启动时先记录一次初始起点，随后按设定时间间隔循环提醒并记录
            recordAndNotify(isInitial = true)
            while (isActive) {
                delay(intervalMillis)
                recordAndNotify(isInitial = false)
            }
        }
    }

    private suspend fun recordAndNotify(isInitial: Boolean) {
        val now = System.currentTimeMillis()
        val timeText = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(now))
        val location = fetchCurrentLocation()

        if (location != null) {
            val entity = LocationPointEntity(
                latitude = location.latitude,
                longitude = location.longitude,
                accuracy = location.accuracy,
                timestamp = now,
                isManual = false
            )
            AppDatabase.getInstance(applicationContext).locationDao().insertPoint(entity)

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
                "提醒时间到，但未能获取到定位信息"
            )
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchCurrentLocation(): android.location.Location? {
        return try {
            val current = fusedLocationClient.getCurrentLocation(
                Priority.PRIORITY_HIGH_ACCURACY,
                null
            ).await()
            current ?: fusedLocationClient.lastLocation.await() ?: requestSingleUpdate()
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleUpdate(): android.location.Location? =
        suspendCancellableCoroutine { cont ->
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
                .setMaxUpdates(1)
                .build()
            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    fusedLocationClient.removeLocationUpdates(this)
                    if (cont.isActive) {
                        cont.resume(result.lastLocation)
                    }
                }
            }
            fusedLocationClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
            cont.invokeOnCancellation {
                fusedLocationClient.removeLocationUpdates(callback)
            }
        }

    private fun stopTracking() {
        timerJob?.cancel()
        prefsManager.setServiceRunning(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        timerJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.example.intervaltracker.ACTION_START"
        const val ACTION_STOP = "com.example.intervaltracker.ACTION_STOP"
        const val EXTRA_INTERVAL_MINUTES = "extra_interval_minutes"

        fun start(context: Context, intervalMinutes: Int) {
            val intent = Intent(context, LocationReminderService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_INTERVAL_MINUTES, intervalMinutes)
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, LocationReminderService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
