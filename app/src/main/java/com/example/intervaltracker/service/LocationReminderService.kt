package com.example.intervaltracker.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.example.intervaltracker.data.PreferencesManager
import com.example.intervaltracker.util.NotificationHelper

class LocationReminderService : Service() {

    private lateinit var prefsManager: PreferencesManager
    private val handler = Handler(Looper.getMainLooper())
    private var screenReceiverRegistered = false

    private val inspectRunnable = object : Runnable {
        override fun run() {
            if (prefsManager.isServiceRunning()) {
                ReminderEngine.checkOverdue(applicationContext, "服务30秒巡检")
                handler.postDelayed(this, INSPECT_INTERVAL_MS)
            }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            val label = when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> "亮屏检测"
                Intent.ACTION_USER_PRESENT -> "解锁检测"
                else -> "屏幕事件"
            }
            ReminderEngine.checkOverdue(context.applicationContext, label)
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        prefsManager = PreferencesManager(this)
        registerScreenReceiver()
        handler.postDelayed(inspectRunnable, INSPECT_INTERVAL_MS)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        val interval = prefsManager.getSavedIntervalMinutes()
        val next = prefsManager.getNextTriggerMillis().takeIf { it > 0L }
        val notification = NotificationHelper.buildServiceNotification(this, interval, next)

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NotificationHelper.SERVICE_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NotificationHelper.SERVICE_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NotificationHelper.SERVICE_NOTIFICATION_ID, notification)
        }

        when (action) {
            null -> {
                prefsManager.log("前台服务被系统重建 (START_STICKY)")
                ReminderEngine.restore(this, "服务重建")
            }
            ACTION_RECORD_NOW -> {
                ReminderEngine.executeLocationAndAlert(this, isInitial = true, source = "通知栏立即记录", onComplete = null)
            }
            ACTION_ENSURE -> {
                TrackerState.update(alive = prefsManager.isServiceRunning(), nextTriggerMillis = next)
            }
        }

        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (prefsManager.isServiceRunning()) {
            prefsManager.log("检测到最近任务划掉，尝试恢复守护")
            ReminderEngine.restore(applicationContext, "划掉最近任务")
        }
    }

    private fun registerScreenReceiver() {
        if (screenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenReceiver, filter, RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(screenReceiver, filter)
            }
            screenReceiverRegistered = true
        }
    }

    private fun unregisterScreenReceiver() {
        if (!screenReceiverRegistered) return
        runCatching { unregisterReceiver(screenReceiver) }
        screenReceiverRegistered = false
    }

    private fun stopSelfCleanly() {
        handler.removeCallbacks(inspectRunnable)
        unregisterScreenReceiver()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isRunning = false
        handler.removeCallbacks(inspectRunnable)
        unregisterScreenReceiver()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        @Volatile
        var isRunning: Boolean = false
            private set

        private const val INSPECT_INTERVAL_MS = 30_000L

        const val ACTION_ENSURE = "com.example.intervaltracker.ACTION_ENSURE"
        const val ACTION_STOP = "com.example.intervaltracker.ACTION_STOP"
        const val ACTION_RECORD_NOW = "com.example.intervaltracker.ACTION_RECORD_NOW"

        fun stop(context: Context) {
            if (!isRunning) return
            runCatching {
                context.startService(Intent(context, LocationReminderService::class.java).apply {
                    action = ACTION_STOP
                })
            }
        }
    }
}
