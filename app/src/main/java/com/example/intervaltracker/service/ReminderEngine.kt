package com.example.intervaltracker.service

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.example.intervaltracker.data.AppDatabase
import com.example.intervaltracker.data.LocationPointEntity
import com.example.intervaltracker.data.PreferencesManager
import com.example.intervaltracker.util.AlarmPlayer
import com.example.intervaltracker.util.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReminderEngine {
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private const val MAX_CATCHUP_LATE_MS = 2 * 60 * 60_000L

    fun startTracking(context: Context, intervalMinutes: Int) {
        val appCtx = context.applicationContext
        val prefs = PreferencesManager(appCtx)
        prefs.setIntervalMinutes(intervalMinutes)
        prefs.setServiceRunning(true)

        val next = AlarmScheduler.scheduleNext(appCtx, intervalMinutes)
        prefs.setNextTriggerMillis(next)
        TrackerState.update(alive = true, nextTriggerMillis = next)
        prefs.log("启动守护：每 ${intervalMinutes} 分钟")

        ensureServiceRunning(appCtx, intervalMinutes, next)
        executeLocationAndAlert(appCtx, isInitial = true, source = "启动首次记录", onComplete = null)
    }

    fun stopTracking(context: Context) {
        val appCtx = context.applicationContext
        val prefs = PreferencesManager(appCtx)
        AlarmScheduler.cancel(appCtx)
        prefs.setServiceRunning(false)
        prefs.setNextTriggerMillis(0L)
        TrackerState.update(alive = false, nextTriggerMillis = null)
        prefs.log("手动停止守护")
        LocationReminderService.stop(appCtx)
    }

    fun updateInterval(context: Context, intervalMinutes: Int) {
        val appCtx = context.applicationContext
        val prefs = PreferencesManager(appCtx)
        prefs.setIntervalMinutes(intervalMinutes)
        if (prefs.isServiceRunning()) {
            val next = AlarmScheduler.scheduleNext(appCtx, intervalMinutes)
            prefs.setNextTriggerMillis(next)
            TrackerState.update(alive = true, nextTriggerMillis = next)
            prefs.log("更新间隔为 ${intervalMinutes} 分钟")
            ensureServiceRunning(appCtx, intervalMinutes, next)
        }
    }

    fun scheduleTestIn10Seconds(context: Context) {
        val appCtx = context.applicationContext
        val prefs = PreferencesManager(appCtx)
        if (!prefs.isServiceRunning()) {
            prefs.setServiceRunning(true)
        }
        val triggerAt = System.currentTimeMillis() + 10_000L
        prefs.setNextTriggerMillis(triggerAt)
        TrackerState.update(alive = true, nextTriggerMillis = triggerAt)
        AlarmScheduler.scheduleAt(appCtx, triggerAt, "10秒测试")
        ensureServiceRunning(appCtx, prefs.getSavedIntervalMinutes(), triggerAt)
    }

    fun restore(context: Context, source: String, onComplete: (() -> Unit)? = null) {
        val appCtx = context.applicationContext
        val prefs = PreferencesManager(appCtx)
        if (!prefs.isServiceRunning()) {
            TrackerState.update(alive = false, nextTriggerMillis = null)
            onComplete?.invoke()
            return
        }

        if (checkOverdue(appCtx, source, onComplete)) {
            return
        }

        val interval = prefs.getSavedIntervalMinutes()
        var next = prefs.getNextTriggerMillis()
        val now = System.currentTimeMillis()
        if (next <= now) {
            next = AlarmScheduler.scheduleNext(appCtx, interval)
            prefs.setNextTriggerMillis(next)
        } else {
            AlarmScheduler.scheduleAt(appCtx, next, "恢复重挂[$source]")
        }
        TrackerState.update(alive = true, nextTriggerMillis = next)
        ensureServiceRunning(appCtx, interval, next)
        onComplete?.invoke()
    }

    fun checkOverdue(context: Context, source: String, onComplete: (() -> Unit)? = null): Boolean {
        val appCtx = context.applicationContext
        val prefs = PreferencesManager(appCtx)

        val shouldTrigger: Boolean
        val interval: Int
        val next: Long

        synchronized(lock) {
            if (!prefs.isServiceRunning()) {
                onComplete?.invoke()
                return false
            }
            val now = System.currentTimeMillis()
            val due = prefs.getNextTriggerMillis()
            if (due <= 0L || due > now + 3_000L) {
                onComplete?.invoke()
                return false
            }

            interval = prefs.getSavedIntervalMinutes()
            val late = now - due

            if (late > MAX_CATCHUP_LATE_MS) {
                next = AlarmScheduler.scheduleNext(appCtx, interval)
                prefs.setNextTriggerMillis(next)
                TrackerState.update(alive = true, nextTriggerMillis = next)
                prefs.log("过期超过2小时(${late / 60_000}分)，跳过补发并开启新周期 [$source]")
                ensureServiceRunning(appCtx, interval, next)
                onComplete?.invoke()
                return true
            }

            if (late > 60_000L) {
                prefs.log("⚠ 闹钟延迟 ${late / 1000} 秒，由「$source」补发")
            } else {
                prefs.log("触发准时提醒 [${source}]")
            }

            // Advance nextTriggerMillis synchronously BEFORE async work for idempotency
            next = AlarmScheduler.scheduleNext(appCtx, interval)
            prefs.setNextTriggerMillis(next)
            TrackerState.update(alive = true, nextTriggerMillis = next)
            shouldTrigger = true
        }

        if (shouldTrigger) {
            ensureServiceRunning(appCtx, interval, next)
            executeLocationAndAlert(appCtx, isInitial = false, source = source, onComplete = onComplete)
        }
        return shouldTrigger
    }

    fun ensureServiceRunning(context: Context, intervalMinutes: Int, nextTriggerMillis: Long) {
        if (LocationReminderService.isRunning) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.notify(
                NotificationHelper.SERVICE_NOTIFICATION_ID,
                NotificationHelper.buildServiceNotification(context, intervalMinutes, nextTriggerMillis)
            )
            return
        }
        runCatching {
            val intent = Intent(context, LocationReminderService::class.java).apply {
                action = LocationReminderService.ACTION_ENSURE
            }
            context.startForegroundService(intent)
        }.onFailure { e ->
            PreferencesManager(context).log("⚠ 后台拉起前台服务受限：${e.javaClass.simpleName}")
        }
    }

    fun executeLocationAndAlert(
        context: Context,
        isInitial: Boolean,
        source: String,
        onComplete: (() -> Unit)?
    ) {
        val appCtx = context.applicationContext
        val prefs = PreferencesManager(appCtx)
        val pm = appCtx.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "Guiji::ReminderWakeLock"
        ).apply {
            setReferenceCounted(false)
            acquire(20_000L)
        }

        engineScope.launch {
            try {
                if (!isInitial) {
                    AlarmPlayer.playAlert(appCtx)
                }

                val now = System.currentTimeMillis()
                val timeText = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(now))
                val location = com.example.intervaltracker.util.LocationFetcher.fetchFreshLocation(appCtx)

                if (location != null) {
                    AppDatabase.getInstance(appCtx).locationDao().insertPoint(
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
                    prefs.log("已记录位置：$summary [$source]")
                    if (!isInitial) {
                        NotificationHelper.showReminderNotification(appCtx, timeText, summary)
                    }
                } else {
                    prefs.log("⚠ 未获取到定位 [$source]")
                    if (!isInitial) {
                        NotificationHelper.showReminderNotification(
                            appCtx,
                            timeText,
                            "提醒时间到，但未获取到定位（请检查后台定位权限）"
                        )
                    }
                }
            } finally {
                if (wakeLock.isHeld) {
                    runCatching { wakeLock.release() }
                }
                onComplete?.invoke()
            }
        }
    }
}
