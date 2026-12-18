package com.applock.pixel.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.applock.pixel.data.AppLockSettings
import com.applock.pixel.ui.components.PatternLockView
import kotlin.math.roundToInt

@Composable
fun SettingsTab(
    settings: AppLockSettings,
    onUpdateMath: (maxAddend: Int, addendCount: Int, requiredCount: Int) -> Unit,
    onUpdateMemory: (columns: Int, rows: Int) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleProtectSettings: (Boolean) -> Unit,
    onSavePattern: (List<Int>) -> Unit,
    onLaunchMemory: () -> Unit,
    onLaunchMath: () -> Unit
) {
    val context = LocalContext.current
    val accessibilityActive = remember { isAccessibilityEnabled(context) }
    var showChangePatternDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Service Status
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Статус службы",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (accessibilityActive) {
                        "Служба отслеживания активна"
                    } else {
                        "Служба отключена — блокировка не работает"
                    },
                    color = if (accessibilityActive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!accessibilityActive) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                    ) {
                        Text("Включить в настройках")
                    }
                }
            }
        }

        // Math settings
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Настройки арифметики",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(12.dp))

                Text("Максимальное слагаемое: ${settings.mathMaxAddend}")
                Slider(
                    value = settings.mathMaxAddend.toFloat(),
                    onValueChange = {
                        onUpdateMath(
                            it.roundToInt().coerceIn(2, 50),
                            settings.mathAddendCount,
                            settings.mathRequiredCount
                        )
                    },
                    valueRange = 2f..50f
                )

                Text("Количество слагаемых: ${settings.mathAddendCount}")
                Slider(
                    value = settings.mathAddendCount.toFloat(),
                    onValueChange = {
                        onUpdateMath(
                            settings.mathMaxAddend,
                            it.roundToInt().coerceIn(2, 5),
                            settings.mathRequiredCount
                        )
                    },
                    valueRange = 2f..5f,
                    steps = 2
                )

                Text("Примеров для разблокировки: ${settings.mathRequiredCount} (от 1 до 5)")
                Slider(
                    value = settings.mathRequiredCount.toFloat(),
                    onValueChange = {
                        onUpdateMath(
                            settings.mathMaxAddend,
                            settings.mathAddendCount,
                            it.roundToInt().coerceIn(1, 5)
                        )
                    },
                    valueRange = 1f..5f,
                    steps = 3
                )
            }
        }

        // Memory game settings
        Card(modifier = Modifier.fillMaxWidth()) {
            val totalCards = settings.memoryColumns * settings.memoryRows
            val pairs = totalCards / 2
            val hasGift = totalCards % 2 != 0
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Настройки Мемо",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Поле: ${settings.memoryColumns}×${settings.memoryRows} ($pairs пар${if (hasGift) " + 1 подарок 🎁" else ""})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(12.dp))

                Text("Столбцы: ${settings.memoryColumns}")
                Slider(
                    value = settings.memoryColumns.toFloat(),
                    onValueChange = {
                        onUpdateMemory(
                            it.roundToInt().coerceIn(2, 6),
                            settings.memoryRows
                        )
                    },
                    valueRange = 2f..6f,
                    steps = 3
                )

                Text("Строки: ${settings.memoryRows}")
                Slider(
                    value = settings.memoryRows.toFloat(),
                    onValueChange = {
                        onUpdateMemory(
                            settings.memoryColumns,
                            it.roundToInt().coerceIn(2, 8)
                        )
                    },
                    valueRange = 2f..8f,
                    steps = 5
                )

                if (hasGift) {
                    Text(
                        text = "При нечётном количестве плиток под одной из них будет подарок 🎁",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Game launch
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Запуск игр",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                OutlinedButton(
                    onClick = onLaunchMemory,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Запустить Мемо")
                }

                OutlinedButton(
                    onClick = onLaunchMath,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Запустить Матчелендж")
                }
            }
        }

        // Security settings
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Безопасность",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Отпечаток пальца")
                        Text(
                            text = "Разблокировка биометрией для списка №1",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.biometricEnabled,
                        onCheckedChange = onToggleBiometric
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Защита системных настроек")
                        Text(
                            text = "Требовать ключ при открытии Настроек",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.protectSystemSettings,
                        onCheckedChange = onToggleProtectSettings
                    )
                }

                OutlinedButton(
                    onClick = { showChangePatternDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Изменить графический ключ")
                }
            }
        }
    }

    if (showChangePatternDialog) {
        var errorText by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showChangePatternDialog = false },
            title = { Text("Новый графический ключ") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = errorText ?: "Соедините минимум 4 точки",
                        color = if (errorText != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    PatternLockView(
                        modifier = Modifier.widthIn(max = 240.dp),
                        isError = errorText != null,
                        onPatternComplete = { pattern ->
                            if (pattern.size < 4) {
                                errorText = "Минимум 4 точки!"
                            } else {
                                onSavePattern(pattern)
                                showChangePatternDialog = false
                            }
                        }
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showChangePatternDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}
