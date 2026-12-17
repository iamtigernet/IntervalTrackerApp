package com.example.intervaltracker.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.intervaltracker.data.PreferencesManager
import com.example.intervaltracker.ui.MainActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AlarmScheduler {
    const val ACTION_MAIN_ALARM = "com.example.intervaltracker.ACTION_MAIN_ALARM"
    const val ACTION_BACKUP_ALARM = "com.example.intervaltracker.ACTION_BACKUP_ALARM"

    private const val REQUEST_CODE_MAIN = 3001
    private const val REQUEST_CODE_BACKUP = 3002
    private const val REQUEST_CODE_SHOW = 3010
    private const val BACKUP_DELAY_MS = 20_000L

    fun scheduleNext(context: Context, intervalMinutes: Int): Long {
        val triggerAt = System.currentTimeMillis() + intervalMinutes.coerceAtLeast(1) * 60_000L
        scheduleAt(context, triggerAt, "常规排期(${intervalMinutes}分)")
        return triggerAt
    }

    fun scheduleAt(context: Context, triggerAtMillis: Long, reason: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = PreferencesManager(context)
        val mainPi = buildAlarmPendingIntent(context, ACTION_MAIN_ALARM, REQUEST_CODE_MAIN)
        val backupPi = buildAlarmPendingIntent(context, ACTION_BACKUP_ALARM, REQUEST_CODE_BACKUP)
        val showPi = PendingIntent.getActivity(
            context,
            REQUEST_CODE_SHOW,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        val timeText = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(triggerAtMillis))

        if (canExact) {
            try {
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAtMillis, showPi),
                    mainPi
                )
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis + BACKUP_DELAY_MS,
                    backupPi
                )
                prefs.log("预约双路闹钟 -> $timeText (+20s 备用) [$reason]")
            } catch (e: SecurityException) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, mainPi)
                prefs.log("⚠ 精确闹钟被拒，降级预约 -> $timeText (${e.message})")
            }
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, mainPi)
            prefs.log("⚠ 无精确闹钟权限，降级预约 -> $timeText [$reason]")
        }
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(buildAlarmPendingIntent(context, ACTION_MAIN_ALARM, REQUEST_CODE_MAIN))
        alarmManager.cancel(buildAlarmPendingIntent(context, ACTION_BACKUP_ALARM, REQUEST_CODE_BACKUP))
    }

    private fun buildAlarmPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
