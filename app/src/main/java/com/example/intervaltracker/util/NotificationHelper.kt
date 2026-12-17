package com.example.intervaltracker.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.intervaltracker.R
import com.example.intervaltracker.data.PreferencesManager
import com.example.intervaltracker.service.LocationReminderService
import com.example.intervaltracker.ui.MainActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object NotificationHelper {
    const val CHANNEL_SERVICE = "tracker_service_channel"
    const val CHANNEL_REMINDER = "tracker_reminder_channel_v2"
    const val SERVICE_NOTIFICATION_ID = 1001
    private const val REMINDER_NOTIFICATION_ID = 2001

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)

            val serviceChannel = NotificationChannel(
                CHANNEL_SERVICE,
                "归寂后台守护",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "保持应用在后台常驻并显示下次提醒倒计时"
            }

            // Channel sound set to null; AlarmPlayer plays via USAGE_ALARM for reliable audio
            val reminderChannel = NotificationChannel(
                CHANNEL_REMINDER,
                "定时打卡提醒",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "每次到达设定时间间隔时弹出提醒并记录当前位置"
                enableVibration(false)
                enableLights(true)
                setSound(null, null)
            }

            manager.createNotificationChannel(serviceChannel)
            manager.createNotificationChannel(reminderChannel)
        }
    }

    fun buildServiceNotification(
        context: Context,
        intervalMinutes: Int,
        nextTriggerMillis: Long?
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val recordNowPi = PendingIntent.getService(
            context,
            20,
            Intent(context, LocationReminderService::class.java).apply {
                action = LocationReminderService.ACTION_RECORD_NOW
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopPi = PendingIntent.getService(
            context,
            21,
            Intent(context, LocationReminderService::class.java).apply {
                action = LocationReminderService.ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nextText = if (nextTriggerMillis != null && nextTriggerMillis > 0L) {
            val formatted = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(nextTriggerMillis))
            "每 $intervalMinutes 分钟 · 下次 $formatted"
        } else {
            "每 $intervalMinutes 分钟运行中"
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_SERVICE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("归寂 · 定时轨迹守护中")
            .setContentText(nextText)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "立即记录", recordNowPi)
            .addAction(0, "停止守护", stopPi)

        if (nextTriggerMillis != null && nextTriggerMillis > System.currentTimeMillis()) {
            builder
                .setWhen(nextTriggerMillis)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        }

        return builder.build()
    }

    fun showReminderNotification(
        context: Context,
        timeText: String,
        locationSummary: String
    ) {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            1,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val manager = context.getSystemService(NotificationManager::class.java)
        val canFullScreen = if (Build.VERSION.SDK_INT >= 34) manager.canUseFullScreenIntent() else true

        val builder = NotificationCompat.Builder(context, CHANNEL_REMINDER)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("归寂提醒 · 已记录位置 ($timeText)")
            .setContentText(locationSummary)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_HIGH)

        if (canFullScreen) {
            builder.setFullScreenIntent(pendingIntent, true)
        }

        manager.cancel(REMINDER_NOTIFICATION_ID)
        manager.notify(REMINDER_NOTIFICATION_ID, builder.build())

        val chImp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.getNotificationChannel(CHANNEL_REMINDER)?.importance ?: -1
        } else {
            NotificationManager.IMPORTANCE_HIGH
        }
        PreferencesManager(context).log(
            "发出提醒通知：总开关=${manager.areNotificationsEnabled()} 渠道级别=$chImp 全屏=$canFullScreen"
        )
    }
}
