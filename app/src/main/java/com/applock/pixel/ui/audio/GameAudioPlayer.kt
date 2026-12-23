package com.applock.pixel.ui.audio

import kotlinx.coroutines.flow.StateFlow

interface GameAudioPlayer {
    val isMediaMuted: StateFlow<Boolean>

    fun preload(resIds: Collection<Int>)

    fun play(resId: Int)

    fun playSequence(
        resIds: List<Int>,
        gapMs: Long = 700L,
        onItemStart: (Int) -> Unit = {},
        onFinished: () -> Unit = {}
    )

    fun stopAll()

    fun release()
}
