package com.applock.pixel

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.applock.pixel.update.AppUpdateManager
import com.applock.pixel.update.AppUpdateState
import com.applock.pixel.update.RemoteVersionInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Keeps the in-memory parent authorization across configuration changes (rotation or
 * window resizing) without persisting it. A real trip away from the foreground calls
 * [onAppLeftForeground] and locks the settings again.
 */
class MainViewModel : ViewModel() {

    var parentUnlocked by mutableStateOf(false)
        private set

    var updateState by mutableStateOf<AppUpdateState>(AppUpdateState.Idle)
        private set

    var updateDismissedForSession by mutableStateOf(false)
        private set

    private var hasCheckedUpdatesAutomatically = false

    fun onUnlocked() {
        parentUnlocked = true
    }

    fun onAppLeftForeground() {
        parentUnlocked = false
    }

    fun checkForUpdates(manual: Boolean = false) {
        if (updateState is AppUpdateState.Checking || updateState is AppUpdateState.Downloading) {
            return
        }
        if (!manual && hasCheckedUpdatesAutomatically) {
            return
        }
        hasCheckedUpdatesAutomatically = true
        if (manual) {
            updateDismissedForSession = false
        }

        viewModelScope.launch {
            val previousState = updateState
            if (manual) {
                updateState = AppUpdateState.Checking
            }
            try {
                val info = AppUpdateManager.fetchLatestVersion()
                updateState = if (AppUpdateManager.isUpdateAvailable(info)) {
                    AppUpdateState.Available(info)
                } else if (manual) {
                    AppUpdateState.UpToDate
                } else {
                    AppUpdateState.Idle
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                updateState = if (manual) {
                    AppUpdateState.Error(t.message ?: "Не удалось проверить обновления")
                } else if (previousState is AppUpdateState.Available) {
                    previousState
                } else {
                    AppUpdateState.Idle
                }
            }
        }
    }

    fun startDownloadAndInstall(context: Context, info: RemoteVersionInfo) {
        if (updateState is AppUpdateState.Downloading) return
        val appContext = context.applicationContext
        updateDismissedForSession = false

        viewModelScope.launch {
            updateState = AppUpdateState.Downloading(info, progressPercent = null)
            try {
                val apkFile = AppUpdateManager.downloadApk(
                    context = appContext,
                    info = info,
                    onProgress = { percent ->
                        updateState = AppUpdateState.Downloading(info, percent)
                    }
                )
                if (AppUpdateManager.canInstallPackages(appContext)) {
                    updateState = AppUpdateState.ReadyToInstall(info, apkFile)
                    AppUpdateManager.launchApkInstaller(appContext, apkFile)
                } else {
                    updateState = AppUpdateState.NeedsInstallPermission(info, apkFile)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                updateState = AppUpdateState.Error(
                    message = t.message ?: "Не удалось скачать обновление",
                    retryableInfo = info
                )
            }
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        val appContext = context.applicationContext
        appContext.startActivity(AppUpdateManager.buildInstallUnknownAppsIntent(appContext))
    }

    fun onResumeCheckInstallPermission(context: Context) {
        val state = updateState as? AppUpdateState.NeedsInstallPermission ?: return
        val appContext = context.applicationContext
        if (AppUpdateManager.canInstallPackages(appContext)) {
            updateState = AppUpdateState.ReadyToInstall(state.info, state.apkFile)
            AppUpdateManager.launchApkInstaller(appContext, state.apkFile)
        }
    }

    fun installReadyApk(context: Context, state: AppUpdateState.ReadyToInstall) {
        val appContext = context.applicationContext
        if (AppUpdateManager.canInstallPackages(appContext)) {
            AppUpdateManager.launchApkInstaller(appContext, state.apkFile)
        } else {
            updateState = AppUpdateState.NeedsInstallPermission(state.info, state.apkFile)
        }
    }

    fun dismissUpdateBanner() {
        updateDismissedForSession = true
        if (updateState is AppUpdateState.Error || updateState is AppUpdateState.UpToDate) {
            updateState = AppUpdateState.Idle
        }
    }
}
