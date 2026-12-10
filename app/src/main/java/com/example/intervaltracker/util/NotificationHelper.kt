package com.example.intervaltracker.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.intervaltracker.ui.MainActivity

object NotificationHelper {
    const val CHANNEL_SERVICE = "tracker_service_channel"
    const val CHANNEL_REMINDER = "tracker_reminder_channel"
    const val SERVICE_NOTIFICATION_ID = 1001
    private const val REMINDER_NOTIFICATION_ID = 2001

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)

            val serviceChannel = NotificationChannel(
                CHANNEL_SERVICE,
                "定时定位服务",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "保持应用在后台按设定的时间间隔提醒并记录位置"
            }

            val reminderChannel = NotificationChannel(
                CHANNEL_REMINDER,
                "定时打卡提醒",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "每次到达设定时间间隔时发送提醒并记录当前位置"
                enableVibration(true)
            }

            manager.createNotificationChannel(serviceChannel)
            manager.createNotificationChannel(reminderChannel)
        }
    }

    fun buildServiceNotification(context: Context, intervalMinutes: Int): Notification {
        val intent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_SERVICE)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("定时轨迹记录运行中")
            .setContentText("每 $intervalMinutes 分钟提醒并记录一次当前位置")
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    fun showReminderNotification(
        context: Context,
        timeText: String,
        locationSummary: String
    ) {
        val intent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDER)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("定时提醒 · 已记录位置 ($timeText)")
            .setContentText(locationSummary)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(REMINDER_NOTIFICATION_ID, notification)
    }
}
