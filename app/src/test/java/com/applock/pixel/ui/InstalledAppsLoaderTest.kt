package com.applock.pixel.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class InstalledAppsLoaderTest {

    private fun app(pkg: String, label: String) = InstalledAppInfo(
        packageName = pkg,
        label = label,
        icon = null
    )

    @Test
    fun `filterAndSortApps places selected apps first and preserves order`() {
        val apps = listOf(
            app("com.a", "Alpha"),
            app("com.b", "Beta"),
            app("com.c", "Gamma"),
            app("com.d", "Delta")
        )
        val sorted = InstalledAppsLoader.filterAndSortApps(
            apps = apps,
            query = "",
            selectedPackages = setOf("com.c", "com.d")
        )
        assertEquals(listOf("com.c", "com.d", "com.a", "com.b"), sorted.map { it.packageName })
    }

    @Test
    fun `filterAndSortApps filters by query and keeps selected first`() {
        val apps = listOf(
            app("com.chat.one", "Chat One"),
            app("com.game", "Game"),
            app("com.chat.two", "Chat Two")
        )
        val sorted = InstalledAppsLoader.filterAndSortApps(
            apps = apps,
            query = "chat",
            selectedPackages = setOf("com.chat.two")
        )
        assertEquals(listOf("com.chat.two", "com.chat.one"), sorted.map { it.packageName })
    }
}
