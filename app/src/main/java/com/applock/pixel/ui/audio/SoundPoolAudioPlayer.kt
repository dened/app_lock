package com.applock.pixel.ui.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import androidx.core.content.ContextCompat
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
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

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
    private var activeMediaPlayer: MediaPlayer? = null

    private val resToSoundId = ConcurrentHashMap<Int, Int>()
    private val loadedSoundIds = ConcurrentHashMap.newKeySet<Int>()
    private val pendingPlaySoundIds = ConcurrentHashMap.newKeySet<Int>()

    private val _isMediaMuted = MutableStateFlow(checkMediaMuted())
    override val isMediaMuted: StateFlow<Boolean> = _isMediaMuted.asStateFlow()

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshMutedState()
        }
    }
    private var receiverRegistered = false

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                loadedSoundIds.add(sampleId)
                if (pendingPlaySoundIds.remove(sampleId)) {
                    soundPool.play(sampleId, 1f, 1f, 1, 0, 1f)
                }
            } else {
                pendingPlaySoundIds.remove(sampleId)
            }
        }
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                volumeReceiver,
                IntentFilter("android.media.VOLUME_CHANGED_ACTION"),
                ContextCompat.RECEIVER_EXPORTED
            )
            receiverRegistered = true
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
        if (soundId == 0) return
        if (soundId in loadedSoundIds) {
            soundPool.play(soundId, 1f, 1f, 1, 0, 1f)
        } else {
            pendingPlaySoundIds.add(soundId)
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
                playSingleAndAwait(resId)
                if (index < resIds.lastIndex && gapMs > 0L) {
                    delay(gapMs)
                }
            }
            onFinished()
        }
    }

    private suspend fun playSingleAndAwait(resId: Int) {
        if (resId == 0) return
        suspendCancellableCoroutine<Unit> { cont ->
            val player = MediaPlayer()
            activeMediaPlayer = player
            val finished = AtomicBoolean(false)
            var timeoutJob: Job? = null

            fun cleanupAndResume() {
                if (!finished.compareAndSet(false, true)) return
                timeoutJob?.cancel()
                if (activeMediaPlayer === player) {
                    activeMediaPlayer = null
                }
                runCatching {
                    if (player.isPlaying) player.stop()
                }
                runCatching { player.release() }
                if (cont.isActive) {
                    cont.resume(Unit)
                }
            }

            cont.invokeOnCancellation {
                if (finished.compareAndSet(false, true)) {
                    timeoutJob?.cancel()
                    if (activeMediaPlayer === player) {
                        activeMediaPlayer = null
                    }
                    runCatching {
                        if (player.isPlaying) player.stop()
                    }
                    runCatching { player.release() }
                }
            }

            runCatching {
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                val afd = appContext.resources.openRawResourceFd(resId)
                if (afd == null) {
                    cleanupAndResume()
                    return@suspendCancellableCoroutine
                }
                afd.use {
                    player.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                }
                player.setOnCompletionListener { cleanupAndResume() }
                player.setOnErrorListener { _, _, _ ->
                    cleanupAndResume()
                    true
                }
                player.setOnPreparedListener { mp ->
                    if (finished.get() || !cont.isActive) {
                        cleanupAndResume()
                        return@setOnPreparedListener
                    }
                    val durationMs = mp.duration.takeIf { it > 0 }?.toLong() ?: 5_000L
                    timeoutJob = scope.launch {
                        delay(durationMs + 1_500L)
                        cleanupAndResume()
                    }
                    runCatching { mp.start() }.onFailure { cleanupAndResume() }
                }
                player.prepareAsync()
            }.onFailure {
                cleanupAndResume()
            }
        }
    }

    override fun stopAll() {
        sequenceJob?.cancel()
        sequenceJob = null
        activeMediaPlayer?.let { player ->
            activeMediaPlayer = null
            runCatching {
                if (player.isPlaying) player.stop()
            }
            runCatching { player.release() }
        }
        pendingPlaySoundIds.clear()
        soundPool.autoPause()
    }

    override fun release() {
        stopAll()
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(volumeReceiver) }
            receiverRegistered = false
        }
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
