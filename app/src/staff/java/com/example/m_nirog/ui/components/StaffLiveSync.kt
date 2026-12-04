package com.example.m_nirog.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.m_nirog.core.NirogLiveSync
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun StaffLiveSyncEffect(
    intervalMs: Long = 25_000L,
    onSync: () -> Unit,
) {
    val currentOnSync by rememberUpdatedState(onSync)
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        var skippedInitial = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (skippedInitial) currentOnSync() else skippedInitial = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        launch {
            NirogLiveSync.events.collect {
                currentOnSync()
            }
        }
        launch {
            while (isActive) {
                delay(intervalMs)
                currentOnSync()
            }
        }
    }
}
