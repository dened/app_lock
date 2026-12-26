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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.applock.pixel.BuildConfig
import com.applock.pixel.data.AppLockSettings
import com.applock.pixel.data.MusicalAnimalsSettings
import com.applock.pixel.data.WhatChangedSettings
import com.applock.pixel.data.WhatSoundedSettings
import com.applock.pixel.data.remote.RemoteAuthUser
import com.applock.pixel.data.remote.RemoteSyncStatus
import com.applock.pixel.domain.MathProblemType
import com.applock.pixel.domain.WhatChangedTaskType
import com.applock.pixel.ui.components.DevBadge
import com.applock.pixel.ui.components.PatternLockView
import com.applock.pixel.update.AppUpdateState
import kotlin.math.roundToInt

@Composable
fun SettingsTab(
    settings: AppLockSettings,
    onOpenMathSettings: () -> Unit,
    onUpdateMemory: (columns: Int, rows: Int) -> Unit,
    onUpdateWhatChanged: (WhatChangedSettings) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleProtectSettings: (Boolean) -> Unit,
    onSavePattern: (List<Int>) -> Unit,
    onLaunchMemory: () -> Unit,
    onLaunchMath: () -> Unit,
    onLaunchWhatChanged: () -> Unit,
    onUpdateMusicalAnimals: (MusicalAnimalsSettings) -> Unit = {},
    onLaunchMusicalAnimals: () -> Unit = {},
    onUpdateWhatSounded: (WhatSoundedSettings) -> Unit = {},
    onLaunchWhatSounded: () -> Unit = {},
    onOpenMemorySettings: () -> Unit = {},
    onOpenWhatChangedSettings: () -> Unit = {},
    onOpenMusicalAnimalsSettings: () -> Unit = {},
    onOpenWhatSoundedSettings: () -> Unit = {},
    remoteAuthUser: RemoteAuthUser? = null,
    remoteSyncStatus: RemoteSyncStatus = RemoteSyncStatus.NotSignedIn,
    onRemoteSignIn: suspend (String, String) -> Result<Unit> = { _, _ -> Result.success(Unit) },
    onRemoteSignUp: suspend (String, String) -> Result<Unit> = { _, _ -> Result.success(Unit) },
    onRemoteSignOut: () -> Unit = {},
    onSaveDeviceName: (String) -> Unit = {},
    onRemoteSyncNow: () -> Unit = {},
    updateState: AppUpdateState = AppUpdateState.Idle,
    onCheckForUpdates: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var accessibilityActive by remember { mutableStateOf(isAccessibilityEnabled(context)) }
    var batteryOptimizationIgnored by remember { mutableStateOf(isBatteryOptimizationIgnored(context)) }
    var showChangePatternDialog by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityActive = isAccessibilityEnabled(context)
                batteryOptimizationIgnored = isBatteryOptimizationIgnored(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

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
                if (!batteryOptimizationIgnored) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Включена экономия батареи — система может останавливать блокировку в фоне",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { requestIgnoreBatteryOptimizations(context) }
                    ) {
                        Text("Отключить экономию батареи")
                    }
                }
                if (isHuaweiOrHonorDevice()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Huawei / Honor: в «Запуск приложений» включите ручное управление и все 3 тумблера.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { openHuaweiAppLaunchSettings(context) }
                    ) {
                        Text("Настройки запуска Huawei")
                    }
                }
            }
        }

        // Math settings
        Card(modifier = Modifier.fillMaxWidth()) {
            val mathSettings = settings.mathSettings.sanitized()
            val activeTypeNames = mathSettings.enabledTypes.sortedBy { it.ordinal }.map {
                when (it) {
                    MathProblemType.ADDITION -> "Сложение"
                    MathProblemType.DOUBLING -> "Удвоение"
                    MathProblemType.MISSING_ADDEND -> "Пропущенное слагаемое"
                }
            }.joinToString(", ")

            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Математический челлендж",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Типы: $activeTypeNames",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Примеров для разблокировки: ${mathSettings.requiredCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onOpenMathSettings,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Настроить математику")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onLaunchMath,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Запустить Матчелендж")
                }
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
                            it.roundToInt().coerceIn(2, 8),
                            settings.memoryRows
                        )
                    },
                    valueRange = 2f..8f,
                    steps = 5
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
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onOpenMemorySettings,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Подробные настройки Мемо")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onLaunchMemory,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Запустить Мемо")
                }
            }
        }

        // What Changed game settings
        Card(modifier = Modifier.fillMaxWidth()) {
            val wcSettings = settings.whatChangedSettings.sanitized()
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Настройки «Что изменилось?»",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Предметов: ${wcSettings.itemCount} • Запоминание: ${wcSettings.memorizeSeconds} с • Звёзд: ${wcSettings.requiredStars}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(12.dp))

                Text("Предметов на экране: ${wcSettings.itemCount}")
                Slider(
                    value = wcSettings.itemCount.toFloat(),
                    onValueChange = {
                        onUpdateWhatChanged(
                            wcSettings.copy(
                                itemCount = it.roundToInt().coerceIn(
                                    WhatChangedSettings.MIN_ITEM_COUNT,
                                    WhatChangedSettings.MAX_ITEM_COUNT
                                )
                            )
                        )
                    },
                    valueRange = WhatChangedSettings.MIN_ITEM_COUNT.toFloat()..WhatChangedSettings.MAX_ITEM_COUNT.toFloat(),
                    steps = WhatChangedSettings.MAX_ITEM_COUNT - WhatChangedSettings.MIN_ITEM_COUNT - 1
                )

                Text("Время на запоминание: ${wcSettings.memorizeSeconds} с")
                Slider(
                    value = wcSettings.memorizeSeconds.toFloat(),
                    onValueChange = {
                        onUpdateWhatChanged(
                            wcSettings.copy(
                                memorizeSeconds = it.roundToInt().coerceIn(
                                    WhatChangedSettings.MIN_MEMORIZE_SECONDS,
                                    WhatChangedSettings.MAX_MEMORIZE_SECONDS
                                )
                            )
                        )
                    },
                    valueRange = WhatChangedSettings.MIN_MEMORIZE_SECONDS.toFloat()..WhatChangedSettings.MAX_MEMORIZE_SECONDS.toFloat(),
                    steps = WhatChangedSettings.MAX_MEMORIZE_SECONDS - WhatChangedSettings.MIN_MEMORIZE_SECONDS - 1
                )

                Text("Звёзд для разблокировки: ${wcSettings.requiredStars}")
                Slider(
                    value = wcSettings.requiredStars.toFloat(),
                    onValueChange = {
                        onUpdateWhatChanged(
                            wcSettings.copy(
                                requiredStars = it.roundToInt().coerceIn(
                                    WhatChangedSettings.MIN_REQUIRED_STARS,
                                    WhatChangedSettings.MAX_REQUIRED_STARS
                                )
                            )
                        )
                    },
                    valueRange = WhatChangedSettings.MIN_REQUIRED_STARS.toFloat()..WhatChangedSettings.MAX_REQUIRED_STARS.toFloat(),
                    steps = WhatChangedSettings.MAX_REQUIRED_STARS - WhatChangedSettings.MIN_REQUIRED_STARS - 1
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Типы заданий (минимум один):",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                listOf(
                    WhatChangedTaskType.MISSING to "❓ Пропало",
                    WhatChangedTaskType.SWAPPED to "🔄 Поменялось местами",
                    WhatChangedTaskType.REPLACED to "✨ Заменили"
                ).forEach { (taskType, label) ->
                    val checked = taskType in wcSettings.enabledTypes
                    val isLastSelected = checked && wcSettings.enabledTypes.size <= 1
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            enabled = !isLastSelected,
                            onCheckedChange = {
                                onUpdateWhatChanged(wcSettings.toggleTaskType(taskType))
                            }
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onOpenWhatChangedSettings,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Подробные настройки «Что изменилось?»")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onLaunchWhatChanged,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Запустить «Что изменилось?»")
                }
            }
        }

        // Musical Animals game settings
        Card(modifier = Modifier.fillMaxWidth()) {
            val maSettings = settings.musicalAnimalsSettings.sanitized()
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Настройки «Музыкальные животные»",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Цепочка: ${maSettings.sequenceLength} • Животных: ${maSettings.animalCount} • Звёзд: ${maSettings.requiredStars}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(12.dp))

                Text("Звуков в цепочке: ${maSettings.sequenceLength}")
                Slider(
                    value = maSettings.sequenceLength.toFloat(),
                    onValueChange = {
                        onUpdateMusicalAnimals(
                            maSettings.copy(
                                sequenceLength = it.roundToInt().coerceIn(
                                    MusicalAnimalsSettings.MIN_SEQUENCE_LENGTH,
                                    MusicalAnimalsSettings.MAX_SEQUENCE_LENGTH
                                )
                            )
                        )
                    },
                    valueRange = MusicalAnimalsSettings.MIN_SEQUENCE_LENGTH.toFloat()..MusicalAnimalsSettings.MAX_SEQUENCE_LENGTH.toFloat(),
                    steps = MusicalAnimalsSettings.MAX_SEQUENCE_LENGTH - MusicalAnimalsSettings.MIN_SEQUENCE_LENGTH - 1
                )

                Text("Животных на экране: ${maSettings.animalCount}")
                Slider(
                    value = maSettings.animalCount.toFloat(),
                    onValueChange = {
                        onUpdateMusicalAnimals(
                            maSettings.copy(
                                animalCount = it.roundToInt().coerceIn(
                                    MusicalAnimalsSettings.MIN_ANIMAL_COUNT,
                                    MusicalAnimalsSettings.MAX_ANIMAL_COUNT
                                )
                            )
                        )
                    },
                    valueRange = MusicalAnimalsSettings.MIN_ANIMAL_COUNT.toFloat()..MusicalAnimalsSettings.MAX_ANIMAL_COUNT.toFloat(),
                    steps = MusicalAnimalsSettings.MAX_ANIMAL_COUNT - MusicalAnimalsSettings.MIN_ANIMAL_COUNT - 1
                )

                Text("Звёзд для разблокировки: ${maSettings.requiredStars}")
                Slider(
                    value = maSettings.requiredStars.toFloat(),
                    onValueChange = {
                        onUpdateMusicalAnimals(
                            maSettings.copy(
                                requiredStars = it.roundToInt().coerceIn(
                                    MusicalAnimalsSettings.MIN_REQUIRED_STARS,
                                    MusicalAnimalsSettings.MAX_REQUIRED_STARS
                                )
                            )
                        )
                    },
                    valueRange = MusicalAnimalsSettings.MIN_REQUIRED_STARS.toFloat()..MusicalAnimalsSettings.MAX_REQUIRED_STARS.toFloat(),
                    steps = MusicalAnimalsSettings.MAX_REQUIRED_STARS - MusicalAnimalsSettings.MIN_REQUIRED_STARS - 1
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Подсветка при показе")
                        Text(
                            text = "Подпрыгивать и подсвечивать животное, когда оно звучит",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = maSettings.highlightOnShow,
                        onCheckedChange = { enabled ->
                            onUpdateMusicalAnimals(maSettings.copy(highlightOnShow = enabled))
                        }
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onOpenMusicalAnimalsSettings,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Подробные настройки «Музыкальные животные»")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onLaunchMusicalAnimals,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Запустить «Музыкальные животные»")
                }
            }
        }

        // What Sounded game settings
        Card(modifier = Modifier.fillMaxWidth()) {
            val wsSettings = settings.whatSoundedSettings.sanitized()
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Настройки «Что звучало?»",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = wsSettings.enabled,
                        onCheckedChange = { enabled ->
                            onUpdateWhatSounded(wsSettings.copy(enabled = enabled))
                        }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Уровень: ${wsSettings.currentLevel}/${wsSettings.maxLevel} • Звёзд: ${wsSettings.requiredStars}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(12.dp))

                Text("Звёзд для разблокировки: ${wsSettings.requiredStars}")
                Slider(
                    value = wsSettings.requiredStars.toFloat(),
                    onValueChange = {
                        onUpdateWhatSounded(
                            wsSettings.copy(
                                requiredStars = it.roundToInt().coerceIn(
                                    WhatSoundedSettings.MIN_REQUIRED_STARS,
                                    WhatSoundedSettings.MAX_REQUIRED_STARS
                                )
                            )
                        )
                    },
                    valueRange = WhatSoundedSettings.MIN_REQUIRED_STARS.toFloat()..WhatSoundedSettings.MAX_REQUIRED_STARS.toFloat(),
                    steps = WhatSoundedSettings.MAX_REQUIRED_STARS - WhatSoundedSettings.MIN_REQUIRED_STARS - 1
                )

                Text("Максимальный уровень: ${wsSettings.maxLevel}")
                Slider(
                    value = wsSettings.maxLevel.toFloat(),
                    onValueChange = {
                        val newMax = it.roundToInt().coerceIn(
                            WhatSoundedSettings.MIN_LEVEL,
                            WhatSoundedSettings.MAX_LEVEL
                        )
                        onUpdateWhatSounded(
                            wsSettings.copy(
                                maxLevel = newMax,
                                currentLevel = wsSettings.currentLevel.coerceAtMost(newMax)
                            )
                        )
                    },
                    valueRange = WhatSoundedSettings.MIN_LEVEL.toFloat()..WhatSoundedSettings.MAX_LEVEL.toFloat(),
                    steps = WhatSoundedSettings.MAX_LEVEL - WhatSoundedSettings.MIN_LEVEL - 1
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Авто-сложность")
                        Text(
                            text = "Менять уровень по последним 10 заданиям (≥8: +1, ≤4: −1)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = wsSettings.autoDifficulty,
                        onCheckedChange = { enabled ->
                            onUpdateWhatSounded(wsSettings.copy(autoDifficulty = enabled))
                        }
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onOpenWhatSoundedSettings,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Подробные настройки «Что звучало?»")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onLaunchWhatSounded,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Запустить «Что звучало?»")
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
                        Text("Биометрия")
                        Text(
                            text = "Использовать биометрию устройства для разблокировки",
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

        // Remote control (Firebase)
        RemoteControlCard(
            authUser = remoteAuthUser,
            syncStatus = remoteSyncStatus,
            deviceId = settings.deviceId,
            deviceName = settings.deviceName,
            onSignIn = onRemoteSignIn,
            onSignUp = onRemoteSignUp,
            onSignOut = onRemoteSignOut,
            onSaveDeviceName = onSaveDeviceName,
            onSyncNow = onRemoteSyncNow
        )

        // App info
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (BuildConfig.DEBUG) "App Lock DEV" else "App Lock",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${BuildConfig.APPLICATION_ID} • v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DevBadge()
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val statusText = when (updateState) {
                        is AppUpdateState.Checking -> "Проверяем обновления..."
                        is AppUpdateState.UpToDate -> "Установлена последняя версия"
                        is AppUpdateState.Available -> "Доступна версия ${updateState.info.versionName}"
                        is AppUpdateState.Downloading -> "Скачивание ${updateState.info.versionName}..."
                        else -> null
                    }
                    if (statusText != null) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    OutlinedButton(
                        onClick = onCheckForUpdates,
                        enabled = updateState !is AppUpdateState.Checking &&
                            updateState !is AppUpdateState.Downloading
                    ) {
                        Text("Проверить обновления")
                    }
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
