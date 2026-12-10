package com.example.intervaltracker.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class MapSource(val label: String, val usesGcj02: Boolean) {
    AMAP("高德中文地图", true),
    AMAP_SAT("高德卫星图", true),
    ESRI("Esri 全球街道", false)
}

class PreferencesManager(context: Context) {
    private val prefs = context.getSharedPreferences("tracker_prefs", Context.MODE_PRIVATE)

    private val _intervalMinutes = MutableStateFlow(getSavedIntervalMinutes())
    val intervalMinutes: StateFlow<Int> = _intervalMinutes.asStateFlow()

    private val _isTracking = MutableStateFlow(isServiceRunning())
    val isTracking: StateFlow<Boolean> = _isTracking.asStateFlow()

    private val _mapSource = MutableStateFlow(getSavedMapSource())
    val mapSource: StateFlow<MapSource> = _mapSource.asStateFlow()

    fun getSavedIntervalMinutes(): Int = prefs.getInt(KEY_INTERVAL_MINUTES, 15).coerceAtLeast(1)

    fun setIntervalMinutes(minutes: Int) {
        val safeMinutes = minutes.coerceIn(1, 1440)
        prefs.edit().putInt(KEY_INTERVAL_MINUTES, safeMinutes).apply()
        _intervalMinutes.value = safeMinutes
    }

    fun isServiceRunning(): Boolean = prefs.getBoolean(KEY_IS_TRACKING, false)

    fun setServiceRunning(running: Boolean) {
        prefs.edit().putBoolean(KEY_IS_TRACKING, running).apply()
        _isTracking.value = running
    }

    fun getSavedMapSource(): MapSource {
        val name = prefs.getString(KEY_MAP_SOURCE, MapSource.AMAP.name)
        return MapSource.entries.firstOrNull { it.name == name } ?: MapSource.AMAP
    }

    fun setMapSource(source: MapSource) {
        prefs.edit().putString(KEY_MAP_SOURCE, source.name).apply()
        _mapSource.value = source
    }

    companion object {
        private const val KEY_INTERVAL_MINUTES = "interval_minutes"
        private const val KEY_IS_TRACKING = "is_tracking"
        private const val KEY_MAP_SOURCE = "map_source"
    }
}
