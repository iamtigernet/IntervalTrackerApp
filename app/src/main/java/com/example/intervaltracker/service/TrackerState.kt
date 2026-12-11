package com.example.intervaltracker.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object TrackerState {
    private val _isServiceAlive = MutableStateFlow(false)
    val isServiceAlive: StateFlow<Boolean> = _isServiceAlive.asStateFlow()

    private val _nextTriggerMillis = MutableStateFlow<Long?>(null)
    val nextTriggerMillis: StateFlow<Long?> = _nextTriggerMillis.asStateFlow()

    fun update(alive: Boolean, nextTriggerMillis: Long?) {
        _isServiceAlive.value = alive
        _nextTriggerMillis.value = nextTriggerMillis
    }
}
