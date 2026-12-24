package com.applock.pixel.ui.lock

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.applock.pixel.data.WhatChangedSettings
import com.applock.pixel.domain.WhatChangedAnswerResult
import com.applock.pixel.domain.WhatChangedEngine
import com.applock.pixel.domain.WhatChangedGameState
import com.applock.pixel.domain.WhatChangedPhase
import com.applock.pixel.domain.WhatChangedTask
import com.applock.pixel.domain.WhatChangedTaskType
import com.applock.pixel.ui.lock.components.ChallengeScreenScaffold
import com.applock.pixel.ui.lock.components.StarsProgressRow
import com.applock.pixel.ui.lock.components.jsonSaver
import kotlinx.coroutines.delay

data class WhatChangedTaskEvent(
    val taskType: WhatChangedTaskType,
    val difficultyParamsJson: String,
    val isCorrect: Boolean,
    val firstTry: Boolean,
    val isGuess: Boolean,
    val firstTapMs: Long?,
    val responseMs: Long?,
    val confusionExpected: String?,
    val confusionSelected: String?
)

@Composable
fun WhatChangedChallengeScreen(
    appLabel: String,
    settings: WhatChangedSettings,
    initialGameState: WhatChangedGameState? = null,
    onGameStateChanged: ((WhatChangedGameState) -> Unit)? = null,
    onTaskRecorded: ((WhatChangedTaskEvent) -> Unit)? = null,
    onTaskTypeChanged: ((WhatChangedTaskType) -> Unit)? = null,
    onCompleted: () -> Unit
) {
    val safeSettings = remember(settings) { settings.sanitized() }

    var gameState by rememberSaveable(
        safeSettings.itemCount,
        safeSettings.memorizeSeconds,
        safeSettings.requiredStars,
        safeSettings.enabledTypes,
        stateSaver = jsonSaver<WhatChangedGameState>()
    ) {
        mutableStateOf(
            initialGameState?.takeIf {
                WhatChangedEngine.matchesSettings(it, safeSettings) && !it.isCompleted
            } ?: WhatChangedEngine.createNewGame(safeSettings)
        )
    }

    var memorizeResetCounter by remember { mutableIntStateOf(0) }
    var memorizeProgress by remember { mutableFloatStateOf(1f) }
    var answerPhaseEnteredAtMs by rememberSaveable { mutableLongStateOf(0L) }
    var firstTapMs by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingTransitionHandled by rememberSaveable { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (gameState.phase == WhatChangedPhase.MEMORIZE) {
                    memorizeResetCounter += 1
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(gameState) {
        onGameStateChanged?.invoke(gameState)
        onTaskTypeChanged?.invoke(gameState.currentTask.type)
    }

    // Memorize phase timer — restarts cleanly on rotation or resume.
    LaunchedEffect(gameState.phase, gameState.currentTask, memorizeResetCounter) {
        if (gameState.phase == WhatChangedPhase.MEMORIZE) {
            val totalMs = gameState.memorizeSeconds * 1000L
            val stepMs = 50L
            var elapsed = 0L
            memorizeProgress = 1f
            while (elapsed < totalMs) {
                delay(stepMs)
                elapsed += stepMs
                memorizeProgress = (1f - elapsed.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
            }
            gameState = WhatChangedEngine.advanceToCurtain(gameState)
        }
    }

    // Curtain phase timer (1.5s) — change happens behind the curtain.
    LaunchedEffect(gameState.phase, gameState.currentTask) {
        if (gameState.phase == WhatChangedPhase.CURTAIN) {
            delay(safeSettings.curtainDurationMs)
            answerPhaseEnteredAtMs = System.currentTimeMillis()
            firstTapMs = null
            pendingTransitionHandled = false
            gameState = WhatChangedEngine.advanceToAnswer(gameState)
        }
    }

    // Ensure answerPhaseEnteredAtMs is initialized if restored directly into ANSWER.
    LaunchedEffect(gameState.phase) {
        if (gameState.phase == WhatChangedPhase.ANSWER && answerPhaseEnteredAtMs == 0L) {
            answerPhaseEnteredAtMs = System.currentTimeMillis()
        }
    }

    fun emitTaskResult(result: WhatChangedAnswerResult) {
        if (!result.answered) return
        val now = System.currentTimeMillis()
        val start = answerPhaseEnteredAtMs.takeIf { it > 0L } ?: now
        val responseMs = (now - start).coerceAtLeast(0L)
        val recordedFirstTap = firstTapMs ?: responseMs
        val isGuess = responseMs < safeSettings.guessThresholdMs

        onTaskRecorded?.invoke(
            WhatChangedTaskEvent(
                taskType = gameState.currentTask.type,
                difficultyParamsJson = WhatChangedEngine.difficultyParamsJson(gameState),
                isCorrect = result.isCorrect,
                firstTry = result.isCorrect,
                isGuess = isGuess,
                firstTapMs = recordedFirstTap,
                responseMs = responseMs,
                confusionExpected = result.expected,
                confusionSelected = result.selected
            )
        )
    }

    fun markFirstTap() {
        if (firstTapMs == null && answerPhaseEnteredAtMs > 0L) {
            firstTapMs = (System.currentTimeMillis() - answerPhaseEnteredAtMs).coerceAtLeast(0L)
        }
    }

    fun proceedToNextOrComplete() {
        if (pendingTransitionHandled) return
        pendingTransitionHandled = true
        if (gameState.isCompleted) {
            onCompleted()
        } else {
            answerPhaseEnteredAtMs = 0L
            firstTapMs = null
            pendingTransitionHandled = false
            gameState = WhatChangedEngine.nextTask(gameState, settings = safeSettings)
        }
    }

    // Auto-advance after CORRECT feedback
    LaunchedEffect(gameState.phase, gameState.currentTask) {
        if (gameState.phase == WhatChangedPhase.CORRECT) {
            delay(safeSettings.correctDisplayMs)
            proceedToNextOrComplete()
        }
    }

    // Auto-advance after WRONG feedback
    LaunchedEffect(gameState.phase, gameState.currentTask) {
        if (gameState.phase == WhatChangedPhase.WRONG) {
            delay(safeSettings.wrongDisplayMs)
            proceedToNextOrComplete()
        }
    }

    ChallengeScreenScaffold(
        header = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StarsProgressRow(
                    totalStars = gameState.requiredStars,
                    earnedStars = gameState.earnedStars,
                    starSize = if (gameState.requiredStars > 7) 30.dp else 38.dp,
                    horizontalSpacing = if (gameState.requiredStars > 7) 4.dp else 8.dp
                )
                Text(
                    text = appLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        when (gameState.phase) {
            WhatChangedPhase.MEMORIZE -> {
                Text(
                    text = "👀 Запомни!",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { memorizeProgress },
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(8.dp)
                )
                Spacer(modifier = Modifier.height(24.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    EmojiBoard(
                        items = gameState.currentTask.originalItems,
                        selectedIndices = emptySet(),
                        highlightedIndices = emptySet(),
                        highlightColor = Color.Transparent,
                        enabled = false,
                        onItemClick = {}
                    )
                }
            }

            WhatChangedPhase.CURTAIN -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = true,
                        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut()
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                                .testTag("what_changed_curtain"),
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            tonalElevation = 6.dp
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "🎭",
                                    fontSize = 64.sp
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Что-то меняется…",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }

            WhatChangedPhase.ANSWER -> {
                val (typeEmoji, typeTitle) = taskTypeHeader(gameState.currentTask.type)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "$typeEmoji $typeTitle",
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    EmojiBoard(
                        items = gameState.currentTask.changedItems,
                        selectedIndices = gameState.selectedIndices,
                        highlightedIndices = emptySet(),
                        highlightColor = Color.Transparent,
                        enabled = gameState.currentTask.type != WhatChangedTaskType.MISSING,
                        onItemClick = { index ->
                            markFirstTap()
                            val result = when (gameState.currentTask.type) {
                                WhatChangedTaskType.SWAPPED ->
                                    WhatChangedEngine.toggleSwappedIndex(gameState, index)

                                WhatChangedTaskType.REPLACED ->
                                    WhatChangedEngine.selectReplacedIndex(gameState, index)

                                WhatChangedTaskType.MISSING ->
                                    WhatChangedAnswerResult(gameState, answered = false)
                            }
                            gameState = result.state
                            if (result.answered) {
                                emitTaskResult(result)
                            }
                        }
                    )
                }

                if (gameState.currentTask.type == WhatChangedTaskType.MISSING) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Выбери пропавший предмет:",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 460.dp)
                            .padding(bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        gameState.currentTask.missingOptions.forEach { optionEmoji ->
                            Card(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clickable {
                                        markFirstTap()
                                        val result = WhatChangedEngine.selectMissingOption(
                                            gameState,
                                            optionEmoji
                                        )
                                        gameState = result.state
                                        emitTaskResult(result)
                                    },
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                border = BorderStroke(
                                    2.dp,
                                    MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = optionEmoji,
                                        fontSize = 48.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            WhatChangedPhase.CORRECT -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "🎉",
                            fontSize = 80.sp
                        )
                        Text(
                            text = "Верно! +1 ⭐",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF2E7D32),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            WhatChangedPhase.WRONG -> {
                val diffIndices = changedIndicesForTask(gameState.currentTask)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Почти! Вот что изменилось:",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Было:",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    ComparisonRow(
                        items = gameState.currentTask.originalItems,
                        highlightedIndices = diffIndices,
                        highlightColor = Color(0xFFFFF3E0),
                        borderColor = Color(0xFFFB8C00)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Стало:",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    ComparisonRow(
                        items = gameState.currentTask.changedItems,
                        highlightedIndices = diffIndices,
                        highlightColor = Color(0xFFFFEBEE),
                        borderColor = Color(0xFFE53935)
                    )

                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = { proceedToNextOrComplete() },
                        modifier = Modifier.widthIn(min = 180.dp)
                    ) {
                        Text("Дальше")
                    }
                }
            }
        }
    }
}

@Composable
private fun EmojiBoard(
    items: List<String>,
    selectedIndices: Set<Int>,
    highlightedIndices: Set<Int>,
    highlightColor: Color,
    enabled: Boolean,
    onItemClick: (Int) -> Unit
) {
    val columns = when {
        items.size <= 3 -> items.size.coerceAtLeast(1)
        items.size == 4 -> 2
        else -> 3
    }
    val rows = items.chunked(columns)
    val emojiSize: TextUnit = if (items.size <= 4) 58.sp else 48.sp
    val cardMaxSize: Dp = if (items.size <= 4) 132.dp else 110.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 460.dp)
            .testTag("what_changed_board"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        var globalIndex = 0
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                rowItems.forEach { emoji ->
                    val index = globalIndex++
                    val isSelected = index in selectedIndices
                    val isHighlighted = index in highlightedIndices
                    val containerColor = when {
                        isSelected -> MaterialTheme.colorScheme.primaryContainer
                        isHighlighted -> highlightColor
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                    val border = when {
                        isSelected -> BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
                        isHighlighted -> BorderStroke(3.dp, Color(0xFFFB8C00))
                        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    }

                    Card(
                        modifier = Modifier
                            .weight(1f, fill = rowItems.size == columns)
                            .widthIn(max = cardMaxSize)
                            .aspectRatio(1f)
                            .then(
                                if (enabled) {
                                    Modifier.clickable { onItemClick(index) }
                                } else {
                                    Modifier
                                }
                            )
                            .testTag("what_changed_item_$index"),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = containerColor),
                        border = border,
                        elevation = CardDefaults.cardElevation(
                            defaultElevation = if (isSelected) 6.dp else 2.dp
                        )
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = emoji,
                                fontSize = emojiSize,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonRow(
    items: List<String>,
    highlightedIndices: Set<Int>,
    highlightColor: Color,
    borderColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, emoji ->
            val highlighted = index in highlightedIndices
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(64.dp),
                shape = RoundedCornerShape(14.dp),
                color = if (highlighted) highlightColor else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    width = if (highlighted) 2.5.dp else 1.dp,
                    color = if (highlighted) borderColor else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = emoji,
                        fontSize = if (items.size >= 6) 28.sp else 34.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

private fun taskTypeHeader(type: WhatChangedTaskType): Pair<String, String> = when (type) {
    WhatChangedTaskType.MISSING -> "❓" to "Что пропало?"
    WhatChangedTaskType.SWAPPED -> "🔄" to "Что поменялось местами?"
    WhatChangedTaskType.REPLACED -> "✨" to "Что заменили?"
}

private fun changedIndicesForTask(task: WhatChangedTask): Set<Int> = when (task.type) {
    WhatChangedTaskType.MISSING -> listOfNotNull(task.missingIndex).toSet()
    WhatChangedTaskType.SWAPPED -> task.swappedIndices.toSet()
    WhatChangedTaskType.REPLACED -> listOfNotNull(task.replacedIndex).toSet()
}
