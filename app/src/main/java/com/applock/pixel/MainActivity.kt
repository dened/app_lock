package com.applock.pixel

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.applock.pixel.data.AppLockSettings
import com.applock.pixel.ui.InstalledAppInfo
import com.applock.pixel.ui.InstalledAppsLoader
import com.applock.pixel.ui.lock.BiometricPatternLockScreen
import com.applock.pixel.ui.screens.InstantLockTab
import com.applock.pixel.ui.screens.MathSettingsScreen
import com.applock.pixel.ui.screens.OnboardingScreen
import com.applock.pixel.ui.screens.SettingsTab
import com.applock.pixel.ui.screens.StatsTab
import com.applock.pixel.ui.screens.TimedLockTab
import kotlinx.coroutines.launch
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.ui.lock.LockActivity

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        val app = application as AppLockApplication

        setContent {
            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = true
                    controller.isAppearanceLightNavigationBars = true
                }
            }
            MaterialTheme {
                val settings by app.repository.settingsFlow.collectAsState(initial = null)
                val scope = rememberCoroutineScope()
                val lifecycleOwner = LocalLifecycleOwner.current
                var parentUnlocked by remember { mutableStateOf(false) }

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_STOP && !isChangingConfigurations) {
                            parentUnlocked = false
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                when (val current = settings) {
                    null -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    else -> {
                        if (!current.onboardingCompleted || current.patternHash == null) {
                            OnboardingScreen(
                                hasPattern = current.patternHash != null,
                                onPatternSaved = { pattern ->
                                    scope.launch { app.repository.savePattern(pattern) }
                                },
                                onFinish = {
                                    parentUnlocked = true
                                    scope.launch { app.repository.setOnboardingCompleted(true) }
                                }
                            )
                        } else if (current.lockingEnabled && !parentUnlocked) {
                            BiometricPatternLockScreen(
                                appLabel = "App Lock (Настройки)",
                                expectedPatternHash = current.patternHash,
                                biometricEnabled = current.biometricEnabled,
                                onUnlocked = { parentUnlocked = true }
                            )
                        } else {
                            MainContent(
                                settings = current,
                                app = app,
                                onToggleLocking = { enabled ->
                                    if (enabled) parentUnlocked = true
                                    scope.launch { app.repository.setLockingEnabled(enabled) }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainContent(
    settings: AppLockSettings,
    app: AppLockApplication,
    onToggleLocking: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showMathSettings by rememberSaveable { mutableStateOf(false) }
    var showClearStatsDialog by remember { mutableStateOf(false) }
    var installedApps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    val challengeSessions by app.repository.challengeSessionsFlow.collectAsState(initial = emptyList())
    val mathProgress by app.repository.mathProgressFlow.collectAsState(initial = emptyMap())

    LaunchedEffect(Unit) {
        installedApps = InstalledAppsLoader.loadLaunchableApps(context)
    }

    if (showMathSettings) {
        BackHandler { showMathSettings = false }
        MathSettingsScreen(
            settings = settings.mathSettings,
            onUpdate = { updated ->
                scope.launch {
                    app.repository.updateMathSettings(updated)
                }
            },
            onBack = { showMathSettings = false }
        )
        return
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Top
                ),
                title = {
                    Text(
                        when (selectedTab) {
                            0 -> "Мгновенная блокировка"
                            1 -> "Таймер и задания"
                            2 -> "Статистика"
                            else -> "Настройки"
                        }
                    )
                },
                actions = {
                    if (selectedTab == 2 && (challengeSessions.isNotEmpty() || mathProgress.isNotEmpty())) {
                        IconButton(onClick = { showClearStatsDialog = true }) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Очистить статистику"
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Lock, contentDescription = null) },
                    label = { Text("Сразу") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Timer, contentDescription = null) },
                    label = { Text("Таймер") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.BarChart, contentDescription = null) },
                    label = { Text("Статистика") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text("Настройки") }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            MasterLockSwitchBanner(
                settings = settings,
                onToggle = onToggleLocking
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when (selectedTab) {
                0 -> InstantLockTab(
                    apps = installedApps,
                    lockedPackages = settings.instantLockedPackages,
                    onToggleLock = { pkg, enabled ->
                        scope.launch { app.repository.toggleInstantLock(pkg, enabled) }
                    }
                )

                1 -> TimedLockTab(
                    apps = installedApps,
                    timedRules = settings.timedLockedApps,
                    memoryColumns = settings.memoryColumns,
                    memoryRows = settings.memoryRows,
                    onSaveRule = { rule ->
                        scope.launch { app.repository.setTimedRule(rule) }
                    },
                    onRemoveRule = { pkg ->
                        scope.launch { app.repository.removeTimedRule(pkg) }
                    }
                )

                2 -> StatsTab(
                    sessions = challengeSessions,
                    mathProgress = mathProgress,
                    onClearStatistics = {
                        scope.launch { app.repository.clearStatistics() }
                    },
                    showClearDialog = showClearStatsDialog,
                    onDismissClearDialog = { showClearStatsDialog = false }
                )

                3 -> SettingsTab(
                    settings = settings,
                    onOpenMathSettings = { showMathSettings = true },
                    onUpdateMemory = { columns, rows ->
                        scope.launch {
                            app.repository.updateMemorySettings(columns, rows)
                        }
                    },
                    onToggleBiometric = { enabled ->
                        scope.launch { app.repository.setBiometricEnabled(enabled) }
                    },
                    onToggleProtectSettings = { enabled ->
                        scope.launch { app.repository.setProtectSystemSettings(enabled) }
                    },
                    onSavePattern = { pattern ->
                        scope.launch { app.repository.savePattern(pattern) }
                    },
                    onLaunchMemory = {
                        context.startActivity(
                            Intent(context, LockActivity::class.java).apply {
                                putExtra("extra_target_package", "")
                                putExtra("extra_lock_mode", "mode_challenge")
                                putExtra("extra_challenge_type", ChallengeType.MEMORY.name)
                            }
                        )
                    },
                    onLaunchMath = {
                        context.startActivity(
                            Intent(context, LockActivity::class.java).apply {
                                putExtra("extra_target_package", "")
                                putExtra("extra_lock_mode", "mode_challenge")
                                putExtra("extra_challenge_type", ChallengeType.MATH.name)
                            }
                        )
                    }
                )
            }
            }
        }
    }
}

@Composable
private fun MasterLockSwitchBanner(
    settings: AppLockSettings,
    onToggle: (Boolean) -> Unit
) {
    val enabled = settings.lockingEnabled
    val instantCount = settings.instantLockedPackages.size
    val timedCount = settings.timedLockedApps.size
    val summary = if (instantCount == 0 && timedCount == 0 && !settings.protectSystemSettings) {
        "Выберите приложения для блокировки"
    } else {
        "Сразу: $instantCount • По таймеру: $timedCount"
    }

    Card(
        onClick = { onToggle(!enabled) },
        colors = CardDefaults.cardColors(
            containerColor = if (enabled) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (enabled) Icons.Default.Lock else Icons.Default.LockOpen,
                    contentDescription = null,
                    tint = if (enabled) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = if (enabled) "Блокировка активна" else "Блокировка выключена",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (enabled) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Text(
                        text = if (enabled) {
                            summary
                        } else {
                            "Настройки сохранены ($summary)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (enabled) {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = enabled,
                onCheckedChange = onToggle
            )
        }
    }
}
