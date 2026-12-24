package com.applock.pixel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.applock.pixel.data.MusicalAnimalsSettings
import com.applock.pixel.domain.AnimalCatalog

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MusicalAnimalsSettingsScreen(
    settings: MusicalAnimalsSettings,
    onUpdate: (MusicalAnimalsSettings) -> Unit,
    onBack: () -> Unit
) {
    val safe = settings.sanitized()
    val maxBoardAnimals = safe.enabledAnimalIds.size.coerceIn(
        MusicalAnimalsSettings.MIN_ANIMAL_COUNT,
        MusicalAnimalsSettings.MAX_ANIMAL_COUNT
    )

    GameSettingsScaffold(
        title = "Настройки «Музыкальные животные»",
        onBack = onBack,
        onResetDefaults = { onUpdate(MusicalAnimalsSettings()) }
    ) {
        SettingsSectionCard(
            title = "Основные параметры",
            subtitle = "Цепочка: ${safe.sequenceLength} • Животных: ${safe.animalCount} • Звёзд: ${safe.requiredStars}"
        ) {
            IntSliderSetting(
                label = "Звуков в цепочке",
                value = safe.sequenceLength,
                range = MusicalAnimalsSettings.MIN_SEQUENCE_LENGTH..MusicalAnimalsSettings.MAX_SEQUENCE_LENGTH,
                onValueChange = { onUpdate(safe.copy(sequenceLength = it)) }
            )
            IntSliderSetting(
                label = "Животных на экране",
                value = safe.animalCount.coerceAtMost(maxBoardAnimals),
                range = MusicalAnimalsSettings.MIN_ANIMAL_COUNT..maxBoardAnimals,
                onValueChange = { onUpdate(safe.copy(animalCount = it)) }
            )
            IntSliderSetting(
                label = "Звёзд для разблокировки",
                value = safe.requiredStars,
                range = MusicalAnimalsSettings.MIN_REQUIRED_STARS..MusicalAnimalsSettings.MAX_REQUIRED_STARS,
                onValueChange = { onUpdate(safe.copy(requiredStars = it)) }
            )
            SwitchSettingRow(
                title = "Подсветка при показе",
                subtitle = "Подпрыгивать и подсвечивать животное, когда оно звучит",
                checked = safe.highlightOnShow,
                onCheckedChange = { onUpdate(safe.copy(highlightOnShow = it)) }
            )
        }

        SettingsSectionCard(
            title = "Животные в наборе",
            subtitle = "Выберите минимум ${MusicalAnimalsSettings.MIN_ANIMAL_COUNT} животных"
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AnimalCatalog.items.forEach { animal ->
                    val selected = animal.id in safe.enabledAnimalIds
                    val canToggleOff = !selected || safe.enabledAnimalIds.size > MusicalAnimalsSettings.MIN_ANIMAL_COUNT
                    FilterChip(
                        selected = selected,
                        enabled = canToggleOff,
                        onClick = { if (canToggleOff) onUpdate(safe.toggleAnimal(animal.id)) },
                        label = { Text(animal.displayName) }
                    )
                }
            }
        }

        SettingsSectionCard(
            title = "Правила цепочки и ошибок"
        ) {
            IntSliderSetting(
                label = "Максимум одного животного подряд",
                value = safe.maxConsecutiveSameAnimal,
                range = MusicalAnimalsSettings.MIN_CONSECUTIVE_SAME..MusicalAnimalsSettings.MAX_CONSECUTIVE_SAME,
                onValueChange = { onUpdate(safe.copy(maxConsecutiveSameAnimal = it)) }
            )
            IntSliderSetting(
                label = "Ошибок до новой цепочки",
                value = safe.maxErrorsBeforeNewSequence,
                range = MusicalAnimalsSettings.MIN_ERRORS_BEFORE_NEW..MusicalAnimalsSettings.MAX_ERRORS_BEFORE_NEW,
                onValueChange = { onUpdate(safe.copy(maxErrorsBeforeNewSequence = it)) }
            )
        }

        SettingsSectionCard(
            title = "Тайминги и статистика",
            subtitle = "Паузы воспроизведения и длительность реакций"
        ) {
            MsSliderSetting(
                label = "Пауза перед началом показа",
                valueMs = safe.initialShowDelayMs,
                minMs = MusicalAnimalsSettings.MIN_DELAY_MS,
                maxMs = MusicalAnimalsSettings.MAX_DELAY_MS,
                stepMs = 50L,
                onValueChange = { onUpdate(safe.copy(initialShowDelayMs = it)) }
            )
            MsSliderSetting(
                label = "Пауза между звуками",
                valueMs = safe.showGapMs,
                minMs = MusicalAnimalsSettings.MIN_GAP_MS,
                maxMs = MusicalAnimalsSettings.MAX_GAP_MS,
                stepMs = 50L,
                onValueChange = { onUpdate(safe.copy(showGapMs = it)) }
            )
            MsSliderSetting(
                label = "Показ при верном ответе",
                valueMs = safe.correctDisplayMs,
                minMs = MusicalAnimalsSettings.MIN_DISPLAY_MS,
                maxMs = MusicalAnimalsSettings.MAX_DISPLAY_MS,
                stepMs = 50L,
                onValueChange = { onUpdate(safe.copy(correctDisplayMs = it)) }
            )
            MsSliderSetting(
                label = "Пауза перед повтором после ошибки",
                valueMs = safe.retryShowDelayMs,
                minMs = MusicalAnimalsSettings.MIN_DELAY_MS,
                maxMs = MusicalAnimalsSettings.MAX_DELAY_MS,
                stepMs = 50L,
                onValueChange = { onUpdate(safe.copy(retryShowDelayMs = it)) }
            )
            MsSliderSetting(
                label = "Показ перед новой цепочкой",
                valueMs = safe.wrongNewDisplayMs,
                minMs = MusicalAnimalsSettings.MIN_DISPLAY_MS,
                maxMs = MusicalAnimalsSettings.MAX_DISPLAY_MS,
                stepMs = 50L,
                onValueChange = { onUpdate(safe.copy(wrongNewDisplayMs = it)) }
            )
            MsSliderSetting(
                label = "Длительность празднования победы",
                valueMs = safe.celebrationDisplayMs,
                minMs = MusicalAnimalsSettings.MIN_CELEBRATION_MS,
                maxMs = MusicalAnimalsSettings.MAX_CELEBRATION_MS,
                stepMs = 100L,
                onValueChange = { onUpdate(safe.copy(celebrationDisplayMs = it)) }
            )
            MsSliderSetting(
                label = "Порог угадывания (статистика)",
                valueMs = safe.guessThresholdMs,
                minMs = 0L,
                maxMs = MusicalAnimalsSettings.MAX_GUESS_THRESHOLD_MS,
                stepMs = 100L,
                onValueChange = { onUpdate(safe.copy(guessThresholdMs = it)) }
            )
        }
    }
}
