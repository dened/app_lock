package com.applock.pixel.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {

    @Test
    fun parseVersionInfo_parsesValidJsonWithOptionalReleaseNotes() {
        val raw = """
            {
              "versionCode": 16,
              "versionName": "1.8.1",
              "apkUrl": "https://applock-7e785.web.app/releases/app-release.apk",
              "releaseNotes": "- Исправлена ошибка",
              "extraFieldIgnored": true
            }
        """.trimIndent()

        val info = AppUpdateManager.parseVersionInfo(raw)

        assertEquals(16, info.versionCode)
        assertEquals("1.8.1", info.versionName)
        assertEquals("https://applock-7e785.web.app/releases/app-release.apk", info.apkUrl)
        assertEquals("- Исправлена ошибка", info.releaseNotes)
    }

    @Test
    fun isUpdateAvailable_requiresHigherVersionCodeAndHttpsUrl() {
        val newer = RemoteVersionInfo(
            versionCode = 16,
            versionName = "1.8.1",
            apkUrl = "https://applock-7e785.web.app/releases/app-release.apk"
        )
        val same = newer.copy(versionCode = 15)
        val insecure = newer.copy(apkUrl = "http://applock-7e785.web.app/releases/app-release.apk")

        assertTrue(AppUpdateManager.isUpdateAvailable(newer, currentVersionCode = 15))
        assertFalse(AppUpdateManager.isUpdateAvailable(same, currentVersionCode = 15))
        assertFalse(AppUpdateManager.isUpdateAvailable(insecure, currentVersionCode = 15))
    }
}
