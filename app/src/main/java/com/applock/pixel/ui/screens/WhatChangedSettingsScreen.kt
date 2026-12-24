package com.applock.pixel.ui.screens

import androidx.compose.runtime.Composable
import com.applock.pixel.data.WhatChangedSettings
import com.applock.pixel.domain.WhatChangedTaskType

@Composable
fun WhatChangedSettingsScreen(
    settings: WhatChangedSettings,
    onUpdate: (WhatChangedSettings) -> Unit,
    onBack: () -> Unit
) {
    val safe = settings.sanitized()

    GameSettingsScaffold(
        title = "Настройки «Что изменилось?»",
        onBack = onBack,
        onResetDefaults = { onUpdate(WhatChangedSettings()) }
    ) {
        SettingsSectionCard(
            title = "Основные параметры",
            subtitle = "Предметов: ${safe.itemCount} • Запоминание: ${safe.memorizeSeconds} с • Звёзд: ${safe.requiredStars}"
        ) {
            IntSliderSetting(
                label = "Предметов на экране",
                value = safe.itemCount,
                range = WhatChangedSettings.MIN_ITEM_COUNT..WhatChangedSettings.MAX_ITEM_COUNT,
                onValueChange = { onUpdate(safe.copy(itemCount = it)) }
            )
            IntSliderSetting(
                label = "Время на запоминание",
                value = safe.memorizeSeconds,
                range = WhatChangedSettings.MIN_MEMORIZE_SECONDS..WhatChangedSettings.MAX_MEMORIZE_SECONDS,
                unit = "с",
                onValueChange = { onUpdate(safe.copy(memorizeSeconds = it)) }
            )
            IntSliderSetting(
                label = "Звёзд для разблокировки",
                value = safe.requiredStars,
                range = WhatChangedSettings.MIN_REQUIRED_STARS..WhatChangedSettings.MAX_REQUIRED_STARS,
                onValueChange = { onUpdate(safe.copy(requiredStars = it)) }
            )
            IntSliderSetting(
                label = "Вариантов ответа («Пропало»)",
                value = safe.missingOptionsCount,
                range = WhatChangedSettings.MIN_MISSING_OPTIONS_COUNT..WhatChangedSettings.MAX_MISSING_OPTIONS_COUNT,
                onValueChange = { onUpdate(safe.copy(missingOptionsCount = it)) }
            )
        }

        SettingsSectionCard(
            title = "Типы заданий",
            subtitle = "Выберите минимум один тип"
        ) {
            listOf(
                WhatChangedTaskType.MISSING to "❓ Пропало",
                WhatChangedTaskType.SWAPPED to "🔄 Поменялось местами",
                WhatChangedTaskType.REPLACED to "✨ Заменили"
            ).forEach { (taskType, label) ->
                val checked = taskType in safe.enabledTypes
                val canToggleOff = !checked || safe.enabledTypes.size > 1
                CheckboxSettingRow(
                    label = label,
                    checked = checked,
                    enabled = canToggleOff,
                    onToggle = { onUpdate(safe.toggleTaskType(taskType)) }
                )
            }
            SwitchSettingRow(
                title = "Не повторять тип 3 раза подряд",
                subtitle = "Чередовать задания, если включено несколько типов",
                checked = safe.avoidSameTypeStreak,
                onCheckedChange = { onUpdate(safe.copy(avoidSameTypeStreak = it)) }
            )
        }

        SettingsSectionCard(
            title = "Категории предметов",
            subtitle = "Если в выбранных категориях не хватает разных предметов, используются все категории."
        ) {
            EmojiCategoryChips(
                selectedCategories = safe.enabledCategories,
                onToggle = { category -> onUpdate(safe.toggleCategory(category)) }
            )
        }

        SettingsSectionCard(
            title = "Тайминги и статистика",
            subtitle = "Длительность анимаций и порог определения угадывания"
        ) {
            MsSliderSetting(
                label = "Длительность занавеса",
                valueMs = safe.curtainDurationMs,
                minMs = WhatChangedSettings.MIN_CURTAIN_DURATION_MS,
                maxMs = WhatChangedSettings.MAX_CURTAIN_DURATION_MS,
                stepMs = 100L,
                onValueChange = { onUpdate(safe.copy(curtainDurationMs = it)) }
            )
            MsSliderSetting(
                label = "Показ правильного ответа",
                valueMs = safe.correctDisplayMs,
                minMs = WhatChangedSettings.MIN_CORRECT_DISPLAY_MS,
                maxMs = WhatChangedSettings.MAX_CORRECT_DISPLAY_MS,
                stepMs = 50L,
                onValueChange = { onUpdate(safe.copy(correctDisplayMs = it)) }
            )
            MsSliderSetting(
                label = "Показ ошибки",
                valueMs = safe.wrongDisplayMs,
                minMs = WhatChangedSettings.MIN_WRONG_DISPLAY_MS,
                maxMs = WhatChangedSettings.MAX_WRONG_DISPLAY_MS,
                stepMs = 100L,
                onValueChange = { onUpdate(safe.copy(wrongDisplayMs = it)) }
            )
            MsSliderSetting(
                label = "Порог угадывания (статистика)",
                valueMs = safe.guessThresholdMs,
                minMs = 0L,
                maxMs = WhatChangedSettings.MAX_GUESS_THRESHOLD_MS,
                stepMs = 100L,
                onValueChange = { onUpdate(safe.copy(guessThresholdMs = it)) }
            )
        }
    }
}
