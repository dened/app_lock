package com.applock.pixel

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.applock.pixel.data.AppLockSettings
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.domain.profile.LockProfile
import com.applock.pixel.ui.InstalledAppInfo
import com.applock.pixel.ui.InstalledAppsLoader
import com.applock.pixel.ui.adaptive.adaptiveWindowLayout
import com.applock.pixel.ui.components.DevBadge
import com.applock.pixel.ui.components.UpdateBanner
import com.applock.pixel.update.AppUpdateState
import com.applock.pixel.ui.lock.BiometricPatternLockScreen
import com.applock.pixel.ui.lock.LockActivity
import com.applock.pixel.ui.screens.AvailableAppsTab
import com.applock.pixel.ui.screens.MathSettingsScreen
import com.applock.pixel.ui.screens.MemorySettingsScreen
import com.applock.pixel.ui.screens.MusicalAnimalsSettingsScreen
import com.applock.pixel.ui.screens.OnboardingScreen
import com.applock.pixel.ui.screens.SettingsTab
import com.applock.pixel.ui.screens.StatsTab
import com.applock.pixel.ui.screens.TimedLockTab
import com.applock.pixel.ui.screens.WhatChangedSettingsScreen
import com.applock.pixel.ui.screens.WhatSoundedSettingsScreen
import com.applock.pixel.ui.screens.profiles.ProfileEditorScreen
import com.applock.pixel.ui.screens.profiles.ProfilesListScreen
import kotlinx.coroutines.launch

private val MAIN_CONTENT_MAX_WIDTH = 840.dp

private enum class MainTab(
    val title: String,
    val navigationLabel: String,
    val icon: ImageVector
) {
    AVAILABLE("Доступные приложения", "Доступные", Icons.Default.LockOpen),
    TIMED("Таймер и задания", "Таймер", Icons.Default.Timer),
    STATS("Статистика", "Статистика", Icons.Default.BarChart),
    SETTINGS("Настройки", "Настройки", Icons.Default.Settings)
}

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
                val mainViewModel: MainViewModel = viewModel()
                val settings by app.repository.settingsFlow.collectAsState(initial = null)
                val scope = rememberCoroutineScope()
                val lifecycleOwner = LocalLifecycleOwner.current

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> mainViewModel.onResumeCheckInstallPermission(app)
                            Lifecycle.Event.ON_STOP -> {
                                if (!isChangingConfigurations) {
                                    mainViewModel.onAppLeftForeground()
                                }
                            }
                            else -> Unit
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
                                    mainViewModel.onUnlocked()
                                    scope.launch { app.repository.setOnboardingCompleted(true) }
                                }
                            )
                        } else if (current.lockingEnabled && !mainViewModel.parentUnlocked) {
                            BiometricPatternLockScreen(
                                appLabel = if (BuildConfig.DEBUG) "App Lock DEV (Настройки)" else "App Lock (Настройки)",
                                expectedPatternHash = current.patternHash,
                                biometricEnabled = current.biometricEnabled,
                                onUnlocked = { mainViewModel.onUnlocked() }
                            )
                        } else {
                            MainContent(
                                settings = current,
                                app = app,
                                mainViewModel = mainViewModel,
                                onToggleLocking = { enabled ->
                                    if (enabled) mainViewModel.onUnlocked()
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
    mainViewModel: MainViewModel,
    onToggleLocking: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showMathSettings by rememberSaveable { mutableStateOf(false) }
    var showMemorySettings by rememberSaveable { mutableStateOf(false) }
    var showWhatChangedSettings by rememberSaveable { mutableStateOf(false) }
    var showMusicalAnimalsSettings by rememberSaveable { mutableStateOf(false) }
    var showWhatSoundedSettings by rememberSaveable { mutableStateOf(false) }
    var showProfilesList by rememberSaveable { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<LockProfile?>(null) }
    var showClearStatsDialog by rememberSaveable { mutableStateOf(false) }
    var installedApps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    val challengeSessions by app.repository.challengeSessionsFlow.collectAsState(initial = emptyList())
    val taskRecords by app.repository.challengeTaskRecordsFlow.collectAsState(initial = emptyList())
    val mathProgress by app.repository.mathProgressFlow.collectAsState(initial = emptyMap())
    val profiles by app.profileRepository.profilesFlow.collectAsState(initial = emptyList())
    val activeProfile by app.profileRepository.activeProfileFlow.collectAsState(initial = null)
    val activeLockState by app.profileRepository.activeLockStateFlow.collectAsState(initial = null)
    val remoteAuthUser by app.firebaseSyncManager.authUser.collectAsState()
    val remoteSyncStatus by app.firebaseSyncManager.syncStatus.collectAsState()

    LaunchedEffect(Unit) {
        installedApps = InstalledAppsLoader.loadLaunchableApps(context)
        mainViewModel.checkForUpdates(manual = false)
    }

    val currentEditingProfile = editingProfile
    if (currentEditingProfile != null) {
        BackHandler { editingProfile = null }
        ProfileEditorScreen(
            initialProfile = currentEditingProfile,
            onBack = { editingProfile = null },
            onSave = { updated ->
                scope.launch {
                    app.profileRepository.saveProfile(
                        profile = updated,
                        activate = updated.isActive || profiles.isEmpty()
                    )
                    editingProfile = null
                }
            }
        )
        return
    }

    if (showProfilesList) {
        BackHandler { showProfilesList = false }
        ProfilesListScreen(
            profiles = profiles,
            onBack = { showProfilesList = false },
            onSelectActive = { profileId ->
                scope.launch {
                    app.profileRepository.setActiveProfile(profileId)
                    app.sessionManager.onChallengeCompleted()
                }
            },
            onEditProfile = { profile -> editingProfile = profile },
            onCreateProfile = { template -> editingProfile = template },
            onDeleteProfile = { profileId ->
                scope.launch {
                    app.profileRepository.deleteProfile(profileId)
                }
            }
        )
        return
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

    if (showMemorySettings) {
        BackHandler { showMemorySettings = false }
        MemorySettingsScreen(
            settings = settings.memorySettings,
            onUpdate = { updated ->
                scope.launch {
                    app.repository.updateMemorySettings(updated)
                }
            },
            onBack = { showMemorySettings = false }
        )
        return
    }

    if (showWhatChangedSettings) {
        BackHandler { showWhatChangedSettings = false }
        WhatChangedSettingsScreen(
            settings = settings.whatChangedSettings,
            onUpdate = { updated ->
                scope.launch {
                    app.repository.updateWhatChangedSettings(updated)
                }
            },
            onBack = { showWhatChangedSettings = false }
        )
        return
    }

    if (showMusicalAnimalsSettings) {
        BackHandler { showMusicalAnimalsSettings = false }
        MusicalAnimalsSettingsScreen(
            settings = settings.musicalAnimalsSettings,
            onUpdate = { updated ->
                scope.launch {
                    app.repository.updateMusicalAnimalsSettings(updated)
                }
            },
            onBack = { showMusicalAnimalsSettings = false }
        )
        return
    }

    if (showWhatSoundedSettings) {
        BackHandler { showWhatSoundedSettings = false }
        WhatSoundedSettingsScreen(
            settings = settings.whatSoundedSettings,
            onUpdate = { updated ->
                scope.launch {
                    app.repository.updateWhatSoundedSettings(updated)
                }
            },
            onBack = { showWhatSoundedSettings = false }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val adaptiveLayout = adaptiveWindowLayout(maxWidth.value, maxHeight.value)
        val contentScaffold: @Composable (Modifier, Boolean) -> Unit = { modifier, showBottomBar ->
            Scaffold(
                modifier = modifier,
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = {
                    TopAppBar(
                        windowInsets = WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Horizontal + WindowInsetsSides.Top
                        ),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(MainTab.entries[selectedTab].title)
                                DevBadge()
                            }
                        },
                        actions = {
                            if (selectedTab == MainTab.STATS.ordinal &&
                                (challengeSessions.isNotEmpty() || taskRecords.isNotEmpty() || mathProgress.isNotEmpty())
                            ) {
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
                    if (showBottomBar) {
                        AppBottomNavigation(
                            selectedTab = selectedTab,
                            onSelectTab = { selectedTab = it }
                        )
                    }
                }
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = MAIN_CONTENT_MAX_WIDTH)
                            .fillMaxWidth()
                    ) {
                        UpdateBanner(
                            state = mainViewModel.updateState,
                            dismissed = mainViewModel.updateDismissedForSession,
                            onDownloadAndInstall = { info ->
                                mainViewModel.startDownloadAndInstall(app, info)
                            },
                            onOpenInstallPermission = {
                                mainViewModel.openInstallPermissionSettings(app)
                            },
                            onInstallReady = { state ->
                                mainViewModel.installReadyApk(app, state)
                            },
                            onDismiss = {
                                mainViewModel.dismissUpdateBanner()
                            }
                        )
                        val masterBanner: @Composable () -> Unit = {
                            MasterLockSwitchBanner(
                                settings = settings,
                                onToggle = onToggleLocking
                            )
                        }
                        if (selectedTab != MainTab.AVAILABLE.ordinal &&
                            selectedTab != MainTab.TIMED.ordinal
                        ) {
                            masterBanner()
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            when (selectedTab) {
                                MainTab.AVAILABLE.ordinal -> AvailableAppsTab(
                                    apps = installedApps,
                                    unlockedPackages = settings.instantUnlockedPackages,
                                    timedPackages = settings.timedLockedApps.keys,
                                    protectSystemSettings = settings.protectSystemSettings,
                                    onToggleAvailable = { pkg, available ->
                                        scope.launch {
                                            app.repository.setAppAvailable(pkg, available)
                                        }
                                    },
                                    headerContent = masterBanner
                                )

                                MainTab.TIMED.ordinal -> TimedLockTab(
                                    apps = installedApps,
                                    timedRules = settings.timedLockedApps,
                                    activeProfile = activeProfile,
                                    activeLockState = activeLockState,
                                    memoryColumns = settings.memoryColumns,
                                    memoryRows = settings.memoryRows,
                                    onToggleWaitingApp = { pkg, enabled ->
                                        scope.launch { app.repository.setWaitingListApp(pkg, enabled) }
                                    },
                                    onOpenProfilesList = { showProfilesList = true },
                                    onEditActiveProfile = { editingProfile = activeProfile },
                                    onResetProgress = {
                                        scope.launch {
                                            app.profileRepository.resetActiveLockState()
                                            app.sessionManager.onChallengeCompleted()
                                        }
                                    },
                                    headerContent = masterBanner
                                )

                                MainTab.STATS.ordinal -> StatsTab(
                                    sessions = challengeSessions,
                                    mathProgress = mathProgress,
                                    onClearStatistics = {
                                        scope.launch { app.repository.clearStatistics() }
                                    },
                                    showClearDialog = showClearStatsDialog,
                                    onDismissClearDialog = { showClearStatsDialog = false },
                                    taskRecords = taskRecords,
                                    onRequestClearDialog = { showClearStatsDialog = true }
                                )

                                else -> SettingsTab(
                                    settings = settings,
                                    onOpenMathSettings = { showMathSettings = true },
                                    onUpdateMemory = { columns, rows ->
                                        scope.launch {
                                            app.repository.updateMemorySettings(columns, rows)
                                        }
                                    },
                                    onUpdateWhatChanged = { updated ->
                                        scope.launch {
                                            app.repository.updateWhatChangedSettings(updated)
                                        }
                                    },
                                    onToggleBiometric = { enabled ->
                                        scope.launch {
                                            app.repository.setBiometricEnabled(enabled)
                                        }
                                    },
                                    onToggleProtectSettings = { enabled ->
                                        scope.launch {
                                            app.repository.setProtectSystemSettings(enabled)
                                        }
                                    },
                                    onSavePattern = { pattern ->
                                        scope.launch { app.repository.savePattern(pattern) }
                                    },
                                    onLaunchMemory = {
                                        launchGameFromSettings(context, ChallengeType.MEMORY)
                                    },
                                    onLaunchMath = {
                                        launchGameFromSettings(context, ChallengeType.MATH)
                                    },
                                    onLaunchWhatChanged = {
                                        launchGameFromSettings(context, ChallengeType.WHAT_CHANGED)
                                    },
                                    onUpdateMusicalAnimals = { updated ->
                                        scope.launch {
                                            app.repository.updateMusicalAnimalsSettings(updated)
                                        }
                                    },
                                    onLaunchMusicalAnimals = {
                                        launchGameFromSettings(context, ChallengeType.MUSICAL_ANIMALS)
                                    },
                                    onUpdateWhatSounded = { updated ->
                                        scope.launch {
                                            app.repository.updateWhatSoundedSettings(updated)
                                        }
                                    },
                                    onLaunchWhatSounded = {
                                        launchGameFromSettings(context, ChallengeType.WHAT_SOUNDED)
                                    },
                                    onOpenMemorySettings = { showMemorySettings = true },
                                    onOpenWhatChangedSettings = { showWhatChangedSettings = true },
                                    onOpenMusicalAnimalsSettings = { showMusicalAnimalsSettings = true },
                                    onOpenWhatSoundedSettings = { showWhatSoundedSettings = true },
                                    remoteAuthUser = remoteAuthUser,
                                    remoteSyncStatus = remoteSyncStatus,
                                    onRemoteSignIn = { email, password ->
                                        app.firebaseSyncManager.signIn(email, password)
                                    },
                                    onRemoteSignUp = { email, password ->
                                        app.firebaseSyncManager.signUp(email, password)
                                    },
                                    onRemoteSignOut = {
                                        app.firebaseSyncManager.signOut()
                                    },
                                    onSaveDeviceName = { name ->
                                        scope.launch {
                                            app.repository.setDeviceName(name)
                                        }
                                    },
                                    onRemoteSyncNow = {
                                        app.firebaseSyncManager.syncNow()
                                    },
                                    updateState = mainViewModel.updateState,
                                    onCheckForUpdates = {
                                        mainViewModel.checkForUpdates(manual = true)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (adaptiveLayout.useNavigationRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                AppNavigationRail(
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTab = it }
                )
                contentScaffold(Modifier.weight(1f), false)
            }
        } else {
            contentScaffold(Modifier.fillMaxSize(), true)
        }
    }
}

private fun launchGameFromSettings(
    context: android.content.Context,
    challengeType: ChallengeType
) {
    context.startActivity(
        Intent(context, LockActivity::class.java).apply {
            putExtra(LockActivity.EXTRA_TARGET_PACKAGE, "")
            putExtra(LockActivity.EXTRA_LOCK_MODE, LockActivity.MODE_CHALLENGE)
            putExtra(LockActivity.EXTRA_CHALLENGE_TYPE, challengeType.name)
            putExtra(LockActivity.EXTRA_LAUNCHED_FROM_SETTINGS, true)
        }
    )
}

@Composable
private fun AppBottomNavigation(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit
) {
    NavigationBar {
        MainTab.entries.forEachIndexed { index, tab ->
            NavigationBarItem(
                selected = selectedTab == index,
                onClick = { onSelectTab(index) },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(tab.navigationLabel) }
            )
        }
    }
}

@Composable
private fun AppNavigationRail(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit
) {
    NavigationRail {
        MainTab.entries.forEachIndexed { index, tab ->
            NavigationRailItem(
                selected = selectedTab == index,
                onClick = { onSelectTab(index) },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(tab.navigationLabel) }
            )
        }
    }
}

@Composable
private fun MasterLockSwitchBanner(
    settings: AppLockSettings,
    onToggle: (Boolean) -> Unit
) {
    val enabled = settings.lockingEnabled
    val availableCount = (settings.instantUnlockedPackages - settings.timedLockedApps.keys - "com.android.settings").size +
        if (settings.protectSystemSettings) 0 else 1
    val timedCount = settings.timedLockedApps.size
    val summary = "Доступные: $availableCount • Ожидание: $timedCount"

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
