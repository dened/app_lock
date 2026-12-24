package com.applock.pixel.ui.lock

import android.content.res.Configuration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.applock.pixel.data.MusicalAnimalsSettings
import com.applock.pixel.domain.AnimalCatalog
import com.applock.pixel.domain.AnimalItem
import com.applock.pixel.domain.MusicalAnimalsEngine
import com.applock.pixel.domain.MusicalAnimalsGameState
import com.applock.pixel.domain.MusicalAnimalsPhase
import com.applock.pixel.ui.audio.GameAudioPlayer
import com.applock.pixel.ui.lock.components.ChallengeScreenScaffold
import com.applock.pixel.ui.lock.components.ReplaySoundButton
import com.applock.pixel.ui.lock.components.SoundMutedIndicator
import com.applock.pixel.ui.lock.components.StarsProgressRow
import com.applock.pixel.ui.lock.components.jsonSaver
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class MusicalAnimalsTaskEvent(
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
fun MusicalAnimalsChallengeScreen(
    settings: MusicalAnimalsSettings,
    audioPlayer: GameAudioPlayer,
    initialGameState: MusicalAnimalsGameState? = null,
    onGameStateChanged: ((MusicalAnimalsGameState) -> Unit)? = null,
    onTaskRecorded: ((MusicalAnimalsTaskEvent) -> Unit)? = null,
    onCompleted: () -> Unit
) {
    val safeSettings = remember(settings) { settings.sanitized() }
    val isMediaMuted by audioPlayer.isMediaMuted.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    var gameState by rememberSaveable(
        safeSettings.sequenceLength,
        safeSettings.animalCount,
        safeSettings.requiredStars,
        safeSettings.highlightOnShow,
        stateSaver = jsonSaver<MusicalAnimalsGameState>()
    ) {
        mutableStateOf(
            initialGameState?.takeIf {
                MusicalAnimalsEngine.matchesSettings(it, safeSettings) && !it.isCompleted
            } ?: MusicalAnimalsEngine.createNewGame(safeSettings)
        )
    }

    val boardAnimals = remember(gameState.boardAnimalIds) {
        gameState.boardAnimalIds.mapNotNull { AnimalCatalog.byId(it) }
    }

    // Track visual bounce / highlight state
    var highlightedAnimalId by remember { mutableStateOf<String?>(null) }
    var tappedAnimalId by remember { mutableStateOf<String?>(null) }
    var tapPulseCounter by remember { mutableIntStateOf(0) }
    var showRestartCounter by remember { mutableIntStateOf(0) }
    var isErrorFlash by remember { mutableStateOf(false) }

    // Metrics for ChallengeTaskRecordEntity
    var inputEnteredAtMs by rememberSaveable { mutableLongStateOf(0L) }
    var firstTapMs by rememberSaveable { mutableStateOf<Long?>(null) }
    var firstErrorExpected by rememberSaveable { mutableStateOf<String?>(null) }
    var firstErrorSelected by rememberSaveable { mutableStateOf<String?>(null) }
    var completionEmitted by rememberSaveable { mutableStateOf(false) }

    // Preload sound assets for the current board
    LaunchedEffect(boardAnimals) {
        audioPlayer.preload(boardAnimals.map { it.soundResId })
    }

    // Stop sounds on ON_STOP, resume showing playback on ON_RESUME if interrupted
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, audioPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    audioPlayer.stopAll()
                    highlightedAnimalId = null
                }

                Lifecycle.Event.ON_RESUME -> {
                    if (gameState.phase == MusicalAnimalsPhase.SHOWING) {
                        showRestartCounter += 1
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

    // SHOWING phase: 1s initial delay, then play sequence with 0.7s gap
    LaunchedEffect(
        gameState.phase,
        gameState.currentSequence,
        gameState.replayCountOnCurrentSequence,
        gameState.errorsOnCurrentSequence,
        showRestartCounter
    ) {
        if (gameState.phase != MusicalAnimalsPhase.SHOWING) return@LaunchedEffect

        highlightedAnimalId = null
        isErrorFlash = false
        delay(safeSettings.initialShowDelayMs)

        val sequenceIds = gameState.currentSequence
        val soundResIds = sequenceIds.mapNotNull { AnimalCatalog.byId(it)?.soundResId }
        if (soundResIds.isEmpty()) {
            inputEnteredAtMs = System.currentTimeMillis()
            gameState = MusicalAnimalsEngine.onShowFinished(gameState)
            return@LaunchedEffect
        }

        audioPlayer.playSequence(
            resIds = soundResIds,
            gapMs = safeSettings.showGapMs,
            onItemStart = { index ->
                val animalId = sequenceIds.getOrNull(index)
                if (gameState.highlightOnShow && animalId != null) {
                    highlightedAnimalId = animalId
                } else {
                    highlightedAnimalId = null
                }
            },
            onFinished = {
                coroutineScope.launch {
                    if (gameState.highlightOnShow) {
                        delay(350L)
                    }
                    highlightedAnimalId = null
                    if (inputEnteredAtMs == 0L) {
                        inputEnteredAtMs = System.currentTimeMillis()
                    }
                    gameState = MusicalAnimalsEngine.onShowFinished(gameState)
                }
            }
        )
    }

    // Clear short tap bounce after a moment
    LaunchedEffect(tapPulseCounter) {
        if (tapPulseCounter > 0) {
            delay(280L)
            tappedAnimalId = null
        }
    }

    // Ensure input timer is initialized if restored directly into INPUT
    LaunchedEffect(gameState.phase) {
        if (gameState.phase == MusicalAnimalsPhase.INPUT && inputEnteredAtMs == 0L) {
            inputEnteredAtMs = System.currentTimeMillis()
        }
    }

    // RETRY_SHOW: brief error visual feedback, then replay same sequence
    LaunchedEffect(gameState.phase, gameState.errorsOnCurrentSequence) {
        if (gameState.phase == MusicalAnimalsPhase.RETRY_SHOW) {
            isErrorFlash = true
            delay(safeSettings.retryShowDelayMs)
            isErrorFlash = false
            gameState = MusicalAnimalsEngine.onRetryShowReady(gameState)
        }
    }

    // CORRECT: joyful feedback, then next sequence
    LaunchedEffect(gameState.phase, gameState.earnedStars) {
        if (gameState.phase == MusicalAnimalsPhase.CORRECT) {
            isErrorFlash = false
            delay(safeSettings.correctDisplayMs)
            inputEnteredAtMs = 0L
            firstTapMs = null
            firstErrorExpected = null
            firstErrorSelected = null
            gameState = MusicalAnimalsEngine.onAdvanceToNextSequence(
                state = gameState,
                maxConsecutiveSame = safeSettings.maxConsecutiveSameAnimal
            )
        }
    }

    // WRONG_NEW: brief error feedback, then new sequence
    LaunchedEffect(gameState.phase, gameState.errorsOnCurrentSequence) {
        if (gameState.phase == MusicalAnimalsPhase.WRONG_NEW) {
            isErrorFlash = true
            delay(safeSettings.wrongNewDisplayMs)
            isErrorFlash = false
            inputEnteredAtMs = 0L
            firstTapMs = null
            firstErrorExpected = null
            firstErrorSelected = null
            gameState = MusicalAnimalsEngine.onAdvanceToNextSequence(
                state = gameState,
                maxConsecutiveSame = safeSettings.maxConsecutiveSameAnimal
            )
        }
    }

    // CELEBRATION: festive animation, then unlock
    LaunchedEffect(gameState.phase) {
        if (gameState.phase == MusicalAnimalsPhase.CELEBRATION && !completionEmitted) {
            completionEmitted = true
            delay(safeSettings.celebrationDisplayMs)
            onCompleted()
        }
    }

    fun emitTaskRecord(isCorrect: Boolean, expected: String?, selected: String?) {
        val now = System.currentTimeMillis()
        val start = inputEnteredAtMs.takeIf { it > 0L } ?: now
        val responseMs = (now - start).coerceAtLeast(0L)
        val recordedFirstTap = firstTapMs ?: responseMs
        val isGuess = recordedFirstTap < safeSettings.guessThresholdMs
        onTaskRecorded?.invoke(
            MusicalAnimalsTaskEvent(
                difficultyLevel = gameState.sequenceLength,
                difficultyParamsJson = MusicalAnimalsEngine.difficultyParamsJson(gameState),
                isCorrect = isCorrect,
                firstTry = isCorrect && gameState.errorsOnCurrentSequence == 0,
                isGuess = isGuess,
                firstTapMs = recordedFirstTap,
                responseMs = responseMs,
                replayCount = gameState.replayCountOnCurrentSequence,
                confusionExpected = firstErrorExpected ?: expected,
                confusionSelected = firstErrorSelected ?: selected
            )
        )
    }

    fun handleAnimalTap(animal: AnimalItem) {
        if (gameState.phase != MusicalAnimalsPhase.INPUT) return

        val now = System.currentTimeMillis()
        if (firstTapMs == null && inputEnteredAtMs > 0L) {
            firstTapMs = (now - inputEnteredAtMs).coerceAtLeast(0L)
        }

        audioPlayer.play(animal.soundResId)
        tappedAnimalId = animal.id
        tapPulseCounter += 1

        val result = MusicalAnimalsEngine.onAnimalTapped(
            state = gameState,
            animalId = animal.id,
            maxErrorsBeforeNewSequence = safeSettings.maxErrorsBeforeNewSequence
        )
        if (result.isIgnored) return

        if (result.mistakeMade && firstErrorExpected == null) {
            firstErrorExpected = result.expectedAnimalId
            firstErrorSelected = result.selectedAnimalId
        }

        gameState = result.state

        if (result.taskFinished) {
            emitTaskRecord(
                isCorrect = result.taskSucceeded,
                expected = result.expectedAnimalId,
                selected = result.selectedAnimalId
            )
        }
    }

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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            when (gameState.phase) {
                MusicalAnimalsPhase.CELEBRATION -> {
                    CelebrationBurst()
                }

                else -> {
                    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
                    AnimalBoard(
                        animals = boardAnimals,
                        isLandscape = isLandscape,
                        highlightedAnimalId = highlightedAnimalId,
                        tappedAnimalId = tappedAnimalId,
                        isErrorFlash = isErrorFlash,
                        isSuccessFlash = gameState.phase == MusicalAnimalsPhase.CORRECT,
                        enabled = gameState.phase == MusicalAnimalsPhase.INPUT,
                        onAnimalClick = { handleAnimalTap(it) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        ReplaySoundButton(
            onClick = {
                if (gameState.phase == MusicalAnimalsPhase.INPUT) {
                    gameState = MusicalAnimalsEngine.onReplayRequested(gameState)
                }
            },
            enabled = gameState.phase == MusicalAnimalsPhase.INPUT,
            modifier = Modifier
                .padding(bottom = 12.dp)
                .testTag("musical_animals_replay")
        )
    }
}

@Composable
private fun AnimalBoard(
    animals: List<AnimalItem>,
    isLandscape: Boolean,
    highlightedAnimalId: String?,
    tappedAnimalId: String?,
    isErrorFlash: Boolean,
    isSuccessFlash: Boolean,
    enabled: Boolean,
    onAnimalClick: (AnimalItem) -> Unit
) {
    // Layouts strictly per TZ:
    // 3: 2 on top, 1 centered on bottom
    // 4: 2x2 grid
    // 5: 2 + 1 + 2
    // 6: 2x3 grid (in landscape: 3x2)
    val rows: List<List<AnimalItem>> = remember(animals, isLandscape) {
        when (animals.size) {
            3 -> listOf(animals.subList(0, 2), animals.subList(2, 3))
            4 -> listOf(animals.subList(0, 2), animals.subList(2, 4))
            5 -> listOf(animals.subList(0, 2), animals.subList(2, 3), animals.subList(3, 5))
            6 -> if (isLandscape) {
                listOf(animals.subList(0, 3), animals.subList(3, 6))
            } else {
                listOf(animals.subList(0, 2), animals.subList(2, 4), animals.subList(4, 6))
            }
            else -> animals.chunked(2)
        }
    }

    val maxColumns = rows.maxOfOrNull { it.size } ?: 2
    val spacing = 14.dp

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("musical_animals_board"),
        contentAlignment = Alignment.Center
    ) {
        val rowCount = rows.size.coerceAtLeast(1)
        val availWidth = (maxWidth - spacing * (maxColumns - 1)).coerceAtLeast(64.dp)
        val availHeight = (maxHeight - spacing * (rowCount - 1)).coerceAtLeast(64.dp)
        val tileSize: Dp = minOf(availWidth / maxColumns, availHeight / rowCount, 190.dp)

        Column(
            verticalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            rows.forEach { rowAnimals ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowAnimals.forEach { animal ->
                        val isHighlighted = animal.id == highlightedAnimalId
                        val isTapped = animal.id == tappedAnimalId
                        AnimalButtonCard(
                            animal = animal,
                            size = tileSize,
                            isHighlighted = isHighlighted,
                            isTapped = isTapped,
                            isErrorFlash = isErrorFlash,
                            isSuccessFlash = isSuccessFlash,
                            enabled = enabled,
                            onClick = { onAnimalClick(animal) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimalButtonCard(
    animal: AnimalItem,
    size: Dp,
    isHighlighted: Boolean,
    isTapped: Boolean,
    isErrorFlash: Boolean,
    isSuccessFlash: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val targetScale = when {
        isHighlighted -> 1.14f
        isTapped -> 1.09f
        isSuccessFlash -> 1.05f
        else -> 1f
    }

    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "animal_scale_${animal.id}"
    )

    val containerColor = when {
        isErrorFlash -> MaterialTheme.colorScheme.errorContainer
        isSuccessFlash -> Color(0xFFE8F5E9)
        isHighlighted -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    val border = when {
        isErrorFlash -> BorderStroke(3.dp, MaterialTheme.colorScheme.error)
        isSuccessFlash -> BorderStroke(3.dp, Color(0xFF43A047))
        isHighlighted -> BorderStroke(4.dp, MaterialTheme.colorScheme.primary)
        isTapped -> BorderStroke(3.dp, MaterialTheme.colorScheme.secondary)
        else -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Card(
        modifier = Modifier
            .size(size)
            .scale(scale)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("musical_animal_btn_${animal.id}"),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = border,
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (isHighlighted || isTapped) 10.dp else 3.dp
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = animal.imageResId),
                contentDescription = animal.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun CelebrationBurst() {
    val infiniteTransition = rememberInfiniteTransition(label = "celebration_transition")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "celebration_pulse"
    )
    val popScale = remember { Animatable(0.4f) }
    LaunchedEffect(Unit) {
        popScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
    }

    Column(
        modifier = Modifier
            .scale(popScale.value * pulse)
            .testTag("musical_animals_celebration"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "🎉⭐🎉",
            fontSize = 68.sp
        )
        Text(
            text = "🐾",
            fontSize = 52.sp
        )
    }
}
