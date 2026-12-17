package com.example.intervaltracker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val source = when (intent?.action) {
            AlarmScheduler.ACTION_MAIN_ALARM -> "主闹钟"
            AlarmScheduler.ACTION_BACKUP_ALARM -> "备用闹钟(+20s)"
            else -> "闹钟广播"
        }
        val pendingResult = goAsync()
        ReminderEngine.checkOverdue(context.applicationContext, source) {
            pendingResult.finish()
        }
    }
}
