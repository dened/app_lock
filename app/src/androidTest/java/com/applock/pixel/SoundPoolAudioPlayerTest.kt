package com.applock.pixel

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.applock.pixel.ui.audio.SoundPoolAudioPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(AndroidJUnit4::class)
class SoundPoolAudioPlayerTest {

    @Test
    fun playSequence_threeSounds_playsStrictlySequentiallyBeforeOnFinished() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val player = SoundPoolAudioPlayer(context)
        try {
            val resIds = listOf(R.raw.dog_bark, R.raw.door_open, R.raw.bell)
            val gapMs = 250L
            val startedIndices = mutableListOf<Int>()
            val startTimes = mutableListOf<Long>()
            val finished = CountDownLatch(1)
            val finishedAtMs = longArrayOf(0L)

            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                player.playSequence(
                    resIds = resIds,
                    gapMs = gapMs,
                    onItemStart = { index ->
                        startedIndices.add(index)
                        startTimes.add(SystemClock.elapsedRealtime())
                    },
                    onFinished = {
                        finishedAtMs[0] = SystemClock.elapsedRealtime()
                        finished.countDown()
                    }
                )
            }

            assertTrue("3-sound sequence did not finish in time", finished.await(15, TimeUnit.SECONDS))
            assertEquals(listOf(0, 1, 2), startedIndices)
            assertEquals(3, startTimes.size)
            assertTrue(
                "Second sound started too early (${startTimes[1] - startTimes[0]}ms)",
                startTimes[1] - startTimes[0] >= gapMs
            )
            assertTrue(
                "Third sound started too early (${startTimes[2] - startTimes[1]}ms)",
                startTimes[2] - startTimes[1] >= gapMs
            )
            assertTrue(
                "onFinished fired immediately when last sound started",
                finishedAtMs[0] - startTimes[2] >= 200L
            )
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                player.release()
            }
        }
    }

    @Test
    fun stopAll_cancelsActiveThreeSoundSequenceWithoutCallingOnFinished() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val player = SoundPoolAudioPlayer(context)
        try {
            val resIds = listOf(R.raw.dog_bark, R.raw.door_open, R.raw.bell)
            val firstStarted = CountDownLatch(1)
            val finishedCalled = AtomicBoolean(false)

            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                player.playSequence(
                    resIds = resIds,
                    gapMs = 300L,
                    onItemStart = { index ->
                        if (index == 0) firstStarted.countDown()
                    },
                    onFinished = {
                        finishedCalled.set(true)
                    }
                )
            }

            assertTrue("First sound did not start", firstStarted.await(3, TimeUnit.SECONDS))
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                player.stopAll()
            }
            Thread.sleep(600L)
            assertFalse("onFinished must not be called after stopAll", finishedCalled.get())
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                player.release()
            }
        }
    }
}
