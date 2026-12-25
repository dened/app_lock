package com.applock.pixel

import android.app.Application
import android.content.Intent
import android.provider.Settings
import com.applock.pixel.analytics.AppDiagnostics
import com.applock.pixel.data.AppLockRepository
import com.applock.pixel.data.LockProfileRepository
import com.applock.pixel.data.db.AppLockDatabase
import com.applock.pixel.data.remote.FirebaseSyncManager
import com.applock.pixel.data.remote.RemoteCommand
import com.applock.pixel.service.LockSessionManager
import com.applock.pixel.ui.lock.LockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class AppLockApplication : Application() {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var repository: AppLockRepository
        private set

    val profileRepository: LockProfileRepository by lazy {
        LockProfileRepository(
            dao = AppLockDatabase.getInstance(this).lockProfileDao()
        )
    }

    val sessionManager: LockSessionManager by lazy { LockSessionManager() }

    val firebaseSyncManager: FirebaseSyncManager by lazy {
        FirebaseSyncManager(
            context = this,
            appLockRepository = repository,
            lockProfileRepository = profileRepository,
            sessionManager = sessionManager,
            scope = applicationScope
        )
    }

    override fun onCreate() {
        super.onCreate()
        AppDiagnostics.init(this)
        AppDiagnostics.setKey("has_overlay_permission", Settings.canDrawOverlays(this))
        AppDiagnostics.logEvent(
            "app_started",
            mapOf("has_overlay_permission" to Settings.canDrawOverlays(this))
        )
        repository = AppLockRepository(this)
        repository.onLocalLockingChanged = { enabled ->
            applicationScope.launch {
                firebaseSyncManager.pushLockingEnabled(enabled)
            }
        }
        repository.onLocalDeviceNameChanged = { name ->
            applicationScope.launch {
                firebaseSyncManager.pushDeviceName(name)
            }
        }
        profileRepository.onLocalProfilesChanged = { profiles, activeId ->
            applicationScope.launch {
                firebaseSyncManager.pushProfiles(profiles, activeId)
            }
        }
        repository.onChallengeSessionRecorded = { record ->
            applicationScope.launch {
                firebaseSyncManager.pushChallengeSession(record)
            }
        }
        repository.onStatisticsCleared = {
            applicationScope.launch {
                firebaseSyncManager.clearRemoteStatistics()
            }
        }
        firebaseSyncManager.onRemoteCommand = { command ->
            runCatching {
                val intent = when (command) {
                    is RemoteCommand.LaunchGame -> Intent(this, LockActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_NO_ANIMATION
                        )
                        putExtra(LockActivity.EXTRA_TARGET_PACKAGE, "")
                        putExtra(LockActivity.EXTRA_LOCK_MODE, LockActivity.MODE_REMOTE_CHALLENGE)
                        putExtra(LockActivity.EXTRA_CHALLENGE_TYPE, command.challengeType.name)
                        putExtra(LockActivity.EXTRA_REMOTE_COMMAND_ID, command.id)
                        putExtra(
                            LockActivity.EXTRA_REMOTE_GAME_CONFIG_JSON,
                            Json.encodeToString(command.config)
                        )
                    }

                    is RemoteCommand.ShowMessage -> Intent(this, LockActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_NO_ANIMATION
                        )
                        putExtra(LockActivity.EXTRA_TARGET_PACKAGE, "")
                        putExtra(LockActivity.EXTRA_LOCK_MODE, LockActivity.MODE_REMOTE_MESSAGE)
                        putExtra(LockActivity.EXTRA_REMOTE_COMMAND_ID, command.id)
                        putExtra(LockActivity.EXTRA_REMOTE_MESSAGE_TEXT, command.text)
                        putExtra(
                            LockActivity.EXTRA_REMOTE_MESSAGE_DURATION_SEC,
                            command.durationSeconds
                        )
                    }
                }
                startActivity(intent)
            }
        }
        firebaseSyncManager.start()
    }
}
