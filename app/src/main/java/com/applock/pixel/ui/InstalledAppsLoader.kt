package com.applock.pixel.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?
)

object InstalledAppsLoader {

    suspend fun loadLaunchableApps(context: Context): List<InstalledAppInfo> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolved = pm.queryIntentActivities(mainIntent, 0)
            val seen = HashSet<String>()

            resolved.mapNotNull { info ->
                val pkg = info.activityInfo.packageName
                if (pkg == context.packageName || !seen.add(pkg)) {
                    null
                } else {
                    val label = info.loadLabel(pm).toString()
                    val icon = runCatching { info.loadIcon(pm).toImageBitmap() }.getOrNull()
                    InstalledAppInfo(
                        packageName = pkg,
                        label = label,
                        icon = icon
                    )
                }
            }.sortedBy { it.label.lowercase() }
        }

    /**
     * Filters [apps] by [query] (matching label or package name) and places
     * apps whose packageName is in [selectedPackages] first, preserving order.
     */
    fun filterAndSortApps(
        apps: List<InstalledAppInfo>,
        query: String,
        selectedPackages: Set<String>
    ): List<InstalledAppInfo> {
        val base = if (query.isBlank()) {
            apps
        } else {
            apps.filter {
                it.label.contains(query, ignoreCase = true) ||
                    it.packageName.contains(query, ignoreCase = true)
            }
        }
        return base.sortedByDescending { it.packageName in selectedPackages }
    }

    private fun Drawable.toImageBitmap(): ImageBitmap {
        if (this is BitmapDrawable && bitmap != null) {
            return bitmap.asImageBitmap()
        }
        val width = intrinsicWidth.takeIf { it > 0 } ?: 96
        val height = intrinsicHeight.takeIf { it > 0 } ?: 96
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        setBounds(0, 0, canvas.width, canvas.height)
        draw(canvas)
        return bmp.asImageBitmap()
    }
}
