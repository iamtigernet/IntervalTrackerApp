package com.example.intervaltracker.util

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

data class KeepAliveStatus(
    val hasNotification: Boolean,
    val hasExactAlarm: Boolean,
    val ignoringBattery: Boolean,
    val hasBackgroundLocation: Boolean,
    val hasFullScreenIntent: Boolean,
    val channelHighImportance: Boolean,
    val alarmVolume: Int
) {
    val allCoreReady: Boolean
        get() = hasNotification && hasExactAlarm && ignoringBattery && hasBackgroundLocation && channelHighImportance
}

object KeepAliveHelper {

    fun inspect(context: Context): KeepAliveStatus {
        val nm = context.getSystemService(NotificationManager::class.java)
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        val hasNotification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
                nm.areNotificationsEnabled()
        } else {
            nm.areNotificationsEnabled()
        }

        val hasExactAlarm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }

        val ignoringBattery = pm.isIgnoringBatteryOptimizations(context.packageName)

        val hasBgLoc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val hasFullScreen = if (Build.VERSION.SDK_INT >= 34) {
            nm.canUseFullScreenIntent()
        } else {
            true
        }

        val channelHigh = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = nm.getNotificationChannel(NotificationHelper.CHANNEL_REMINDER)
            ch == null || ch.importance >= NotificationManager.IMPORTANCE_HIGH
        } else {
            true
        }

        val alarmVol = audio.getStreamVolume(AudioManager.STREAM_ALARM)

        return KeepAliveStatus(
            hasNotification = hasNotification,
            hasExactAlarm = hasExactAlarm,
            ignoringBattery = ignoringBattery,
            hasBackgroundLocation = hasBgLoc,
            hasFullScreenIntent = hasFullScreen,
            channelHighImportance = channelHigh,
            alarmVolume = alarmVol
        )
    }

    fun openBatteryOptimization(context: Context) {
        val intent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        )
        startSafe(context, intent)
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}")
            )
            startSafe(context, intent)
        } else {
            openAppDetails(context)
        }
    }

    fun openFullScreenIntentSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= 34) {
            val intent = Intent(
                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                Uri.parse("package:${context.packageName}")
            )
            startSafe(context, intent)
        } else {
            openAppDetails(context)
        }
    }

    fun openReminderChannelSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, NotificationHelper.CHANNEL_REMINDER)
            }
            startSafe(context, intent)
        } else {
            openAppDetails(context)
        }
    }

    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        startSafe(context, intent)
    }

    fun showAlarmVolumePanel(context: Context) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(AudioManager.STREAM_ALARM, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
    }

    fun openOemAutoStart(context: Context) {
        val candidates = listOf(
            // vivo / iQOO
            Intent().setComponent(ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")),
            Intent("permission.intent.action.softPermissionDetail").putExtra("packagename", context.packageName),
            // Xiaomi
            Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
            // Huawei / Honor
            Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")),
            Intent().setComponent(ComponentName("com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity")),
            // OPPO / OnePlus / realme
            Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")),
            Intent().setComponent(ComponentName("com.oplus.safecenter", "com.oplus.safecenter.startupapp.StartupAppListActivity")),
            // Meizu / Samsung
            Intent().setComponent(ComponentName("com.meizu.safe", "com.meizu.safe.permission.SmartBGActivity")),
            Intent().setComponent(ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"))
        )
        for (intent in candidates) {
            if (tryStart(context, intent)) return
        }
        openAppDetails(context)
    }

    fun openVivoHighPower(context: Context) {
        val candidates = listOf(
            Intent().setComponent(ComponentName("com.vivo.abe", "com.vivo.applicationbehaviorengine.ui.ExcessivePowerManagerActivity")),
            Intent("permission.intent.action.softPermissionDetail").putExtra("packagename", context.packageName)
        )
        for (intent in candidates) {
            if (tryStart(context, intent)) return
        }
        openOemAutoStart(context)
    }

    fun openAppDetails(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
        tryStart(context, intent)
    }

    private fun startSafe(context: Context, intent: Intent) {
        if (!tryStart(context, intent)) {
            openAppDetails(context)
        }
    }

    private fun tryStart(context: Context, intent: Intent): Boolean {
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
