package com.applock.pixel.ui.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight test double for [GameAudioPlayer] usable in unit and Compose tests.
 */
class FakeGameAudioPlayer(
    initialMuted: Boolean = false
) : GameAudioPlayer {
    private val _isMediaMuted = MutableStateFlow(initialMuted)
    override val isMediaMuted: StateFlow<Boolean> = _isMediaMuted.asStateFlow()

    val preloadedResIds = mutableListOf<Int>()
    val playedResIds = mutableListOf<Int>()
    val playedSequences = mutableListOf<List<Int>>()
    var stopCount: Int = 0
        private set
    var released: Boolean = false
        private set

    fun setMuted(muted: Boolean) {
        _isMediaMuted.value = muted
    }

    override fun preload(resIds: Collection<Int>) {
        preloadedResIds.addAll(resIds)
    }

    override fun play(resId: Int) {
        playedResIds.add(resId)
    }

    override fun playSequence(
        resIds: List<Int>,
        gapMs: Long,
        onItemStart: (Int) -> Unit,
        onFinished: () -> Unit
    ) {
        playedSequences.add(resIds)
        resIds.forEach(onItemStart)
        onFinished()
    }

    override fun stopAll() {
        stopCount++
    }

    override fun release() {
        stopAll()
        released = true
    }
}
