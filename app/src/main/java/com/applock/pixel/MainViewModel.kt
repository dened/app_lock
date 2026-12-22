package com.applock.pixel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

/**
 * Keeps the in-memory parent authorization across configuration changes (rotation or
 * window resizing) without persisting it. A real trip away from the foreground calls
 * [onAppLeftForeground] and locks the settings again.
 */
class MainViewModel : ViewModel() {

    var parentUnlocked by mutableStateOf(false)
        private set

    fun onUnlocked() {
        parentUnlocked = true
    }

    fun onAppLeftForeground() {
        parentUnlocked = false
    }
}
