package com.example.intervaltracker.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class MapSource(val label: String, val usesGcj02: Boolean) {
    AMAP("高德中文地图", true),
    AMAP_SAT("高德卫星图", true),
    ESRI("Esri 全球街道", false)
}

class PreferencesManager(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("tracker_prefs", Context.MODE_PRIVATE)

    private val _intervalMinutes = MutableStateFlow(getSavedIntervalMinutes())
    val intervalMinutes: StateFlow<Int> = _intervalMinutes.asStateFlow()

    private val _isTracking = MutableStateFlow(isServiceRunning())
    val isTracking: StateFlow<Boolean> = _isTracking.asStateFlow()

    private val _mapSource = MutableStateFlow(getSavedMapSource())
    val mapSource: StateFlow<MapSource> = _mapSource.asStateFlow()

    fun getSavedIntervalMinutes(): Int = prefs.getInt(KEY_INTERVAL_MINUTES, 15).coerceAtLeast(1)

    fun setIntervalMinutes(minutes: Int) {
        val safeMinutes = minutes.coerceIn(1, 1440)
        prefs.edit().putInt(KEY_INTERVAL_MINUTES, safeMinutes).commit()
        _intervalMinutes.value = safeMinutes
    }

    fun isServiceRunning(): Boolean = prefs.getBoolean(KEY_IS_TRACKING, false)

    fun setServiceRunning(running: Boolean) {
        prefs.edit().putBoolean(KEY_IS_TRACKING, running).commit()
        _isTracking.value = running
    }

    fun getNextTriggerMillis(): Long = prefs.getLong(KEY_NEXT_TRIGGER_MILLIS, 0L)

    fun setNextTriggerMillis(millis: Long) {
        prefs.edit().putLong(KEY_NEXT_TRIGGER_MILLIS, millis).commit()
    }

    fun getSavedMapSource(): MapSource {
        val name = prefs.getString(KEY_MAP_SOURCE, MapSource.AMAP.name)
        return MapSource.entries.firstOrNull { it.name == name } ?: MapSource.AMAP
    }

    fun setMapSource(source: MapSource) {
        prefs.edit().putString(KEY_MAP_SOURCE, source.name).commit()
        _mapSource.value = source
    }

    @Synchronized
    fun log(message: String) {
        val ts = SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val entry = "[$ts] $message"
        val current = prefs.getString(KEY_LOGS, "").orEmpty()
        val lines = if (current.isBlank()) mutableListOf() else current.split("\n").toMutableList()
        lines.add(entry)
        val trimmed = if (lines.size > MAX_LOG_LINES) lines.takeLast(MAX_LOG_LINES) else lines
        prefs.edit().putString(KEY_LOGS, trimmed.joinToString("\n")).commit()
    }

    fun getLogs(): String = prefs.getString(KEY_LOGS, "").orEmpty()

    fun clearLogs() {
        prefs.edit().remove(KEY_LOGS).commit()
    }

    companion object {
        private const val KEY_INTERVAL_MINUTES = "interval_minutes"
        private const val KEY_IS_TRACKING = "is_tracking"
        private const val KEY_NEXT_TRIGGER_MILLIS = "next_trigger_millis"
        private const val KEY_MAP_SOURCE = "map_source"
        private const val KEY_LOGS = "diagnostic_logs"
        private const val MAX_LOG_LINES = 120
    }
}
