package com.applock.pixel.ui.lock

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import com.applock.pixel.data.AppLockRepository
import com.applock.pixel.data.MathChallengeSettings
import com.applock.pixel.data.MathSessionProblemRecord
import com.applock.pixel.domain.MathProblem
import com.applock.pixel.domain.MathProblemGenerator
import com.applock.pixel.domain.MathProblemType
import com.applock.pixel.ui.adaptive.adaptiveWindowLayout
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class MathFeedback {
    NONE,
    WRONG,
    SUCCESS_WITH_STAR,
    SUCCESS_WITHOUT_STAR
}

private val MathProblemSaver = listSaver<MathProblem, Any>(
    save = { problem ->
        listOf(
            problem.expressionText,
            problem.correctAnswer,
            problem.type.name,
            problem.factKey
        )
    },
    restore = { values ->
        runCatching {
            MathProblem(
                expressionText = values[0] as String,
                correctAnswer = values[1] as Int,
                type = MathProblemType.valueOf(values[2] as String),
                factKey = values[3] as String
            )
        }.getOrNull()
    }
)

private val MathSessionProblemsSaver = Saver<List<MathSessionProblemRecord>, String>(
    save = { problems -> Json.encodeToString(problems) },
    restore = { encoded ->
        runCatching {
            Json.decodeFromString<List<MathSessionProblemRecord>>(encoded)
        }.getOrDefault(emptyList())
    }
)

@Composable
fun MathChallengeScreen(
    appLabel: String,
    mathSettings: MathChallengeSettings,
    repository: AppLockRepository,
    initialProblem: MathProblem? = null,
    initialSolvedCount: Int = 0,
    initialSessionSolvedCount: Int = 0,
    initialSessionErrorsCount: Int = 0,
    initialSessionProblems: List<MathSessionProblemRecord> = emptyList(),
    onProblemChanged: ((MathProblem, Int) -> Unit)? = null,
    onSessionProgressChanged: ((solvedCount: Int, errorsCount: Int) -> Unit)? = null,
    onSessionProblemsChanged: ((List<MathSessionProblemRecord>) -> Unit)? = null,
    onSessionStats: ((solvedCount: Int, errorsCount: Int, problems: List<MathSessionProblemRecord>) -> Unit)? = null,
    onCompleted: () -> Unit
) {
    val safeSettings = mathSettings.sanitized()
    val safeRequired = safeSettings.requiredCount
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val mathProgress by repository.mathProgressFlow.collectAsState(
        initial = emptyMap()
    )

    var solvedCount by rememberSaveable(safeSettings) {
        mutableIntStateOf(initialSolvedCount.coerceIn(0, (safeRequired - 1).coerceAtLeast(0)))
    }

    var problem by rememberSaveable(safeSettings, stateSaver = MathProblemSaver) {
        mutableStateOf(
            initialProblem ?: MathProblemGenerator.generateAdaptive(
                settings = safeSettings,
                progress = emptyMap()
            )
        )
    }

    // A problem restored from a pending snapshot was already counted as shown.
    // Keep the flag saveable so rotation does not count the same problem twice.
    var shownRecorded by rememberSaveable(safeSettings) {
        mutableStateOf(initialProblem != null)
    }

    var sessionSolvedCount by rememberSaveable(safeSettings) {
        mutableIntStateOf(initialSessionSolvedCount.coerceAtLeast(0))
    }

    var sessionErrorsCount by rememberSaveable(safeSettings) {
        mutableIntStateOf(initialSessionErrorsCount.coerceAtLeast(0))
    }

    var sessionProblems by rememberSaveable(safeSettings, stateSaver = MathSessionProblemsSaver) {
        mutableStateOf(initialSessionProblems)
    }

    LaunchedEffect(sessionSolvedCount, sessionErrorsCount) {
        onSessionProgressChanged?.invoke(sessionSolvedCount, sessionErrorsCount)
    }

    LaunchedEffect(sessionProblems) {
        onSessionProblemsChanged?.invoke(sessionProblems)
    }

    LaunchedEffect(problem, solvedCount) {
        onProblemChanged?.invoke(problem, solvedCount)
    }

    LaunchedEffect(problem) {
        if (!shownRecorded) {
            shownRecorded = true
            repository.recordMathShown(problem.progressKey)
        }
    }

    var answerInput by rememberSaveable { mutableStateOf("") }

    var feedback by rememberSaveable {
        mutableStateOf(MathFeedback.NONE)
    }

    var firstTry by rememberSaveable { mutableStateOf(true) }

    var errorsForCurrentProblem by rememberSaveable {
        mutableIntStateOf(0)
    }

    // Состояние анимации перелёта звезды.
    var starFlightStarted by remember {
        mutableStateOf(false)
    }

    var starFlightCompleted by remember {
        mutableStateOf(false)
    }

    var rootPosition by remember {
        mutableStateOf(Offset.Zero)
    }

    var sourceStarPosition by remember {
        mutableStateOf<Offset?>(null)
    }

    var targetStarPosition by remember {
        mutableStateOf<Offset?>(null)
    }

    val flightProgress = remember {
        Animatable(0f)
    }

    val inputEnabled = feedback == MathFeedback.NONE

    val isSuccess =
        feedback == MathFeedback.SUCCESS_WITH_STAR ||
                feedback == MathFeedback.SUCCESS_WITHOUT_STAR

    // Анимация появления результата и перелёта звезды.
    LaunchedEffect(feedback) {
        when (feedback) {
            MathFeedback.WRONG -> {
                delay(2000)
                feedback = MathFeedback.NONE
            }

            MathFeedback.SUCCESS_WITH_STAR -> {
                // Сначала показываем надпись со звездой.
                delay(1600)

                val source = sourceStarPosition
                val target = targetStarPosition

                if (source != null && target != null) {
                    flightProgress.snapTo(0f)
                    starFlightStarted = true

                    // Полёт звезды к верхней строке.
                    flightProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = 1850,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing
                        )
                    )

                    starFlightStarted = false
                    starFlightCompleted = true
                } else {
                    // Если координаты недоступны, просто показываем звезду.
                    starFlightCompleted = true
                }

                delay(550)

                if (solvedCount >= safeRequired) {
                    onSessionStats?.invoke(sessionSolvedCount, sessionErrorsCount, sessionProblems)
                    onCompleted()
                } else {
                    problem = MathProblemGenerator.generateAdaptive(
                        settings = safeSettings,
                        progress = mathProgress,
                        previousFactKey = problem.progressKey
                    )
                    shownRecorded = false

                    answerInput = ""
                    errorsForCurrentProblem = 0
                    firstTry = true
                    starFlightCompleted = false
                    sourceStarPosition = null
                    targetStarPosition = null
                    feedback = MathFeedback.NONE
                }
            }

            MathFeedback.SUCCESS_WITHOUT_STAR -> {
                delay(2400)

                if (solvedCount >= safeRequired) {
                    onSessionStats?.invoke(sessionSolvedCount, sessionErrorsCount, sessionProblems)
                    onCompleted()
                } else {
                    problem = MathProblemGenerator.generateAdaptive(
                        settings = safeSettings,
                        progress = mathProgress,
                        previousFactKey = problem.progressKey
                    )
                    shownRecorded = false

                    answerInput = ""
                    errorsForCurrentProblem = 0
                    firstTry = true
                    feedback = MathFeedback.NONE
                }
            }

            MathFeedback.NONE -> Unit
        }
    }

    fun addDigit(digit: Int) {
        if (!inputEnabled || answerInput.length >= 3) return
        if (answerInput.isEmpty() && digit == 0) return

        answerInput += digit.toString()
    }

    fun deleteDigit() {
        if (!inputEnabled || answerInput.isEmpty()) return
        answerInput = answerInput.dropLast(1)
    }

    fun checkAnswer() {
        if (!inputEnabled || answerInput.isEmpty()) return

        val enteredAnswer = answerInput.toIntOrNull() ?: return
        val progressKey = problem.progressKey

        if (enteredAnswer == problem.correctAnswer) {
            sessionSolvedCount++
            sessionProblems = sessionProblems + MathSessionProblemRecord(
                expressionText = problem.expressionText,
                correctAnswer = problem.correctAnswer,
                solvedFirstTry = firstTry,
                errorsCount = errorsForCurrentProblem
            )
            scope.launch {
                repository.recordMathAttempt(
                    factKey = progressKey,
                    isCorrect = true,
                    firstTry = firstTry
                )
            }

            if (firstTry) {
                solvedCount++
                starFlightCompleted = false
                feedback = MathFeedback.SUCCESS_WITH_STAR
            } else {
                feedback = MathFeedback.SUCCESS_WITHOUT_STAR
            }
        } else {
            firstTry = false
            errorsForCurrentProblem++
            sessionErrorsCount++

            scope.launch {
                repository.recordMathAttempt(
                    factKey = progressKey,
                    isCorrect = false,
                    firstTry = false
                )
            }

            answerInput = ""
            feedback = MathFeedback.WRONG
        }
    }

    // Положение летящей звезды между начальной и конечной точками.
    val source = sourceStarPosition
    val target = targetStarPosition

    val flightCenter = if (
        starFlightStarted &&
        source != null &&
        target != null
    ) {
        val start = source - rootPosition
        val end = target - rootPosition

        Offset(
            x = start.x + (end.x - start.x) * flightProgress.value,
            y = start.y + (end.y - start.y) * flightProgress.value
        )
    } else {
        Offset.Zero
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned {
                    rootPosition = it.positionInRoot()
                }
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                val adaptiveLayout = adaptiveWindowLayout(maxWidth.value, maxHeight.value)

                if (adaptiveLayout.useTwoPaneMath) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier
                                .widthIn(max = 1120.dp)
                                .fillMaxSize()
                                .padding(horizontal = 28.dp, vertical = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(28.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState())
                                    .padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                MathProgressHeader(
                                    appLabel = appLabel,
                                    requiredCount = safeRequired,
                                    solvedCount = solvedCount,
                                    feedback = feedback,
                                    starFlightCompleted = starFlightCompleted,
                                    onTargetStarPosition = { targetStarPosition = it }
                                )
                                Spacer(modifier = Modifier.height(20.dp))
                                MathProblemCard(
                                    problem = problem,
                                    feedback = feedback,
                                    isSuccess = isSuccess,
                                    answerInput = answerInput,
                                    starFlightStarted = starFlightStarted,
                                    starFlightCompleted = starFlightCompleted,
                                    onSourceStarPosition = { sourceStarPosition = it }
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .weight(0.72f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState())
                                    .padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                MathKeypad(
                                    inputEnabled = inputEnabled,
                                    answerNotEmpty = answerInput.isNotEmpty(),
                                    onDigit = ::addDigit,
                                    onDelete = ::deleteDigit,
                                    onConfirm = ::checkAnswer,
                                    modifier = Modifier
                                        .widthIn(max = 380.dp)
                                        .fillMaxWidth()
                                )
                            }
                        }
                    }
                } else {
                    val scrollState = rememberScrollState()
                    val viewportHeight = maxHeight
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 560.dp)
                                .fillMaxWidth()
                                .heightIn(min = viewportHeight)
                                .padding(horizontal = 20.dp, vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            MathProgressHeader(
                                appLabel = appLabel,
                                requiredCount = safeRequired,
                                solvedCount = solvedCount,
                                feedback = feedback,
                                starFlightCompleted = starFlightCompleted,
                                onTargetStarPosition = { targetStarPosition = it }
                            )
                            MathProblemCard(
                                problem = problem,
                                feedback = feedback,
                                isSuccess = isSuccess,
                                answerInput = answerInput,
                                starFlightStarted = starFlightStarted,
                                starFlightCompleted = starFlightCompleted,
                                onSourceStarPosition = { sourceStarPosition = it }
                            )
                            MathKeypad(
                                inputEnabled = inputEnabled,
                                answerNotEmpty = answerInput.isNotEmpty(),
                                onDigit = ::addDigit,
                                onDelete = ::deleteDigit,
                                onConfirm = ::checkAnswer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                            )
                        }
                    }
                }
            }

            // Летящая звезда и искры поверх интерфейса.
            if (starFlightStarted) {
                val starSize = 64.dp
                val halfStarPx = with(density) {
                    (starSize / 2).toPx()
                }

                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (flightCenter.x - halfStarPx).roundToInt(),
                                y = (flightCenter.y - halfStarPx).roundToInt()
                            )
                        }
                        .size(starSize)
                        .graphicsLayer {
                            scaleX = 1f + sin(flightProgress.value * Math.PI).toFloat() * 0.25f
                            scaleY = scaleX
                            rotationZ = flightProgress.value * 360f
                        },
                    contentAlignment = Alignment.Center
                ) {
                    // Искорки вокруг звезды.
                    Canvas(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        val progress = flightProgress.value
                        val sparkleAlpha = (1f - progress).coerceIn(0f, 1f)

                        repeat(8) { index ->
                            val angle =
                                (index * 45f + progress * 180f) * Math.PI / 180f

                            val radius = 15.dp.toPx() + progress * 17.dp.toPx()

                            val x = center.x +
                                    cos(angle).toFloat() * radius

                            val y = center.y +
                                    sin(angle).toFloat() * radius

                            val sparkleRadius =
                                (3.5f - progress * 2f).coerceAtLeast(1f).dp.toPx()

                            drawCircle(
                                color = Color(0xFFFFD54F).copy(alpha = sparkleAlpha),
                                radius = sparkleRadius,
                                center = Offset(x, y)
                            )

                            // Маленький лучик у каждой искры.
                            val rayLength = 4.dp.toPx()

                            drawLine(
                                color = Color.White.copy(alpha = sparkleAlpha),
                                start = Offset(
                                    x - rayLength,
                                    y - rayLength
                                ),
                                end = Offset(
                                    x + rayLength,
                                    y + rayLength
                                ),
                                strokeWidth = 1.5.dp.toPx()
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = Color(0xFFFFB300),
                        modifier = Modifier.size(42.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MathProgressHeader(
    appLabel: String,
    requiredCount: Int,
    solvedCount: Int,
    feedback: MathFeedback,
    starFlightCompleted: Boolean,
    onTargetStarPosition: (Offset) -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Время отдохнуть и решить задачи",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Text(
            text = appLabel,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(20.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(requiredCount) { index ->
                val isWaitingForCurrentStar =
                    feedback == MathFeedback.SUCCESS_WITH_STAR && !starFlightCompleted

                val earned =
                    index < solvedCount &&
                        (!isWaitingForCurrentStar || index != solvedCount - 1)

                val starScale by animateFloatAsState(
                    targetValue = if (earned) 1.15f else 0.85f,
                    animationSpec = spring(
                        dampingRatio = 0.45f,
                        stiffness = 300f
                    ),
                    label = "star_scale_$index"
                )

                Icon(
                    imageVector = if (earned) {
                        Icons.Filled.Star
                    } else {
                        Icons.Outlined.StarOutline
                    },
                    contentDescription = if (earned) {
                        "Полученная звезда"
                    } else {
                        "Ещё не полученная звезда"
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .scale(starScale)
                        .onGloballyPositioned { coordinates ->
                            if (index == solvedCount - 1 && !starFlightCompleted) {
                                val position = coordinates.positionInRoot()
                                onTargetStarPosition(
                                    Offset(
                                        x = position.x + coordinates.size.width / 2f,
                                        y = position.y + coordinates.size.height / 2f
                                    )
                                )
                            }
                        },
                    tint = if (earned) {
                        Color(0xFFFFB300)
                    } else {
                        MaterialTheme.colorScheme.outline
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "$solvedCount из $requiredCount",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MathProblemCard(
    problem: MathProblem,
    feedback: MathFeedback,
    isSuccess: Boolean,
    answerInput: String,
    starFlightStarted: Boolean,
    starFlightCompleted: Boolean,
    onSourceStarPosition: (Offset) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = when (feedback) {
                MathFeedback.SUCCESS_WITH_STAR,
                MathFeedback.SUCCESS_WITHOUT_STAR ->
                    MaterialTheme.colorScheme.tertiaryContainer

                MathFeedback.WRONG ->
                    MaterialTheme.colorScheme.errorContainer

                MathFeedback.NONE ->
                    MaterialTheme.colorScheme.primaryContainer
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp, horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isSuccess) {
                    problem.expressionText.replace(
                        "?",
                        problem.correctAnswer.toString()
                    )
                } else {
                    problem.expressionText
                },
                fontSize = 38.sp,
                fontWeight = FontWeight.Bold,
                color = when {
                    isSuccess ->
                        MaterialTheme.colorScheme.onTertiaryContainer

                    feedback == MathFeedback.WRONG ->
                        MaterialTheme.colorScheme.onErrorContainer

                    else ->
                        MaterialTheme.colorScheme.onPrimaryContainer
                },
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = if (isSuccess) {
                    problem.correctAnswer.toString()
                } else {
                    answerInput.ifEmpty { "—" }
                },
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(12.dp))

            AnimatedVisibility(
                visible = isSuccess,
                enter = fadeIn() +
                    scaleIn(initialScale = 0.5f) +
                    slideInVertically(initialOffsetY = { it / 2 }),
                exit = ExitTransition.None
            ) {
                val hasStar = feedback == MathFeedback.SUCCESS_WITH_STAR

                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasStar) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = Color(0xFFFFB300),
                            modifier = Modifier
                                .size(32.dp)
                                .graphicsLayer {
                                    alpha = if (starFlightStarted || starFlightCompleted) 0f else 1f
                                }
                                .onGloballyPositioned { coordinates ->
                                    val position = coordinates.positionInRoot()
                                    onSourceStarPosition(
                                        Offset(
                                            x = position.x + coordinates.size.width / 2f,
                                            y = position.y + coordinates.size.height / 2f
                                        )
                                    )
                                }
                        )
                    }

                    Text(
                        text = if (hasStar) {
                            "Правильно!  +1 звезда"
                        } else {
                            "Правильно!"
                        },
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }

            if (feedback == MathFeedback.WRONG) {
                Text(
                    text = "Попробуй ещё раз",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

@Composable
private fun MathKeypad(
    inputEnabled: Boolean,
    answerNotEmpty: Boolean,
    onDigit: (Int) -> Unit,
    onDelete: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier
) {
    val keys = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("⌫", "0", "OK")
    )

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        keys.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                row.forEach { key ->
                    val isAction = key == "OK"
                    val isDelete = key == "⌫"
                    Button(
                        onClick = {
                            when {
                                isAction -> onConfirm()
                                isDelete -> onDelete()
                                else -> onDigit(key.toInt())
                            }
                        },
                        enabled = when {
                            isAction -> inputEnabled && answerNotEmpty
                            else -> inputEnabled
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 58.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isAction) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                            contentColor = if (isAction) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            }
                        )
                    ) {
                        Text(
                            text = key,
                            fontSize = if (isAction) 20.sp else 26.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
