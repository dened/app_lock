package com.applock.pixel

import android.app.Application
import com.applock.pixel.data.AppLockRepository
import com.applock.pixel.service.LockSessionManager

class AppLockApplication : Application() {
    lateinit var repository: AppLockRepository
        private set

    val sessionManager: LockSessionManager by lazy { LockSessionManager() }

    override fun onCreate() {
        super.onCreate()
        repository = AppLockRepository(this)
    }
}
