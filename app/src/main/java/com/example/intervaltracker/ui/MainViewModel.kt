package com.example.intervaltracker.ui

import android.annotation.SuppressLint
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.intervaltracker.data.AppDatabase
import com.example.intervaltracker.data.LocationPointEntity
import com.example.intervaltracker.data.MapSource
import com.example.intervaltracker.data.PreferencesManager
import com.example.intervaltracker.service.AlarmScheduler
import com.example.intervaltracker.service.LocationReminderService
import com.example.intervaltracker.util.LocationFetcher
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.ZoneId

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getInstance(application).locationDao()
    private val prefsManager = PreferencesManager(application)
    private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(application)

    val intervalMinutes: StateFlow<Int> = prefsManager.intervalMinutes
    val isTracking: StateFlow<Boolean> = prefsManager.isTracking
    val mapSource: StateFlow<MapSource> = prefsManager.mapSource

    private val _currentCenter = MutableStateFlow<Pair<Double, Double>?>(null)
    val currentCenter: StateFlow<Pair<Double, Double>?> = _currentCenter.asStateFlow()

    private val _isLocating = MutableStateFlow(false)
    val isLocating: StateFlow<Boolean> = _isLocating.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    val todayPoints: StateFlow<List<LocationPointEntity>> = run {
        val (startMillis, endMillis) = todayRangeMillis()
        dao.observePointsForRange(startMillis, endMillis)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    }

    @SuppressLint("MissingPermission")
    fun refreshCurrentLocation() {
        viewModelScope.launch {
            try {
                val loc = fusedLocationClient.lastLocation.await()
                    ?: fusedLocationClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null).await()
                if (loc != null) {
                    _currentCenter.value = loc.latitude to loc.longitude
                }
            } catch (_: Exception) {
                // Permission not granted yet
            }
        }
    }

    fun updateInterval(minutes: Int) {
        val safeMinutes = minutes.coerceIn(1, 1440)
        prefsManager.setIntervalMinutes(safeMinutes)
        if (isTracking.value) {
            AlarmScheduler.scheduleNext(getApplication(), safeMinutes)
        }
    }

    fun updateMapSource(source: MapSource) {
        prefsManager.setMapSource(source)
    }

    fun startTracking() {
        prefsManager.setServiceRunning(true)
        LocationReminderService.recordOnce(getApplication(), isInitial = true)
        AlarmScheduler.scheduleNext(getApplication(), intervalMinutes.value)
    }

    fun stopTracking() {
        prefsManager.setServiceRunning(false)
        AlarmScheduler.cancel(getApplication())
    }

    fun recordNow() {
        if (_isLocating.value) return
        viewModelScope.launch {
            _isLocating.value = true
            try {
                val loc = LocationFetcher.fetchFreshLocation(getApplication())
                if (loc != null) {
                    _currentCenter.value = loc.latitude to loc.longitude
                    dao.insertPoint(
                        LocationPointEntity(
                            latitude = loc.latitude,
                            longitude = loc.longitude,
                            accuracy = loc.accuracy,
                            timestamp = System.currentTimeMillis(),
                            isManual = true
                        )
                    )
                    _statusMessage.value = "已记录当前位置 (精度 ${loc.accuracy.toInt()}m)"
                } else {
                    _statusMessage.value = "未能获取到定位，请检查手机定位开关"
                }
            } finally {
                _isLocating.value = false
            }
        }
    }

    fun clearTodayPoints() {
        viewModelScope.launch {
            val (startMillis, endMillis) = todayRangeMillis()
            dao.clearPointsForRange(startMillis, endMillis)
        }
    }

    private fun todayRangeMillis(): Pair<Long, Long> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return start to end
    }
}
