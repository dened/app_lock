
package com.applock.pixel.ui.lock

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import com.applock.pixel.AppLockApplication
import com.applock.pixel.analytics.AppDiagnostics
import com.applock.pixel.data.ChallengeSessionRecord
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.data.MathSessionProblemRecord
import com.applock.pixel.data.WhatSoundedSettings
import com.applock.pixel.data.db.ChallengeTaskRecordEntity
import com.applock.pixel.data.remote.RemoteGameConfig
import com.applock.pixel.domain.AdaptiveDifficultyEngine
import com.applock.pixel.domain.MusicalAnimalsEngine
import com.applock.pixel.domain.TaskOutcome
import com.applock.pixel.domain.WhatChangedEngine
import com.applock.pixel.domain.WhatChangedTaskType
import com.applock.pixel.domain.WhatSoundedEngine
import com.applock.pixel.ui.audio.SoundPoolAudioPlayer
import com.applock.pixel.ui.lock.components.jsonSaver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

class LockActivity : FragmentActivity() {

    private var currentIntent by mutableStateOf<Intent?>(null)
    private var activeChallengeSessionStartedAt: Long = 0L
    private var activeChallengeType: ChallengeType = ChallengeType.MATH
    private var activeStatsAppLabel: String = "Приложение"
    private var activeChallengeFinished: Boolean = false
    private var activeMathSolved: Int = 0
    private var activeMathErrors: Int = 0
    private var activeMathProblems: List<MathSessionProblemRecord> = emptyList()
    private var activeWhatChangedTaskType: WhatChangedTaskType? = null
    private var activeWhatChangedDifficultyJson: String? = null
    private var activeMusicalAnimalsDifficultyJson: String? = null
    private var activeMusicalAnimalsLevel: Int? = null
    private var activeWhatSoundedDifficultyJson: String? = null
    private var activeWhatSoundedLevel: Int? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                Color.TRANSPARENT,
                Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                Color.TRANSPARENT,
                Color.TRANSPARENT
            )
        )

        super.onCreate(savedInstanceState)
        currentIntent = intent

        val app = application as AppLockApplication

        AppDiagnostics.logEvent(
            "lock_screen_shown",
            mapOf(
                "target_pkg" to (
                        intent.getStringExtra(EXTRA_TARGET_PACKAGE) ?: ""
                        ),
                "lock_mode" to (
                        intent.getStringExtra(EXTRA_LOCK_MODE) ?: MODE_INSTANT
                        ),
                "challenge_type" to (
                        intent.getStringExtra(EXTRA_CHALLENGE_TYPE)
                            ?: ChallengeType.MATH.name
                        )
            )
        )

        setContent {
            val view = LocalView.current

            if (!view.isInEditMode) {
                SideEffect {
                    val controller = WindowCompat.getInsetsController(
                        window,
                        view
                    )

                    controller.isAppearanceLightStatusBars = true
                    controller.isAppearanceLightNavigationBars = true
                }
            }

            val activeIntent = currentIntent ?: intent

            val targetPackage =
                activeIntent.getStringExtra(EXTRA_TARGET_PACKAGE) ?: ""

            val lockMode =
                activeIntent.getStringExtra(EXTRA_LOCK_MODE) ?: MODE_INSTANT

            val isHardLock =
                activeIntent.getBooleanExtra(EXTRA_IS_HARD_LOCK, false)

            val launchedFromSettings =
                activeIntent.getBooleanExtra(EXTRA_LAUNCHED_FROM_SETTINGS, false)

            val remoteCommandId =
                activeIntent.getStringExtra(EXTRA_REMOTE_COMMAND_ID) ?: ""

            val remoteGameConfigJson =
                activeIntent.getStringExtra(EXTRA_REMOTE_GAME_CONFIG_JSON)

            val remoteMessageText =
                activeIntent.getStringExtra(EXTRA_REMOTE_MESSAGE_TEXT) ?: ""

            val remoteMessageDurationSec =
                activeIntent.getIntExtra(EXTRA_REMOTE_MESSAGE_DURATION_SEC, 10)

            val isRemoteChallenge = lockMode == MODE_REMOTE_CHALLENGE
            val isRemoteMessage = lockMode == MODE_REMOTE_MESSAGE

            val challengeTypeName =
                activeIntent.getStringExtra(EXTRA_CHALLENGE_TYPE)
                    ?: ChallengeType.MATH.name

            val challengeType = runCatching {
                ChallengeType.valueOf(challengeTypeName)
            }.getOrDefault(ChallengeType.MATH)

            val appLabel = resolveAppLabel(targetPackage)

            val settingsState by app.repository.settingsFlow
                .collectAsState(initial = null)
            val pendingChallengesState by app.repository.pendingChallengesFlow
                .collectAsState(initial = null)

            val settings = settingsState ?: return@setContent
            val pendingChallenges = pendingChallengesState ?: return@setContent
            val pendingChallenge = if (isRemoteChallenge) null else pendingChallenges[targetPackage]
            val effectiveChallengeType = pendingChallenge?.challengeType ?: challengeType
            val scope = rememberCoroutineScope()

            LaunchedEffect(settings.lockingEnabled, launchedFromSettings, lockMode) {
                if (!launchedFromSettings &&
                    !isRemoteChallenge &&
                    !isRemoteMessage &&
                    !settings.lockingEnabled
                ) {
                    finish()
                }
            }

            BackHandler {
                when {
                    isRemoteMessage -> Unit
                    launchedFromSettings -> finish()
                    else -> goHome()
                }
            }

            MaterialTheme {
                key(targetPackage, lockMode, effectiveChallengeType, remoteCommandId) {
                    var sessionStartedAt by rememberSaveable(
                        targetPackage,
                        lockMode,
                        effectiveChallengeType,
                        remoteCommandId
                    ) {
                        mutableLongStateOf(
                            pendingChallenge?.sessionStartedAt?.takeIf { it > 0L }
                                ?: System.currentTimeMillis()
                        )
                    }
                    val statsAppLabel = when {
                        isRemoteChallenge -> "Удалённый запуск"
                        targetPackage.isBlank() -> "Тестовый запуск"
                        else -> appLabel
                    }
                    val remoteConfig = remember(remoteGameConfigJson, isRemoteChallenge) {
                        if (!isRemoteChallenge || remoteGameConfigJson.isNullOrBlank()) {
                            null
                        } else {
                            runCatching {
                                Json { ignoreUnknownKeys = true }
                                    .decodeFromString<RemoteGameConfig>(remoteGameConfigJson)
                            }.getOrNull()
                        }
                    }
                    var mathSessionSolved by rememberSaveable(
                        targetPackage,
                        lockMode,
                        effectiveChallengeType
                    ) {
                        mutableIntStateOf(pendingChallenge?.mathSessionSolvedCount ?: 0)
                    }
                    var mathSessionErrors by rememberSaveable(
                        targetPackage,
                        lockMode,
                        effectiveChallengeType
                    ) {
                        mutableIntStateOf(pendingChallenge?.mathSessionErrorsCount ?: 0)
                    }
                    var mathSessionProblems by rememberSaveable(
                        targetPackage,
                        lockMode,
                        effectiveChallengeType,
                        stateSaver = jsonSaver<List<MathSessionProblemRecord>>(
                            defaultValue = emptyList()
                        )
                    ) {
                        mutableStateOf(pendingChallenge?.mathSessionProblems.orEmpty())
                    }
                    var memoryFlipsCount by rememberSaveable(
                        targetPackage,
                        lockMode,
                        effectiveChallengeType
                    ) {
                        mutableStateOf<Int?>(null)
                    }
                    var memoryIdealFlips by rememberSaveable(
                        targetPackage,
                        lockMode,
                        effectiveChallengeType
                    ) {
                        mutableStateOf<Int?>(null)
                    }
                    var finishStarted by rememberSaveable(
                        targetPackage,
                        lockMode,
                        effectiveChallengeType
                    ) { mutableStateOf(false) }

                    SideEffect {
                        activeChallengeSessionStartedAt = sessionStartedAt
                        activeChallengeType = effectiveChallengeType
                        activeStatsAppLabel = statsAppLabel
                        activeChallengeFinished = finishStarted
                        activeMathSolved = mathSessionSolved
                        activeMathErrors = mathSessionErrors
                        activeMathProblems = mathSessionProblems
                    }

                    LaunchedEffect(
                        targetPackage,
                        lockMode,
                        effectiveChallengeType,
                        sessionStartedAt
                    ) {
                        if (lockMode == MODE_CHALLENGE && targetPackage.isNotBlank()) {
                            app.repository.ensurePendingChallengeSession(
                                packageName = targetPackage,
                                challengeType = effectiveChallengeType,
                                startedAt = sessionStartedAt
                            )
                        }
                    }

                    LaunchedEffect(
                        targetPackage,
                        lockMode,
                        effectiveChallengeType,
                        sessionStartedAt,
                        mathSessionSolved,
                        mathSessionErrors,
                        mathSessionProblems
                    ) {
                        if (lockMode == MODE_CHALLENGE &&
                            effectiveChallengeType == ChallengeType.MATH &&
                            targetPackage.isNotBlank() &&
                            !finishStarted
                        ) {
                            app.repository.savePendingMathSessionStats(
                                packageName = targetPackage,
                                startedAt = sessionStartedAt,
                                solvedCount = mathSessionSolved,
                                errorsCount = mathSessionErrors,
                                problems = mathSessionProblems
                            )
                        }
                    }

                    when (lockMode) {
                        MODE_REMOTE_MESSAGE -> {
                            RemoteMessageScreen(
                                text = remoteMessageText,
                                durationSeconds = remoteMessageDurationSec,
                                onTimeout = { finish() }
                            )
                        }

                        MODE_CHALLENGE, MODE_REMOTE_CHALLENGE -> {
                            when (effectiveChallengeType) {
                                ChallengeType.MATH -> {
                                    val effectiveMathSettings = if (isRemoteChallenge && remoteConfig != null) {
                                        remoteConfig.applyToMath(settings.mathSettings)
                                    } else {
                                        settings.mathSettings
                                    }
                                    val savedMath = if (isRemoteChallenge) {
                                        null
                                    } else {
                                        pendingChallenge?.matchingMathState(
                                            settings = effectiveMathSettings
                                        )
                                    }
                                    MathChallengeScreen(
                                        appLabel = appLabel,
                                        mathSettings = effectiveMathSettings,
                                        repository = app.repository,
                                        initialProblem = savedMath?.first,
                                        initialSolvedCount = savedMath?.second ?: 0,
                                        initialSessionSolvedCount = mathSessionSolved,
                                        initialSessionErrorsCount = mathSessionErrors,
                                        initialSessionProblems = mathSessionProblems,
                                        onProblemChanged = { problem, solvedCount ->
                                            if (!isRemoteChallenge && targetPackage.isNotBlank()) {
                                                app.applicationScope.launch {
                                                    app.repository.savePendingMathState(
                                                        packageName = targetPackage,
                                                        problem = problem,
                                                        solvedCount = solvedCount,
                                                        mathSettings = effectiveMathSettings
                                                    )
                                                }
                                            }
                                        },
                                        onSessionProgressChanged = { solved, errors ->
                                            mathSessionSolved = solved
                                            mathSessionErrors = errors
                                        },
                                        onSessionProblemsChanged = { problems ->
                                            mathSessionProblems = problems
                                        },
                                        onSessionStats = { solved, errors, problems ->
                                            mathSessionSolved = solved
                                            mathSessionErrors = errors
                                            mathSessionProblems = problems
                                        },
                                        onCompleted = {
                                            if (finishStarted) return@MathChallengeScreen
                                            finishStarted = true
                                            val completedAt = System.currentTimeMillis()
                                            AppDiagnostics.logEvent(
                                                "lock_unlocked",
                                                mapOf(
                                                    "target_pkg" to targetPackage,
                                                    "lock_mode" to lockMode,
                                                    "method" to "math"
                                                )
                                            )
                                            app.applicationScope.launch {
                                                app.repository.recordChallengeSession(
                                                    ChallengeSessionRecord(
                                                        packageName = targetPackage,
                                                        appLabel = statsAppLabel,
                                                        challengeType = ChallengeType.MATH,
                                                        startedAt = sessionStartedAt,
                                                        completedAt = completedAt,
                                                        mathSolvedCount = mathSessionSolved,
                                                        mathErrorsCount = mathSessionErrors,
                                                        mathProblems = mathSessionProblems
                                                    )
                                                )
                                            }
                                            if (launchedFromSettings || isRemoteChallenge) {
                                                finish()
                                            } else {
                                                app.sessionManager.onChallengeCompleted()
                                                scope.launch {
                                                    app.profileRepository.completeActiveChallenge()
                                                    app.repository.clearPendingChallenge(targetPackage)
                                                    finish()
                                                }
                                            }
                                        }
                                    )
                                }

                                ChallengeType.MEMORY -> {
                                    val effectiveMemorySettings = if (isRemoteChallenge && remoteConfig != null) {
                                        remoteConfig.applyToMemory(settings.memorySettings)
                                    } else {
                                        settings.memorySettings.copy(
                                            columns = settings.memoryColumns,
                                            rows = settings.memoryRows
                                        ).sanitized()
                                    }
                                    MemoryChallengeScreen(
                                        appLabel = appLabel,
                                        columns = effectiveMemorySettings.columns,
                                        rows = effectiveMemorySettings.rows,
                                        settings = effectiveMemorySettings,
                                        initialGameState = if (isRemoteChallenge) {
                                            null
                                        } else {
                                            pendingChallenge?.matchingMemoryState(
                                                columns = effectiveMemorySettings.columns,
                                                rows = effectiveMemorySettings.rows
                                            )
                                        },
                                        onGameStateChanged = { gameState ->
                                            if (!isRemoteChallenge && targetPackage.isNotBlank()) {
                                                app.applicationScope.launch {
                                                    app.repository.savePendingMemoryState(
                                                        packageName = targetPackage,
                                                        gameState = gameState
                                                    )
                                                }
                                            }
                                        },
                                        onSessionStats = { flips, ideal ->
                                            memoryFlipsCount = flips
                                            memoryIdealFlips = ideal
                                        },
                                        onCompleted = {
                                            if (finishStarted) return@MemoryChallengeScreen
                                            finishStarted = true
                                            val completedAt = System.currentTimeMillis()
                                            AppDiagnostics.logEvent(
                                                "lock_unlocked",
                                                mapOf(
                                                    "target_pkg" to targetPackage,
                                                    "lock_mode" to lockMode,
                                                    "method" to "memory"
                                                )
                                            )
                                            app.applicationScope.launch {
                                                app.repository.recordChallengeSession(
                                                    ChallengeSessionRecord(
                                                        packageName = targetPackage,
                                                        appLabel = statsAppLabel,
                                                        challengeType = ChallengeType.MEMORY,
                                                        startedAt = sessionStartedAt,
                                                        completedAt = completedAt,
                                                        memoryFlipsCount = memoryFlipsCount,
                                                        memoryIdealFlips = memoryIdealFlips
                                                    )
                                                )
                                            }

                                            if (launchedFromSettings || isRemoteChallenge) {
                                                finish()
                                            } else {
                                                app.sessionManager
                                                    .onChallengeCompleted()

                                                scope.launch {
                                                    app.profileRepository.completeActiveChallenge()
                                                    app.repository.clearPendingChallenge(targetPackage)
                                                    finish()
                                                }
                                            }
                                        }
                                    )
                                }

                                ChallengeType.WHAT_CHANGED -> {
                                    val wcSettings = if (isRemoteChallenge && remoteConfig != null) {
                                        remoteConfig.applyToWhatChanged(settings.whatChangedSettings)
                                    } else {
                                        settings.whatChangedSettings.sanitized()
                                    }
                                    val savedWc = if (isRemoteChallenge) {
                                        null
                                    } else {
                                        WhatChangedEngine.decodeState(
                                            pendingChallenge?.statePayloadJson
                                        )?.takeIf {
                                            WhatChangedEngine.matchesSettings(it, wcSettings) && !it.isCompleted
                                        }
                                    }
                                    WhatChangedChallengeScreen(
                                        appLabel = appLabel,
                                        settings = wcSettings,
                                        initialGameState = savedWc,
                                        onGameStateChanged = { gameState ->
                                            activeWhatChangedTaskType = gameState.currentTask.type
                                            activeWhatChangedDifficultyJson =
                                                WhatChangedEngine.difficultyParamsJson(gameState)
                                            if (targetPackage.isNotBlank()) {
                                                app.applicationScope.launch {
                                                    app.repository.savePendingChallengeState(
                                                        packageName = targetPackage,
                                                        challengeType = ChallengeType.WHAT_CHANGED,
                                                        statePayloadJson = WhatChangedEngine.encodeState(gameState)
                                                    )
                                                }
                                            }
                                        },
                                        onTaskTypeChanged = { type ->
                                            activeWhatChangedTaskType = type
                                        },
                                        onTaskRecorded = { event ->
                                            app.applicationScope.launch {
                                                app.repository.recordChallengeTask(
                                                    ChallengeTaskRecordEntity(
                                                        sessionId = sessionStartedAt,
                                                        challengeType = ChallengeType.WHAT_CHANGED.name,
                                                        taskType = event.taskType.name,
                                                        difficultyLevel = wcSettings.itemCount,
                                                        difficultyParamsJson = event.difficultyParamsJson,
                                                        isCorrect = event.isCorrect,
                                                        firstTry = event.firstTry,
                                                        isAbandoned = false,
                                                        isGuess = event.isGuess,
                                                        firstTapMs = event.firstTapMs,
                                                        responseMs = event.responseMs,
                                                        confusionExpected = event.confusionExpected,
                                                        confusionSelected = event.confusionSelected,
                                                        createdAt = System.currentTimeMillis()
                                                    )
                                                )
                                            }
                                        },
                                        onCompleted = {
                                            if (finishStarted) return@WhatChangedChallengeScreen
                                            finishStarted = true
                                            val completedAt = System.currentTimeMillis()
                                            AppDiagnostics.logEvent(
                                                "lock_unlocked",
                                                mapOf(
                                                    "target_pkg" to targetPackage,
                                                    "lock_mode" to lockMode,
                                                    "method" to "what_changed"
                                                )
                                            )
                                            app.applicationScope.launch {
                                                app.repository.recordChallengeSession(
                                                    ChallengeSessionRecord(
                                                        packageName = targetPackage,
                                                        appLabel = statsAppLabel,
                                                        challengeType = ChallengeType.WHAT_CHANGED,
                                                        startedAt = sessionStartedAt,
                                                        completedAt = completedAt
                                                    )
                                                )
                                            }
                                            if (launchedFromSettings || isRemoteChallenge) {
                                                finish()
                                            } else {
                                                app.sessionManager.onChallengeCompleted()
                                                scope.launch {
                                                    app.profileRepository.completeActiveChallenge()
                                                    app.repository.clearPendingChallenge(targetPackage)
                                                    finish()
                                                }
                                            }
                                        }
                                    )
                                }

                                ChallengeType.MUSICAL_ANIMALS -> {
                                    val maSettings = if (isRemoteChallenge && remoteConfig != null) {
                                        remoteConfig.applyToMusicalAnimals(settings.musicalAnimalsSettings)
                                    } else {
                                        settings.musicalAnimalsSettings.sanitized()
                                    }
                                    val savedMa = if (isRemoteChallenge) {
                                        null
                                    } else {
                                        MusicalAnimalsEngine.decodeState(
                                            pendingChallenge?.statePayloadJson
                                        )?.takeIf {
                                            MusicalAnimalsEngine.matchesSettings(it, maSettings) && !it.isCompleted
                                        }
                                    }
                                    val audioPlayer = remember(this@LockActivity) {
                                        SoundPoolAudioPlayer(this@LockActivity)
                                    }
                                    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                                    DisposableEffect(lifecycleOwner, audioPlayer) {
                                        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                                            when (event) {
                                                androidx.lifecycle.Lifecycle.Event.ON_STOP -> audioPlayer.stopAll()
                                                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> audioPlayer.refreshMutedState()
                                                else -> Unit
                                            }
                                        }
                                        lifecycleOwner.lifecycle.addObserver(observer)
                                        onDispose {
                                            lifecycleOwner.lifecycle.removeObserver(observer)
                                            audioPlayer.release()
                                        }
                                    }
                                    MusicalAnimalsChallengeScreen(
                                        settings = maSettings,
                                        audioPlayer = audioPlayer,
                                        initialGameState = savedMa,
                                        onGameStateChanged = { gameState ->
                                            activeMusicalAnimalsLevel = gameState.sequenceLength
                                            activeMusicalAnimalsDifficultyJson =
                                                MusicalAnimalsEngine.difficultyParamsJson(gameState)
                                            if (targetPackage.isNotBlank()) {
                                                app.applicationScope.launch {
                                                    app.repository.savePendingChallengeState(
                                                        packageName = targetPackage,
                                                        challengeType = ChallengeType.MUSICAL_ANIMALS,
                                                        statePayloadJson = MusicalAnimalsEngine.encodeState(gameState)
                                                    )
                                                }
                                            }
                                        },
                                        onTaskRecorded = { event ->
                                            app.applicationScope.launch {
                                                app.repository.recordChallengeTask(
                                                    ChallengeTaskRecordEntity(
                                                        sessionId = sessionStartedAt,
                                                        challengeType = ChallengeType.MUSICAL_ANIMALS.name,
                                                        difficultyLevel = event.difficultyLevel,
                                                        difficultyParamsJson = event.difficultyParamsJson,
                                                        isCorrect = event.isCorrect,
                                                        firstTry = event.firstTry,
                                                        isAbandoned = false,
                                                        isGuess = event.isGuess,
                                                        firstTapMs = event.firstTapMs,
                                                        responseMs = event.responseMs,
                                                        replayCount = event.replayCount,
                                                        confusionExpected = event.confusionExpected,
                                                        confusionSelected = event.confusionSelected,
                                                        createdAt = System.currentTimeMillis()
                                                    )
                                                )
                                            }
                                        },
                                        onCompleted = {
                                            if (finishStarted) return@MusicalAnimalsChallengeScreen
                                            finishStarted = true
                                            val completedAt = System.currentTimeMillis()
                                            AppDiagnostics.logEvent(
                                                "lock_unlocked",
                                                mapOf(
                                                    "target_pkg" to targetPackage,
                                                    "lock_mode" to lockMode,
                                                    "method" to "musical_animals"
                                                )
                                            )
                                            app.applicationScope.launch {
                                                app.repository.recordChallengeSession(
                                                    ChallengeSessionRecord(
                                                        packageName = targetPackage,
                                                        appLabel = statsAppLabel,
                                                        challengeType = ChallengeType.MUSICAL_ANIMALS,
                                                        startedAt = sessionStartedAt,
                                                        completedAt = completedAt
                                                    )
                                                )
                                            }
                                            if (launchedFromSettings || isRemoteChallenge) {
                                                finish()
                                            } else {
                                                app.sessionManager.onChallengeCompleted()
                                                scope.launch {
                                                    app.profileRepository.completeActiveChallenge()
                                                    app.repository.clearPendingChallenge(targetPackage)
                                                    finish()
                                                }
                                            }
                                        }
                                    )
                                }

                                ChallengeType.WHAT_SOUNDED -> {
                                    val wsSettings = if (isRemoteChallenge && remoteConfig != null) {
                                        remoteConfig.applyToWhatSounded(settings.whatSoundedSettings)
                                    } else {
                                        settings.whatSoundedSettings.sanitized()
                                    }
                                    val savedWs = if (isRemoteChallenge) {
                                        null
                                    } else {
                                        WhatSoundedEngine.decodeState(
                                            pendingChallenge?.statePayloadJson
                                        )?.takeIf {
                                            WhatSoundedEngine.matchesSettings(it, wsSettings) && !it.isCompleted
                                        }
                                    }
                                    val audioPlayer = remember(this@LockActivity) {
                                        SoundPoolAudioPlayer(this@LockActivity)
                                    }
                                    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                                    DisposableEffect(lifecycleOwner, audioPlayer) {
                                        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                                            when (event) {
                                                androidx.lifecycle.Lifecycle.Event.ON_STOP -> audioPlayer.stopAll()
                                                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> audioPlayer.refreshMutedState()
                                                else -> Unit
                                            }
                                        }
                                        lifecycleOwner.lifecycle.addObserver(observer)
                                        onDispose {
                                            lifecycleOwner.lifecycle.removeObserver(observer)
                                            audioPlayer.release()
                                        }
                                    }
                                    WhatSoundedChallengeScreen(
                                        settings = wsSettings,
                                        audioPlayer = audioPlayer,
                                        initialGameState = savedWs,
                                        onGameStateChanged = { gameState ->
                                            activeWhatSoundedLevel = gameState.level
                                            activeWhatSoundedDifficultyJson =
                                                WhatSoundedEngine.difficultyParamsJson(gameState)
                                            if (targetPackage.isNotBlank()) {
                                                app.applicationScope.launch {
                                                    app.repository.savePendingChallengeState(
                                                        packageName = targetPackage,
                                                        challengeType = ChallengeType.WHAT_SOUNDED,
                                                        statePayloadJson = WhatSoundedEngine.encodeState(gameState)
                                                    )
                                                }
                                            }
                                        },
                                        onHintDismissed = {
                                            app.applicationScope.launch {
                                                app.repository.markWhatSoundedHintShown()
                                            }
                                        },
                                        onTaskRecorded = { event ->
                                            app.applicationScope.launch {
                                                val recordedAt = System.currentTimeMillis()
                                                app.repository.recordChallengeTask(
                                                    ChallengeTaskRecordEntity(
                                                        sessionId = sessionStartedAt,
                                                        challengeType = ChallengeType.WHAT_SOUNDED.name,
                                                        difficultyLevel = event.difficultyLevel,
                                                        difficultyParamsJson = event.difficultyParamsJson,
                                                        isCorrect = event.isCorrect,
                                                        firstTry = event.firstTry,
                                                        isAbandoned = false,
                                                        isGuess = event.isGuess,
                                                        firstTapMs = event.firstTapMs,
                                                        responseMs = event.responseMs,
                                                        replayCount = event.replayCount,
                                                        confusionExpected = event.confusionExpected,
                                                        confusionSelected = event.confusionSelected,
                                                        createdAt = recordedAt
                                                    )
                                                )
                                                if (wsSettings.autoDifficulty) {
                                                    val recentEntities = app.repository
                                                        .observeLastCompletedTasksForGameAndLevel(
                                                            challengeType = ChallengeType.WHAT_SOUNDED,
                                                            difficultyLevel = event.difficultyLevel,
                                                            sinceMs = wsSettings.difficultyChangedAt,
                                                            limit = AdaptiveDifficultyEngine.WINDOW_SIZE
                                                        )
                                                        .first()
                                                    val outcomes = recentEntities
                                                        .sortedBy { it.createdAt }
                                                        .map { entity ->
                                                            TaskOutcome(
                                                                isCorrect = entity.isCorrect,
                                                                isAbandoned = entity.isAbandoned,
                                                                isGuess = entity.isGuess,
                                                                createdAt = entity.createdAt
                                                            )
                                                        }
                                                    val decision = AdaptiveDifficultyEngine.evaluate(
                                                        currentLevel = event.difficultyLevel,
                                                        minLevel = WhatSoundedSettings.MIN_LEVEL,
                                                        maxLevel = wsSettings.maxLevel,
                                                        recentTasks = outcomes,
                                                        difficultyChangedAt = wsSettings.difficultyChangedAt
                                                    )
                                                    if (decision.levelChanged) {
                                                        app.repository.updateWhatSoundedLevel(
                                                            newLevel = decision.nextLevel,
                                                            changedAt = recordedAt
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        onCompleted = {
                                            if (finishStarted) return@WhatSoundedChallengeScreen
                                            finishStarted = true
                                            val completedAt = System.currentTimeMillis()
                                            AppDiagnostics.logEvent(
                                                "lock_unlocked",
                                                mapOf(
                                                    "target_pkg" to targetPackage,
                                                    "lock_mode" to lockMode,
                                                    "method" to "what_sounded"
                                                )
                                            )
                                            app.applicationScope.launch {
                                                app.repository.recordChallengeSession(
                                                    ChallengeSessionRecord(
                                                        packageName = targetPackage,
                                                        appLabel = statsAppLabel,
                                                        challengeType = ChallengeType.WHAT_SOUNDED,
                                                        startedAt = sessionStartedAt,
                                                        completedAt = completedAt
                                                    )
                                                )
                                            }
                                            if (launchedFromSettings || isRemoteChallenge) {
                                                finish()
                                            } else {
                                                app.sessionManager.onChallengeCompleted()
                                                scope.launch {
                                                    app.profileRepository.completeActiveChallenge()
                                                    app.repository.clearPendingChallenge(targetPackage)
                                                    finish()
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        else -> {
                            BiometricPatternLockScreen(
                                appLabel = appLabel,
                                expectedPatternHash = settings.patternHash,
                                biometricEnabled = settings.biometricEnabled,
                                showAddToUnlockedOption = !isHardLock && targetPackage.isNotBlank(),
                                onUnlocked = { addToUnlocked ->
                                    AppDiagnostics.logEvent(
                                        "lock_unlocked",
                                        mapOf(
                                            "target_pkg" to targetPackage,
                                            "lock_mode" to lockMode,
                                            "method" to "biometric_or_pattern",
                                            "add_to_unlocked" to addToUnlocked.toString()
                                        )
                                    )

                                    if (isHardLock) {
                                        app.sessionManager.onChallengeCompleted()
                                        scope.launch {
                                            app.profileRepository.resetActiveLockState()
                                            app.repository.clearPendingChallenge(targetPackage)
                                            finish()
                                        }
                                    } else {
                                        app.sessionManager
                                            .markInstantUnlocked(targetPackage)
                                        if (addToUnlocked) {
                                            app.applicationScope.launch {
                                                app.repository.setAppAvailable(targetPackage, true)
                                            }
                                        }
                                        finish()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        currentIntent = intent
    }

    private fun resolveAppLabel(pkg: String): String {
        if (pkg.isBlank()) return "Приложение"

        return runCatching {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(pkg)
    }

    private fun goHome() {
        val activeIntent = currentIntent ?: intent
        val targetPackage = activeIntent.getStringExtra(EXTRA_TARGET_PACKAGE) ?: ""
        val lockMode = activeIntent.getStringExtra(EXTRA_LOCK_MODE) ?: MODE_INSTANT

        AppDiagnostics.logEvent(
            "lock_cancelled_home",
            mapOf(
                "target_pkg" to targetPackage,
                "lock_mode" to lockMode
            )
        )

        if ((lockMode == MODE_CHALLENGE || lockMode == MODE_REMOTE_CHALLENGE) && !activeChallengeFinished) {
            val app = application as AppLockApplication
            val now = System.currentTimeMillis()
            val startedAt = activeChallengeSessionStartedAt.takeIf { it > 0L } ?: now
            val type = activeChallengeType
            val label = activeStatsAppLabel
            val mathSolved = activeMathSolved
            val mathErrors = activeMathErrors
            val mathProblems = activeMathProblems
            val wcTaskType = activeWhatChangedTaskType
            val wcDifficultyJson = activeWhatChangedDifficultyJson
            val maDifficultyJson = activeMusicalAnimalsDifficultyJson
            val maLevel = activeMusicalAnimalsLevel
            val wsDifficultyJson = activeWhatSoundedDifficultyJson
            val wsLevel = activeWhatSoundedLevel
            app.applicationScope.launch {
                if (type == ChallengeType.WHAT_CHANGED) {
                    app.repository.recordChallengeTask(
                        ChallengeTaskRecordEntity(
                            sessionId = startedAt,
                            challengeType = ChallengeType.WHAT_CHANGED.name,
                            taskType = wcTaskType?.name,
                            difficultyParamsJson = wcDifficultyJson,
                            isCorrect = false,
                            firstTry = false,
                            isAbandoned = true,
                            createdAt = now
                        )
                    )
                } else if (type == ChallengeType.MUSICAL_ANIMALS) {
                    app.repository.recordChallengeTask(
                        ChallengeTaskRecordEntity(
                            sessionId = startedAt,
                            challengeType = ChallengeType.MUSICAL_ANIMALS.name,
                            difficultyLevel = maLevel,
                            difficultyParamsJson = maDifficultyJson,
                            isCorrect = false,
                            firstTry = false,
                            isAbandoned = true,
                            createdAt = now
                        )
                    )
                } else if (type == ChallengeType.WHAT_SOUNDED) {
                    app.repository.recordChallengeTask(
                        ChallengeTaskRecordEntity(
                            sessionId = startedAt,
                            challengeType = ChallengeType.WHAT_SOUNDED.name,
                            difficultyLevel = wsLevel,
                            difficultyParamsJson = wsDifficultyJson,
                            isCorrect = false,
                            firstTry = false,
                            isAbandoned = true,
                            createdAt = now
                        )
                    )
                }
                app.repository.recordChallengeSession(
                    ChallengeSessionRecord(
                        packageName = targetPackage,
                        appLabel = label,
                        challengeType = type,
                        startedAt = startedAt,
                        completedAt = now,
                        mathSolvedCount = if (type == ChallengeType.MATH) mathSolved else null,
                        mathErrorsCount = if (type == ChallengeType.MATH) mathErrors else null,
                        mathProblems = if (type == ChallengeType.MATH) mathProblems else emptyList(),
                        isUnlocked = false,
                        abandonedCount = 1
                    )
                )
            }
        }

        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }

        startActivity(homeIntent)
        finish()
    }

    companion object {
        const val EXTRA_TARGET_PACKAGE = "extra_target_package"
        const val EXTRA_LOCK_MODE = "extra_lock_mode"
        const val EXTRA_CHALLENGE_TYPE = "extra_challenge_type"
        const val EXTRA_IS_HARD_LOCK = "extra_is_hard_lock"
        const val EXTRA_LAUNCHED_FROM_SETTINGS = "extra_launched_from_settings"
        const val EXTRA_REMOTE_COMMAND_ID = "extra_remote_command_id"
        const val EXTRA_REMOTE_GAME_CONFIG_JSON = "extra_remote_game_config_json"
        const val EXTRA_REMOTE_MESSAGE_TEXT = "extra_remote_message_text"
        const val EXTRA_REMOTE_MESSAGE_DURATION_SEC = "extra_remote_message_duration_sec"

        const val MODE_INSTANT = "mode_instant"
        const val MODE_CHALLENGE = "mode_challenge"
        const val MODE_REMOTE_CHALLENGE = "mode_remote_challenge"
        const val MODE_REMOTE_MESSAGE = "mode_remote_message"
    }
}
