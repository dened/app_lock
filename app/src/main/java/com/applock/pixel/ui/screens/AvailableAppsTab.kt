package com.applock.pixel.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.applock.pixel.ui.InstalledAppInfo
import com.applock.pixel.ui.InstalledAppsLoader

@Composable
fun AvailableAppsTab(
    apps: List<InstalledAppInfo>,
    unlockedPackages: Set<String>,
    timedPackages: Set<String>,
    protectSystemSettings: Boolean = true,
    onToggleAvailable: (String, Boolean) -> Unit,
    headerContent: (@Composable () -> Unit)? = null
) {
    var query by remember { mutableStateOf("") }
    val selectedPackages = remember(apps, unlockedPackages, timedPackages, protectSystemSettings) {
        apps.filter { app ->
            when {
                app.packageName == "com.android.settings" -> !protectSystemSettings
                app.packageName in timedPackages -> false
                else -> app.packageName in unlockedPackages
            }
        }
            .map { it.packageName }
            .toSet()
    }
    val filtered = remember(apps, query, selectedPackages) {
        InstalledAppsLoader.filterAndSortApps(apps, query, selectedPackages)
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        if (headerContent != null) {
            item(key = "header_banner") {
                headerContent()
            }
        }

        item(key = "description") {
            Text(
                text = "По умолчанию все приложения заблокированы. Включите те, которые можно запускать без ограничений.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Поиск приложения...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        items(filtered, key = { it.packageName }) { app ->
            val isTimed = app.packageName in timedPackages
            val isAvailable = when {
                app.packageName == "com.android.settings" -> !protectSystemSettings
                isTimed -> false
                else -> app.packageName in unlockedPackages
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIconBox(app)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = app.label,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isTimed) "В списке ожидания" else app.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isTimed) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Switch(
                    checked = isAvailable,
                    onCheckedChange = { checked -> onToggleAvailable(app.packageName, checked) }
                )
            }
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
}

@Composable
fun AppIconBox(app: InstalledAppInfo) {
    if (app.icon != null) {
        Image(
            bitmap = app.icon,
            contentDescription = app.label,
            modifier = Modifier.size(40.dp)
        )
    } else {
        Box(
            modifier = Modifier.size(40.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Apps, contentDescription = null)
        }
    }
}
