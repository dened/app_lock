package com.applock.pixel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.applock.pixel.data.WhatSoundedSettings
import com.applock.pixel.domain.SoundCatalog
import com.applock.pixel.domain.WhatSoundedEngine

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhatSoundedSettingsScreen(
    settings: WhatSoundedSettings,
    onUpdate: (WhatSoundedSettings) -> Unit,
    onBack: () -> Unit
) {
    val safe = settings.sanitized()
    val currentConfig = WhatSoundedEngine.effectiveConfig(safe, safe.currentLevel)

    GameSettingsScaffold(
        title = "Настройки «Что звучало?»",
        onBack = onBack,
        onResetDefaults = { onUpdate(WhatSoundedSettings()) }
    ) {
        SettingsSectionCard(
            title = "Основные параметры",
            subtitle = "Уровень: ${safe.currentLevel}/${safe.maxLevel} • Звёзд: ${safe.requiredStars}"
        ) {
            SwitchSettingRow(
                title = "Игра включена",
                checked = safe.enabled,
                onCheckedChange = { onUpdate(safe.copy(enabled = it)) }
            )
            IntSliderSetting(
                label = "Звёзд для разблокировки",
                value = safe.requiredStars,
                range = WhatSoundedSettings.MIN_REQUIRED_STARS..WhatSoundedSettings.MAX_REQUIRED_STARS,
                onValueChange = { onUpdate(safe.copy(requiredStars = it)) }
            )
            IntSliderSetting(
                label = "Текущий уровень",
                value = safe.currentLevel,
                range = WhatSoundedSettings.MIN_LEVEL..safe.maxLevel,
                onValueChange = {
                    onUpdate(
                        safe.copy(
                            currentLevel = it,
                            difficultyChangedAt = System.currentTimeMillis()
                        )
                    )
                }
            )
            IntSliderSetting(
                label = "Максимальный уровень",
                value = safe.maxLevel,
                range = WhatSoundedSettings.MIN_LEVEL..WhatSoundedSettings.MAX_LEVEL,
                onValueChange = { newMax ->
                    onUpdate(
                        safe.copy(
                            maxLevel = newMax,
                            currentLevel = safe.currentLevel.coerceAtMost(newMax)
                        )
                    )
                }
            )
            SwitchSettingRow(
                title = "Авто-сложность",
                subtitle = "Менять уровень по последним 10 заданиям (≥8: +1, ≤4: −1)",
                checked = safe.autoDifficulty,
                onCheckedChange = { onUpdate(safe.copy(autoDifficulty = it)) }
            )
            SwitchSettingRow(
                title = "Показывать первую подсказку",
                subtitle = if (safe.hintShown) "Подсказка уже была показана" else "Будет показана при следующем запуске",
                checked = !safe.hintShown,
                onCheckedChange = { show -> onUpdate(safe.copy(hintShown = !show)) }
            )
        }

        SettingsSectionCard(
            title = "Ручная сложность",
            subtitle = if (safe.useCustomDifficulty) {
                "Активна: ${currentConfig.soundCount} зв. из ${currentConfig.choiceCount} вариантов" +
                    if (currentConfig.sameGroup) " (одна группа)" else ""
            } else {
                "Сейчас используется таблица уровней (${currentConfig.soundCount} зв., ${currentConfig.choiceCount} вар.)"
            }
        ) {
            SwitchSettingRow(
                title = "Свои параметры вместо уровней",
                subtitle = "Полный контроль над количеством звуков и карточек",
                checked = safe.useCustomDifficulty,
                onCheckedChange = { onUpdate(safe.copy(useCustomDifficulty = it)) }
            )
            if (safe.useCustomDifficulty) {
                IntSliderSetting(
                    label = "Карточек для выбора",
                    value = safe.customChoiceCount,
                    range = WhatSoundedSettings.MIN_CHOICE_COUNT..WhatSoundedSettings.MAX_CHOICE_COUNT,
                    onValueChange = { newChoice ->
                        onUpdate(
                            safe.copy(
                                customChoiceCount = newChoice,
                                customSoundCount = safe.customSoundCount.coerceAtMost(
                                    newChoice.coerceAtMost(WhatSoundedSettings.MAX_SOUND_COUNT)
                                )
                            )
                        )
                    }
                )
                IntSliderSetting(
                    label = "Звуков подряд (цель)",
                    value = safe.customSoundCount,
                    range = WhatSoundedSettings.MIN_SOUND_COUNT..safe.customChoiceCount.coerceAtMost(WhatSoundedSettings.MAX_SOUND_COUNT),
                    onValueChange = { onUpdate(safe.copy(customSoundCount = it)) }
                )
                SwitchSettingRow(
                    title = "Похожие звуки (одна категория)",
                    subtitle = "Усложняет выбор, подбирая звуки из одной группы",
                    checked = safe.customSameGroup,
                    onCheckedChange = { onUpdate(safe.copy(customSameGroup = it)) }
                )
            }
        }

        SettingsSectionCard(
            title = "Категории звуков",
            subtitle = "Если в выбранных категориях недостаточно звуков для уровня, используются все категории."
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SoundCatalog.groups.forEach { group ->
                    val selected = group in safe.enabledGroups
                    val canToggleOff = !selected || safe.enabledGroups.size > 1
                    FilterChip(
                        selected = selected,
                        enabled = canToggleOff,
                        onClick = { if (canToggleOff) onUpdate(safe.toggleGroup(group)) },
                        label = { Text(soundGroupDisplayName(group)) }
                    )
                }
            }
            Text(
                text = "Доступно звуков в выбранных группах: ${SoundCatalog.items.count { it.group in safe.enabledGroups }}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SettingsSectionCard(
            title = "Тайминги и статистика",
            subtitle = "Паузы воспроизведения и порог определения угадывания"
        ) {
            MsSliderSetting(
                label = "Пауза перед воспроизведением",
                valueMs = safe.initialListenDelayMs,
                minMs = WhatSoundedSettings.MIN_DELAY_MS,
                maxMs = WhatSoundedSettings.MAX_DELAY_MS,
                stepMs = 50L,
                onValueChange = { onUpdate(safe.copy(initialListenDelayMs = it)) }
            )
            MsSliderSetting(
                label = "Пауза между звуками",
                valueMs = safe.soundGapMs,
                minMs = WhatSoundedSettings.MIN_GAP_MS,
                maxMs = WhatSoundedSettings.MAX_GAP_MS,
                stepMs = 50L,
                onValueChange = { onUpdate(safe.copy(soundGapMs = it)) }
            )
            MsSliderSetting(
                label = "Показ при верном ответе",
                valueMs = safe.correctDisplayMs,
                minMs = WhatSoundedSettings.MIN_DISPLAY_MS,
                maxMs = WhatSoundedSettings.MAX_DISPLAY_MS,
                stepMs = 50L,
                onValueChange = { onUpdate(safe.copy(correctDisplayMs = it)) }
            )
            MsSliderSetting(
                label = "Показ при ошибке",
                valueMs = safe.wrongDisplayMs,
                minMs = WhatSoundedSettings.MIN_WRONG_DISPLAY_MS,
                maxMs = WhatSoundedSettings.MAX_WRONG_DISPLAY_MS,
                stepMs = 100L,
                onValueChange = { onUpdate(safe.copy(wrongDisplayMs = it)) }
            )
            MsSliderSetting(
                label = "Порог угадывания (статистика)",
                valueMs = safe.guessThresholdMs,
                minMs = 0L,
                maxMs = WhatSoundedSettings.MAX_GUESS_THRESHOLD_MS,
                stepMs = 100L,
                onValueChange = { onUpdate(safe.copy(guessThresholdMs = it)) }
            )
        }
    }
}

private fun soundGroupDisplayName(group: String): String = when (group) {
    "animals" -> "🐾 Животные"
    "transport" -> "🚗 Транспорт"
    "household" -> "🏠 Бытовые"
    "nature" -> "🌧️ Природа"
    "instruments" -> "🥁 Инструменты"
    else -> group
}
