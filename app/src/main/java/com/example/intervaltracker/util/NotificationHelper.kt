package com.example.intervaltracker.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.intervaltracker.R
import com.example.intervaltracker.ui.MainActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
                "归寂后台守护",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "保持应用在后台常驻并按设定间隔提醒与记录位置"
            }

            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val reminderChannel = NotificationChannel(
                CHANNEL_REMINDER,
                "定时打卡提醒",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "每次到达设定时间间隔时发出响铃/震动提醒并记录当前位置"
                enableVibration(true)
                enableLights(true)
                setSound(soundUri, audioAttrs)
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
        val intent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nextText = if (nextTriggerMillis != null) {
            val formatted = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(nextTriggerMillis))
            "每 $intervalMinutes 分钟 · 下次提醒 $formatted"
        } else {
            "每 $intervalMinutes 分钟运行中"
        }

        return NotificationCompat.Builder(context, CHANNEL_SERVICE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("归寂 · 定时轨迹守护中")
            .setContentText(nextText)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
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
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("归寂提醒 · 已记录位置 ($timeText)")
            .setContentText(locationSummary)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancel(REMINDER_NOTIFICATION_ID)
        manager.notify(REMINDER_NOTIFICATION_ID, notification)
    }
}
