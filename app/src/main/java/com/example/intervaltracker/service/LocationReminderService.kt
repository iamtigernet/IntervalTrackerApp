package com.example.intervaltracker.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import com.example.intervaltracker.data.AppDatabase
import com.example.intervaltracker.data.LocationPointEntity
import com.example.intervaltracker.data.PreferencesManager
import com.example.intervaltracker.util.NotificationHelper
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LocationReminderService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var fusedLocationClient: FusedLocationProviderClient

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val isInitial = intent?.getBooleanExtra(EXTRA_IS_INITIAL, false) ?: false
        val intervalMinutes = PreferencesManager(this).getSavedIntervalMinutes()

        startForeground(
            NotificationHelper.SERVICE_NOTIFICATION_ID,
            NotificationHelper.buildServiceNotification(this, intervalMinutes)
        )

        serviceScope.launch {
            try {
                recordAndNotify(isInitial)
            } finally {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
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
        val cts = CancellationTokenSource()
        return try {
            withTimeoutOrNull(10_000L) {
                fusedLocationClient.getCurrentLocation(
                    Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                    cts.token
                ).await()
            } ?: fusedLocationClient.lastLocation.await()
        } catch (_: Exception) {
            null
        } finally {
            cts.cancel()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val EXTRA_IS_INITIAL = "extra_is_initial"

        fun recordOnce(context: Context, isInitial: Boolean) {
            val intent = Intent(context, LocationReminderService::class.java).apply {
                putExtra(EXTRA_IS_INITIAL, isInitial)
            }
            context.startForegroundService(intent)
        }
    }
}
