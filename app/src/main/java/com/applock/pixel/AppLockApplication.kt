package com.applock.pixel

import android.app.Application
import android.provider.Settings
import com.applock.pixel.analytics.AppDiagnostics
import com.applock.pixel.data.AppLockRepository
import com.applock.pixel.data.LockProfileRepository
import com.applock.pixel.data.db.AppLockDatabase
import com.applock.pixel.data.remote.FirebaseSyncManager
import com.applock.pixel.service.LockSessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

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
        firebaseSyncManager.start()
    }
}
