package com.applock.pixel.ui.lock

import android.content.res.Configuration
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.applock.pixel.data.WhatSoundedSettings
import com.applock.pixel.domain.SoundCatalog
import com.applock.pixel.domain.SoundItem
import com.applock.pixel.domain.WhatSoundedEngine
import com.applock.pixel.domain.WhatSoundedGameState
import com.applock.pixel.domain.WhatSoundedPhase
import com.applock.pixel.ui.audio.GameAudioPlayer
import com.applock.pixel.ui.lock.components.ChallengeScreenScaffold
import com.applock.pixel.ui.lock.components.ReplaySoundButton
import com.applock.pixel.ui.lock.components.SoundMutedIndicator
import com.applock.pixel.ui.lock.components.StarsProgressRow
import com.applock.pixel.ui.lock.components.jsonSaver
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class WhatSoundedTaskEvent(
    val difficultyLevel: Int,
    val difficultyParamsJson: String,
    val isCorrect: Boolean,
    val firstTry: Boolean,
    val isGuess: Boolean,
    val firstTapMs: Long?,
    val responseMs: Long?,
    val replayCount: Int,
    val confusionExpected: String?,
    val confusionSelected: String?
)

@Composable
fun WhatSoundedChallengeScreen(
    settings: WhatSoundedSettings,
    audioPlayer: GameAudioPlayer,
    initialGameState: WhatSoundedGameState? = null,
    onGameStateChanged: ((WhatSoundedGameState) -> Unit)? = null,
    onTaskRecorded: ((WhatSoundedTaskEvent) -> Unit)? = null,
    onHintDismissed: (() -> Unit)? = null,
    onCompleted: () -> Unit
) {
    val safeSettings = remember(settings) { settings.sanitized() }
    val isMediaMuted by audioPlayer.isMediaMuted.collectAsState()

    var gameState by rememberSaveable(
        safeSettings.requiredStars,
        safeSettings.maxLevel,
        safeSettings.useCustomDifficulty,
        safeSettings.customSoundCount,
        safeSettings.customChoiceCount,
        safeSettings.customSameGroup,
        stateSaver = jsonSaver<WhatSoundedGameState>()
    ) {
        mutableStateOf(
            initialGameState?.takeIf {
                WhatSoundedEngine.matchesSettings(it, safeSettings) && !it.isCompleted
            } ?: WhatSoundedEngine.createNewGame(safeSettings)
        )
    }

    val choiceItems = remember(gameState.choiceSoundIds) {
        gameState.choiceSoundIds.mapNotNull { SoundCatalog.byId(it) }
    }

    var listenRestartCounter by remember { mutableIntStateOf(0) }
    var hintDismissedLocally by rememberSaveable { mutableStateOf(safeSettings.hintShown) }
    var choosingEnteredAtMs by rememberSaveable { mutableLongStateOf(0L) }
    var firstTapMs by rememberSaveable { mutableStateOf<Long?>(null) }
    var completionEmitted by rememberSaveable { mutableStateOf(false) }

    // Preload all sounds for the current task
    LaunchedEffect(choiceItems) {
        audioPlayer.preload(choiceItems.map { it.soundResId })
    }

    // Lifecycle: stop audio on ON_STOP, restart listening on ON_RESUME
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, audioPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> audioPlayer.stopAll()
                Lifecycle.Event.ON_RESUME -> {
                    if (gameState.phase == WhatSoundedPhase.LISTENING) {
                        listenRestartCounter += 1
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(gameState) {
        onGameStateChanged?.invoke(gameState)
    }

    // LISTENING phase: 1s initial delay, then play target sound(s) sequentially with 0.7s gap
    LaunchedEffect(
        gameState.phase,
        gameState.targetSoundIds,
        gameState.replayCount,
        listenRestartCounter
    ) {
        if (gameState.phase != WhatSoundedPhase.LISTENING) return@LaunchedEffect

        delay(safeSettings.initialListenDelayMs)

        val targetResIds = gameState.targetSoundIds.mapNotNull { SoundCatalog.byId(it)?.soundResId }
        if (targetResIds.isNotEmpty()) {
            audioPlayer.playSequenceAndWait(
                resIds = targetResIds,
                gapMs = safeSettings.soundGapMs
            )
        }

        if (choosingEnteredAtMs == 0L) {
            choosingEnteredAtMs = System.currentTimeMillis()
        }
        gameState = WhatSoundedEngine.onListeningFinished(gameState)
    }

    // Ensure choosing timer is initialized if restored directly into CHOOSING
    LaunchedEffect(gameState.phase) {
        if (gameState.phase == WhatSoundedPhase.CHOOSING && choosingEnteredAtMs == 0L) {
            choosingEnteredAtMs = System.currentTimeMillis()
        }
    }

    // CORRECT phase: let tapped card sound be heard briefly, replay correct sound(s), then complete or advance
    LaunchedEffect(gameState.phase, gameState.targetSoundIds, gameState.earnedStars) {
        if (gameState.phase != WhatSoundedPhase.CORRECT) return@LaunchedEffect

        delay(450L)
        val targetResIds = gameState.targetSoundIds.mapNotNull { SoundCatalog.byId(it)?.soundResId }
        if (targetResIds.isNotEmpty()) {
            audioPlayer.playSequenceAndWait(
                resIds = targetResIds,
                gapMs = safeSettings.soundGapMs
            )
        }
        delay(safeSettings.correctDisplayMs)

        if (gameState.isCompleted) {
            if (!completionEmitted) {
                completionEmitted = true
                onCompleted()
            }
        } else {
            choosingEnteredAtMs = 0L
            firstTapMs = null
            gameState = WhatSoundedEngine.onAdvanceToNextTask(
                state = gameState,
                newLevel = safeSettings.currentLevel,
                settings = safeSettings
            )
        }
    }

    // WRONG phase: let tapped card sound be heard briefly, highlight correct picture and play its sound(s), then advance
    LaunchedEffect(gameState.phase, gameState.targetSoundIds) {
        if (gameState.phase != WhatSoundedPhase.WRONG) return@LaunchedEffect

        delay(450L)
        val targetResIds = gameState.targetSoundIds.mapNotNull { SoundCatalog.byId(it)?.soundResId }
        if (targetResIds.isNotEmpty()) {
            audioPlayer.playSequenceAndWait(
                resIds = targetResIds,
                gapMs = safeSettings.soundGapMs
            )
        }
        delay(safeSettings.wrongDisplayMs)

        choosingEnteredAtMs = 0L
        firstTapMs = null
        gameState = WhatSoundedEngine.onAdvanceToNextTask(
            state = gameState,
            newLevel = safeSettings.currentLevel,
            settings = safeSettings
        )
    }

    fun emitTaskRecord(
        isCorrect: Boolean,
        expected: String?,
        selected: String?
    ) {
        val now = System.currentTimeMillis()
        val start = choosingEnteredAtMs.takeIf { it > 0L } ?: now
        val responseMs = (now - start).coerceAtLeast(0L)
        val recordedFirstTap = firstTapMs ?: responseMs
        val isGuess = recordedFirstTap < safeSettings.guessThresholdMs

        onTaskRecorded?.invoke(
            WhatSoundedTaskEvent(
                difficultyLevel = gameState.level,
                difficultyParamsJson = WhatSoundedEngine.difficultyParamsJson(gameState),
                isCorrect = isCorrect,
                firstTry = isCorrect,
                isGuess = isGuess,
                firstTapMs = recordedFirstTap,
                responseMs = responseMs,
                replayCount = gameState.replayCount,
                confusionExpected = expected,
                confusionSelected = selected
            )
        )
    }

    fun handleCardTap(item: SoundItem) {
        if (gameState.phase != WhatSoundedPhase.CHOOSING || gameState.isInputLocked) return

        if (!hintDismissedLocally) {
            hintDismissedLocally = true
            onHintDismissed?.invoke()
        }

        val now = System.currentTimeMillis()
        if (firstTapMs == null && choosingEnteredAtMs > 0L) {
            firstTapMs = (now - choosingEnteredAtMs).coerceAtLeast(0L)
        }

        val result = WhatSoundedEngine.onChoiceTapped(gameState, item.id)
        if (result.isIgnored) return

        audioPlayer.play(item.soundResId)
        gameState = result.state

        if (result.taskFinished) {
            emitTaskRecord(
                isCorrect = result.isCorrect == true,
                expected = result.expectedSoundId,
                selected = result.selectedSoundId
            )
        }
    }

    val showHintFinger = gameState.phase == WhatSoundedPhase.CHOOSING &&
        !hintDismissedLocally &&
        !safeSettings.hintShown
    val hintTargetId = gameState.targetSoundIds.firstOrNull()

    ChallengeScreenScaffold(
        header = {
            StarsProgressRow(
                totalStars = gameState.requiredStars,
                earnedStars = gameState.earnedStars,
                starSize = if (gameState.requiredStars > 7) 30.dp else 40.dp,
                horizontalSpacing = if (gameState.requiredStars > 7) 4.dp else 10.dp
            )
        },
        soundMutedBadge = {
            SoundMutedIndicator(isMediaMuted = isMediaMuted)
        }
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        when (gameState.phase) {
            WhatSoundedPhase.LISTENING -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    ListeningEarAnimation()
                }
            }

            WhatSoundedPhase.CHOOSING,
            WhatSoundedPhase.CORRECT,
            WhatSoundedPhase.WRONG -> {
                if (gameState.targetSoundIds.size > 1) {
                    SequenceSlotsRow(
                        totalSlots = gameState.targetSoundIds.size,
                        selectedSoundIds = gameState.selectedSoundIds,
                        phase = gameState.phase,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    val isLandscape =
                        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
                    SoundChoiceBoard(
                        items = choiceItems,
                        isLandscape = isLandscape,
                        phase = gameState.phase,
                        targetSoundIds = gameState.targetSoundIds,
                        selectedSoundIds = gameState.selectedSoundIds,
                        enabled = gameState.phase == WhatSoundedPhase.CHOOSING && !gameState.isInputLocked,
                        hintTargetId = if (showHintFinger) hintTargetId else null,
                        onItemClick = { handleCardTap(it) }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                ReplaySoundButton(
                    onClick = {
                        if (gameState.phase == WhatSoundedPhase.CHOOSING && !gameState.isInputLocked) {
                            audioPlayer.stopAll()
                            gameState = WhatSoundedEngine.onReplayRequested(gameState)
                        }
                    },
                    enabled = gameState.phase == WhatSoundedPhase.CHOOSING && !gameState.isInputLocked,
                    modifier = Modifier
                        .padding(bottom = 12.dp)
                        .testTag("what_sounded_replay")
                )
            }
        }
    }
}

@Composable
private fun ListeningEarAnimation() {
    val infiniteTransition = rememberInfiniteTransition(label = "ear_waves")
    val wave1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave1"
    )
    val wave2 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 1600,
                delayMillis = 533,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave2"
    )
    val wave3 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 1600,
                delayMillis = 1066,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave3"
    )
    val waveColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .size(260.dp)
            .testTag("what_sounded_listening"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minRadius = size.minDimension * 0.24f
            val maxRadius = size.minDimension * 0.49f
            listOf(wave1, wave2, wave3).forEach { progress ->
                val radius = minRadius + (maxRadius - minRadius) * progress
                val alpha = (1f - progress) * 0.55f
                drawCircle(
                    color = waveColor.copy(alpha = alpha),
                    radius = radius,
                    style = Stroke(width = 8.dp.toPx() * (1f - progress * 0.4f))
                )
            }
        }

        Surface(
            modifier = Modifier.size(120.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            tonalElevation = 6.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Hearing,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(64.dp)
                )
            }
        }
    }
}

@Composable
private fun SequenceSlotsRow(
    totalSlots: Int,
    selectedSoundIds: List<String>,
    phase: WhatSoundedPhase,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.testTag("what_sounded_slots"),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(totalSlots) { index ->
            val selectedId = selectedSoundIds.getOrNull(index)
            val item = selectedId?.let { SoundCatalog.byId(it) }
            val borderColor = when {
                phase == WhatSoundedPhase.CORRECT -> Color(0xFF43A047)
                phase == WhatSoundedPhase.WRONG -> MaterialTheme.colorScheme.tertiary
                item != null -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outlineVariant
            }

            Card(
                modifier = Modifier
                    .size(64.dp)
                    .testTag("what_sounded_slot_$index"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (item != null) {
                        MaterialTheme.colorScheme.surfaceVariant
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ),
                border = BorderStroke(
                    width = if (item != null) 2.5.dp else 2.dp,
                    color = borderColor
                )
            ) {
                if (item != null) {
                    Image(
                        painter = painterResource(id = item.imageResId),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SoundChoiceBoard(
    items: List<SoundItem>,
    isLandscape: Boolean,
    phase: WhatSoundedPhase,
    targetSoundIds: List<String>,
    selectedSoundIds: List<String>,
    enabled: Boolean,
    hintTargetId: String?,
    onItemClick: (SoundItem) -> Unit
) {
    val rows: List<List<SoundItem>> = remember(items, isLandscape) {
        when (items.size) {
            2 -> listOf(items)
            4 -> listOf(items.subList(0, 2), items.subList(2, 4))
            6 -> if (isLandscape) {
                listOf(items.subList(0, 3), items.subList(3, 6))
            } else {
                listOf(items.subList(0, 2), items.subList(2, 4), items.subList(4, 6))
            }
            else -> items.chunked(2)
        }
    }

    val maxColumns = rows.maxOfOrNull { it.size } ?: 2
    val spacing = 14.dp

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("what_sounded_board"),
        contentAlignment = Alignment.Center
    ) {
        val rowCount = rows.size.coerceAtLeast(1)
        val availWidth = (maxWidth - spacing * (maxColumns - 1)).coerceAtLeast(64.dp)
        val availHeight = (maxHeight - spacing * (rowCount - 1)).coerceAtLeast(64.dp)
        val tileSize: Dp = minOf(availWidth / maxColumns, availHeight / rowCount, 200.dp)

        Column(
            verticalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            rows.forEach { rowItems ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowItems.forEach { item ->
                        val isTarget = item.id in targetSoundIds
                        val isSelected = item.id in selectedSoundIds
                        val isCorrectHighlight = phase == WhatSoundedPhase.CORRECT && isTarget
                        val isWrongCorrectHighlight = phase == WhatSoundedPhase.WRONG && isTarget

                        Box(contentAlignment = Alignment.BottomEnd) {
                            SoundChoiceCard(
                                item = item,
                                size = tileSize,
                                isSelected = isSelected && phase == WhatSoundedPhase.CHOOSING,
                                isCorrectHighlight = isCorrectHighlight,
                                isWrongCorrectHighlight = isWrongCorrectHighlight,
                                enabled = enabled,
                                onClick = { onItemClick(item) }
                            )

                            if (item.id == hintTargetId) {
                                HintFingerOverlay()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SoundChoiceCard(
    item: SoundItem,
    size: Dp,
    isSelected: Boolean,
    isCorrectHighlight: Boolean,
    isWrongCorrectHighlight: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val targetScale = when {
        isCorrectHighlight -> 1.12f
        isWrongCorrectHighlight -> 1.08f
        isSelected -> 1.04f
        else -> 1f
    }

    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "sound_card_scale_${item.id}"
    )

    val containerColor = when {
        isCorrectHighlight -> Color(0xFFE8F5E9)
        isWrongCorrectHighlight -> Color(0xFFFFF8E1)
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    val border = when {
        isCorrectHighlight -> BorderStroke(4.dp, Color(0xFF43A047))
        isWrongCorrectHighlight -> BorderStroke(4.dp, Color(0xFFFFA000))
        isSelected -> BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
        else -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Card(
        modifier = Modifier
            .size(size)
            .scale(scale)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("what_sounded_card_${item.id}"),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = border,
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (isCorrectHighlight || isWrongCorrectHighlight) 10.dp else 3.dp
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = item.imageResId),
                contentDescription = item.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun HintFingerOverlay() {
    val infiniteTransition = rememberInfiniteTransition(label = "hint_finger")
    val bounce by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hint_bounce"
    )

    Surface(
        modifier = Modifier
            .offset(x = (-8).dp, y = bounce.dp)
            .size(48.dp)
            .testTag("what_sounded_hint_finger"),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        shadowElevation = 6.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.TouchApp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

private suspend fun GameAudioPlayer.playSequenceAndWait(
    resIds: List<Int>,
    gapMs: Long
) {
    if (resIds.isEmpty()) return
    suspendCancellableCoroutine<Unit> { cont ->
        cont.invokeOnCancellation { stopAll() }
        playSequence(
            resIds = resIds,
            gapMs = gapMs,
            onFinished = {
                if (cont.isActive) {
                    cont.resume(Unit)
                }
            }
        )
    }
}
