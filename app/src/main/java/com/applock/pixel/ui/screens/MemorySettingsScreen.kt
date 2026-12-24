package com.applock.pixel.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.applock.pixel.data.MemorySettings
import com.applock.pixel.domain.MemoryGameState

@Composable
fun MemorySettingsScreen(
    settings: MemorySettings,
    onUpdate: (MemorySettings) -> Unit,
    onBack: () -> Unit
) {
    val safe = settings.sanitized()
    val totalCards = safe.columns * safe.rows
    val pairs = totalCards / 2
    val hasGift = totalCards % 2 != 0

    GameSettingsScaffold(
        title = "Настройки Мемо",
        onBack = onBack,
        onResetDefaults = { onUpdate(MemorySettings()) }
    ) {
        SettingsSectionCard(
            title = "Размер поля",
            subtitle = "Поле ${safe.columns}×${safe.rows}: $pairs пар${if (hasGift) " + 1 подарок 🎁" else ""}"
        ) {
            IntSliderSetting(
                label = "Столбцы",
                value = safe.columns,
                range = MemoryGameState.MIN_COLUMNS..MemoryGameState.MAX_COLUMNS,
                onValueChange = { onUpdate(safe.copy(columns = it)) }
            )
            IntSliderSetting(
                label = "Строки",
                value = safe.rows,
                range = MemoryGameState.MIN_ROWS..MemoryGameState.MAX_ROWS,
                onValueChange = { onUpdate(safe.copy(rows = it)) }
            )
            if (hasGift) {
                Text(
                    text = "При нечётном количестве карточек под одной из них будет подарок 🎁.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        SettingsSectionCard(
            title = "Время и задержки",
            subtitle = "Управление темпом игры и предпросмотром карточек"
        ) {
            IntSliderSetting(
                label = "Предпросмотр всех карточек в начале",
                value = safe.previewSeconds,
                range = MemorySettings.MIN_PREVIEW_SECONDS..MemorySettings.MAX_PREVIEW_SECONDS,
                unit = if (safe.previewSeconds == 0) "(выкл.)" else "с",
                onValueChange = { onUpdate(safe.copy(previewSeconds = it)) }
            )
            MsSliderSetting(
                label = "Показ несовпавшей пары",
                valueMs = safe.mismatchDelayMs,
                minMs = MemorySettings.MIN_MISMATCH_DELAY_MS,
                maxMs = MemorySettings.MAX_MISMATCH_DELAY_MS,
                stepMs = 50L,
                onValueChange = { onUpdate(safe.copy(mismatchDelayMs = it)) }
            )
            MsSliderSetting(
                label = "Задержка после победы",
                valueMs = safe.completionDelayMs,
                minMs = MemorySettings.MIN_COMPLETION_DELAY_MS,
                maxMs = MemorySettings.MAX_COMPLETION_DELAY_MS,
                stepMs = 50L,
                onValueChange = { onUpdate(safe.copy(completionDelayMs = it)) }
            )
        }

        SettingsSectionCard(
            title = "Категории картинок",
            subtitle = "Минимум одна категория. Если пар больше, чем картинок в выбранных категориях, недостающие добавятся из остальных."
        ) {
            EmojiCategoryChips(
                selectedCategories = safe.enabledCategories,
                onToggle = { category -> onUpdate(safe.toggleCategory(category)) }
            )
        }
    }
}
