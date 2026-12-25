package com.applock.pixel.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.applock.pixel.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

@Serializable
data class RemoteVersionInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val releaseNotes: String = ""
)

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data object UpToDate : AppUpdateState
    data class Available(val info: RemoteVersionInfo) : AppUpdateState
    data class Downloading(val info: RemoteVersionInfo, val progressPercent: Int?) : AppUpdateState
    data class NeedsInstallPermission(val info: RemoteVersionInfo, val apkFile: File) : AppUpdateState
    data class ReadyToInstall(val info: RemoteVersionInfo, val apkFile: File) : AppUpdateState
    data class Error(val message: String, val retryableInfo: RemoteVersionInfo? = null) : AppUpdateState
}

object AppUpdateManager {
    const val DEFAULT_VERSION_URL = "https://applock-7e785.web.app/version.json"
    private const val UPDATES_DIR = "updates"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_JSON_TIMEOUT_MS = 15_000
    private const val READ_APK_TIMEOUT_MS = 30_000
    private const val BUFFER_SIZE = 16 * 1024

    private val json = Json { ignoreUnknownKeys = true }

    fun parseVersionInfo(rawJson: String): RemoteVersionInfo {
        return json.decodeFromString(RemoteVersionInfo.serializer(), rawJson)
    }

    fun isUpdateAvailable(
        remote: RemoteVersionInfo,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): Boolean {
        return remote.versionCode > currentVersionCode && remote.apkUrl.startsWith("https://")
    }

    suspend fun fetchLatestVersion(versionUrl: String = DEFAULT_VERSION_URL): RemoteVersionInfo =
        withContext(Dispatchers.IO) {
            val cacheBustedUrl = if ('?' in versionUrl) {
                "$versionUrl&t=${System.currentTimeMillis()}"
            } else {
                "$versionUrl?t=${System.currentTimeMillis()}"
            }
            val connection = (URL(cacheBustedUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_JSON_TIMEOUT_MS
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code при проверке обновления")
                }
                val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                parseVersionInfo(body)
            } finally {
                connection.disconnect()
            }
        }

    suspend fun downloadApk(
        context: Context,
        info: RemoteVersionInfo,
        onProgress: (Int?) -> Unit
    ): File = withContext(Dispatchers.IO) {
        require(info.apkUrl.startsWith("https://")) {
            "Некорректный URL обновления"
        }
        val updatesDir = File(context.cacheDir, UPDATES_DIR).apply { mkdirs() }
        updatesDir.listFiles()?.forEach { existing ->
            if (existing.isFile) {
                existing.delete()
            }
        }

        val tempFile = File(updatesDir, "app-release-${info.versionCode}.apk.part")
        val targetFile = File(updatesDir, "app-release-${info.versionCode}.apk")

        val connection = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_APK_TIMEOUT_MS
            useCaches = false
            instanceFollowRedirects = true
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code при скачивании APK")
            }
            val totalBytes = connection.contentLengthLong
            var downloadedBytes = 0L
            var lastReportedPercent = -1

            onProgress(if (totalBytes > 0) 0 else null)

            connection.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        if (totalBytes > 0) {
                            val percent = ((downloadedBytes * 100) / totalBytes)
                                .toInt()
                                .coerceIn(0, 100)
                            if (percent != lastReportedPercent) {
                                lastReportedPercent = percent
                                onProgress(percent)
                            }
                        }
                    }
                    output.flush()
                }
            }

            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            targetFile
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        } finally {
            connection.disconnect()
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun buildInstallUnknownAppsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
