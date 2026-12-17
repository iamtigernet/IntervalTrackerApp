package com.example.intervaltracker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val label = when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON" -> "开机恢复"
            Intent.ACTION_MY_PACKAGE_REPLACED -> "应用更新恢复"
            Intent.ACTION_TIME_CHANGED -> "系统改时间"
            Intent.ACTION_TIMEZONE_CHANGED -> "系统改时区"
            else -> "系统广播"
        }
        val pendingResult = goAsync()
        ReminderEngine.restore(context.applicationContext, label) {
            pendingResult.finish()
        }
    }
}
