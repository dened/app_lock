package com.applock.pixel.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.applock.pixel.data.ChallengeRegistry
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.data.TimedAppRule
import com.applock.pixel.ui.InstalledAppInfo
import com.applock.pixel.ui.InstalledAppsLoader
import kotlin.math.roundToInt

@Composable
fun TimedLockTab(
    apps: List<InstalledAppInfo>,
    timedRules: Map<String, TimedAppRule>,
    memoryColumns: Int = 5,
    memoryRows: Int = 6,
    onSaveRule: (TimedAppRule) -> Unit,
    onRemoveRule: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var editingApp by remember { mutableStateOf<Pair<InstalledAppInfo, TimedAppRule>?>(null) }

    val filtered = remember(apps, query, timedRules) {
        InstalledAppsLoader.filterAndSortApps(apps, query, timedRules.keys)
    }

    val availableGamesLabel = remember(memoryColumns, memoryRows) {
        ChallengeRegistry.playable.joinToString(", ") { type ->
            if (type == ChallengeType.MEMORY) {
                "Мемо ${memoryColumns}×${memoryRows}"
            } else {
                ChallengeRegistry.displayName(type)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "Список ожидания: при запуске любого приложения стартует общий таймер, он не сбрасывается при смене окон (пауза только при выключении экрана). Когда время выйдет, появится задание ($availableGamesLabel).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )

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

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(filtered, key = { it.packageName }) { app ->
                val rule = timedRules[app.packageName]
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
                            if (rule != null) {
                                val types = rule.resolvedChallengeTypes()
                                val modeName = formatChallengeTypesLabel(
                                    types = types,
                                    memoryColumns = memoryColumns,
                                    memoryRows = memoryRows
                                )
                                Text(
                                    text = "Каждые ${rule.intervalMinutes} мин • $modeName",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (rule != null) {
                            IconButton(onClick = { editingApp = app to rule }) {
                                Icon(Icons.Default.Edit, contentDescription = "Настроить")
                            }
                        }
                        Switch(
                            checked = rule != null,
                            onCheckedChange = { checked ->
                                if (checked) {
                                    val defaultRule = TimedAppRule(
                                        packageName = app.packageName,
                                        challengeTypes = setOf(ChallengeType.MATH)
                                    )
                                    onSaveRule(defaultRule)
                                    editingApp = app to defaultRule
                                } else {
                                    onRemoveRule(app.packageName)
                                }
                            }
                        )
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            }
        }
    }

    editingApp?.let { (appInfo, initialRule) ->
        EditTimedRuleDialog(
            appLabel = appInfo.label,
            initialRule = initialRule,
            memoryColumns = memoryColumns,
            memoryRows = memoryRows,
            onDismiss = { editingApp = null },
            onSave = { updated ->
                onSaveRule(updated)
                editingApp = null
            }
        )
    }
}

@Composable
private fun EditTimedRuleDialog(
    appLabel: String,
    initialRule: TimedAppRule,
    memoryColumns: Int,
    memoryRows: Int,
    onDismiss: () -> Unit,
    onSave: (TimedAppRule) -> Unit
) {
    var minutes by remember { mutableIntStateOf(initialRule.intervalMinutes) }
    var selectedTypes by remember { mutableStateOf(initialRule.resolvedChallengeTypes()) }

    fun toggleType(type: ChallengeType) {
        selectedTypes = if (type in selectedTypes) {
            selectedTypes - type
        } else {
            selectedTypes + type
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(appLabel) },
        text = {
            Column {
                Text(
                    text = "Интервал: $minutes мин",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = minutes.toFloat(),
                    onValueChange = { minutes = it.roundToInt().coerceIn(1, 60) },
                    valueRange = 1f..60f
                )

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Задания для разблокировки:",
                    style = MaterialTheme.typography.titleSmall
                )

                ChallengeRegistry.playable.forEach { type ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { toggleType(type) }
                            .padding(vertical = 4.dp)
                    ) {
                        Checkbox(
                            checked = type in selectedTypes,
                            onCheckedChange = { toggleType(type) }
                        )
                        Text(
                            formatChallengeOptionLabel(
                                type = type,
                                memoryColumns = memoryColumns,
                                memoryRows = memoryRows
                            )
                        )
                    }
                }

                if (selectedTypes.size > 1) {
                    Text(
                        text = "Будет запускаться случайное из выбранных заданий",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                } else if (selectedTypes.isEmpty()) {
                    Text(
                        text = "Выберите хотя бы одно задание",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selectedTypes.isNotEmpty(),
                onClick = {
                    onSave(
                        initialRule.copy(
                            intervalMinutes = minutes,
                            challengeTypes = selectedTypes,
                            challengeType = null
                        )
                    )
                }
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

private fun formatChallengeTypesLabel(
    types: Set<ChallengeType>,
    memoryColumns: Int,
    memoryRows: Int
): String {
    val ordered = ChallengeRegistry.all
        .map { it.type }
        .filter { it in types }
    if (ordered.isEmpty()) return ChallengeRegistry.displayName(ChallengeType.MATH)
    val names = ordered.joinToString(" / ") { type ->
        if (type == ChallengeType.MEMORY) {
            "${ChallengeRegistry.displayName(type)} ${memoryColumns}×${memoryRows}"
        } else {
            ChallengeRegistry.displayName(type)
        }
    }
    return if (ordered.size > 1) "$names (случайно)" else names
}

private fun formatChallengeOptionLabel(
    type: ChallengeType,
    memoryColumns: Int,
    memoryRows: Int
): String = when (type) {
    ChallengeType.MATH -> "${ChallengeRegistry.displayName(type)} (сложение)"
    ChallengeType.MEMORY -> "Игра в ${ChallengeRegistry.displayName(type)} ${memoryColumns}×${memoryRows} (эмодзи)"
    ChallengeType.WHAT_CHANGED,
    ChallengeType.MUSICAL_ANIMALS,
    ChallengeType.WHAT_SOUNDED -> ChallengeRegistry.displayName(type)
}
