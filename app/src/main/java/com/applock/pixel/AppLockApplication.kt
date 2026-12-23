package com.applock.pixel

import android.app.Application
import android.provider.Settings
import com.applock.pixel.analytics.AppDiagnostics
import com.applock.pixel.data.AppLockRepository
import com.applock.pixel.data.LockProfileRepository
import com.applock.pixel.data.db.AppLockDatabase
import com.applock.pixel.service.LockSessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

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

    override fun onCreate() {
        super.onCreate()
        AppDiagnostics.init(this)
        AppDiagnostics.setKey("has_overlay_permission", Settings.canDrawOverlays(this))
        AppDiagnostics.logEvent(
            "app_started",
            mapOf("has_overlay_permission" to Settings.canDrawOverlays(this))
        )
        repository = AppLockRepository(this)
    }
}
