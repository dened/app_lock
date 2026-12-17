package com.applock.pixel

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import com.applock.pixel.data.AppLockSettings
import com.applock.pixel.ui.InstalledAppInfo
import com.applock.pixel.ui.InstalledAppsLoader
import com.applock.pixel.ui.lock.BiometricPatternLockScreen
import com.applock.pixel.ui.screens.InstantLockTab
import com.applock.pixel.ui.screens.OnboardingScreen
import com.applock.pixel.ui.screens.SettingsTab
import com.applock.pixel.ui.screens.TimedLockTab
import kotlinx.coroutines.launch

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
                var parentUnlocked by remember { mutableStateOf(false) }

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
                        } else if (!parentUnlocked) {
                            BiometricPatternLockScreen(
                                appLabel = "App Lock (Настройки)",
                                expectedPatternHash = current.patternHash,
                                biometricEnabled = current.biometricEnabled,
                                onUnlocked = { parentUnlocked = true }
                            )
                        } else {
                            MainContent(
                                settings = current,
                                app = app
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
    app: AppLockApplication
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    var installedApps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }

    LaunchedEffect(Unit) {
        installedApps = InstalledAppsLoader.loadLaunchableApps(context)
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
                            else -> "Настройки"
                        }
                    )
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
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text("Настройки") }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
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

                2 -> SettingsTab(
                    settings = settings,
                    onUpdateMath = { maxAddend, count, required ->
                        scope.launch {
                            app.repository.updateMathSettings(maxAddend, count, required)
                        }
                    },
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
                    }
                )
            }
        }
    }
}
