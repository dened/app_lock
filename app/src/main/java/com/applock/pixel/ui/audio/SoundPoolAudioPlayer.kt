package com.applock.pixel.ui.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class SoundPoolAudioPlayer(
    context: Context,
    maxStreams: Int = 4
) : GameAudioPlayer {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val soundPool = SoundPool.Builder()
        .setMaxStreams(maxStreams)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sequenceJob: Job? = null

    private val resToSoundId = ConcurrentHashMap<Int, Int>()
    private val loadedSoundIds = ConcurrentHashMap.newKeySet<Int>()

    private val _isMediaMuted = MutableStateFlow(checkMediaMuted())
    override val isMediaMuted: StateFlow<Boolean> = _isMediaMuted.asStateFlow()

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                loadedSoundIds.add(sampleId)
            }
        }
    }

    fun refreshMutedState() {
        _isMediaMuted.value = checkMediaMuted()
    }

    override fun preload(resIds: Collection<Int>) {
        refreshMutedState()
        resIds.distinct().forEach { resId ->
            if (resId == 0) return@forEach
            if (!resToSoundId.containsKey(resId)) {
                val soundId = soundPool.load(appContext, resId, 1)
                if (soundId != 0) {
                    resToSoundId[resId] = soundId
                }
            }
        }
    }

    override fun play(resId: Int) {
        refreshMutedState()
        if (resId == 0) return
        val soundId = resToSoundId[resId] ?: run {
            val loaded = soundPool.load(appContext, resId, 1)
            if (loaded != 0) {
                resToSoundId[resId] = loaded
            }
            loaded
        }
        if (soundId != 0 && soundId in loadedSoundIds) {
            soundPool.play(soundId, 1f, 1f, 1, 0, 1f)
        }
    }

    override fun playSequence(
        resIds: List<Int>,
        gapMs: Long,
        onItemStart: (Int) -> Unit,
        onFinished: () -> Unit
    ) {
        stopAll()
        refreshMutedState()
        if (resIds.isEmpty()) {
            onFinished()
            return
        }
        preload(resIds)
        sequenceJob = scope.launch {
            resIds.forEachIndexed { index, resId ->
                onItemStart(index)
                play(resId)
                if (index < resIds.lastIndex && gapMs > 0L) {
                    delay(gapMs)
                }
            }
            onFinished()
        }
    }

    override fun stopAll() {
        sequenceJob?.cancel()
        sequenceJob = null
        soundPool.autoPause()
    }

    override fun release() {
        stopAll()
        scope.cancel()
        resToSoundId.clear()
        loadedSoundIds.clear()
        soundPool.release()
    }

    private fun checkMediaMuted(): Boolean {
        val manager = audioManager ?: return false
        return manager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
    }
}
