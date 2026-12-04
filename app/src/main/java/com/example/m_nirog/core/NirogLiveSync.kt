package com.example.m_nirog.core

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

object NirogLiveSync {
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events = _events.asSharedFlow()

    fun notifyChanged(category: String = "GENERAL") {
        _events.tryEmit(category)
    }
}
