package com.applock.pixel.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.applock.pixel.data.MathChallengeSettings
import com.applock.pixel.domain.MathProblemType
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MathSettingsScreen(
    settings: MathChallengeSettings,
    onUpdate: (MathChallengeSettings) -> Unit,
    onBack: () -> Unit
) {
    val safe = settings.sanitized()

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Top
                ),
                title = { Text("Настройки математики") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { onUpdate(MathChallengeSettings()) }) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = "Сбросить по умолчанию"
                        )
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // General
                Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Общие настройки",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Примеров для разблокировки: ${safe.requiredCount} (от 1 до 5)")
                    Slider(
                        value = safe.requiredCount.toFloat(),
                        onValueChange = {
                            onUpdate(
                                safe.copy(
                                    requiredCount = it.roundToInt().coerceIn(
                                        MathChallengeSettings.MIN_REQUIRED,
                                        MathChallengeSettings.MAX_REQUIRED
                                    )
                                )
                            )
                        },
                        valueRange = 1f..5f,
                        steps = 3
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    SwitchSettingRow(
                        title = "Адаптивный подбор примеров",
                        subtitle = "Чаще давать новые примеры и примеры с ошибками (интервальное повторение)",
                        checked = safe.adaptiveEnabled,
                        onCheckedChange = { onUpdate(safe.copy(adaptiveEnabled = it)) }
                    )
                }
            }

            // Weights when multiple types are enabled
            if (safe.enabledTypes.size > 1) {
                SettingsSectionCard(
                    title = "Частота типов примеров (веса)",
                    subtitle = "Определяет, как часто выпадает каждый включённый тип"
                ) {
                    if (MathProblemType.ADDITION in safe.enabledTypes) {
                        IntSliderSetting(
                            label = "Вес сложения",
                            value = safe.additionWeight,
                            range = MathChallengeSettings.MIN_WEIGHT..MathChallengeSettings.MAX_WEIGHT,
                            onValueChange = { onUpdate(safe.copy(additionWeight = it)) }
                        )
                    }
                    if (MathProblemType.DOUBLING in safe.enabledTypes) {
                        IntSliderSetting(
                            label = "Вес удвоения",
                            value = safe.doublingWeight,
                            range = MathChallengeSettings.MIN_WEIGHT..MathChallengeSettings.MAX_WEIGHT,
                            onValueChange = { onUpdate(safe.copy(doublingWeight = it)) }
                        )
                    }
                    if (MathProblemType.MISSING_ADDEND in safe.enabledTypes) {
                        IntSliderSetting(
                            label = "Вес пропущенного слагаемого",
                            value = safe.missingAddendWeight,
                            range = MathChallengeSettings.MIN_WEIGHT..MathChallengeSettings.MAX_WEIGHT,
                            onValueChange = { onUpdate(safe.copy(missingAddendWeight = it)) }
                        )
                    }
                }
            }

            // Exercise types checkboxes
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Типы упражнений",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Выберите один, два или все три типа. Нельзя отключить последний.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    MathTypeCheckboxRow(
                        title = "Сложение (ADDITION)",
                        subtitle = "Например: 3 + 4 = ?",
                        checked = MathProblemType.ADDITION in safe.enabledTypes,
                        enabled = MathProblemType.ADDITION !in safe.enabledTypes || safe.enabledTypes.size > 1,
                        onToggle = {
                            onUpdate(toggleType(safe, MathProblemType.ADDITION))
                        }
                    )
                    MathTypeCheckboxRow(
                        title = "Удвоение (DOUBLING)",
                        subtitle = "Например: 6 + 6 = ? или 4 + 4 + 4 = ?",
                        checked = MathProblemType.DOUBLING in safe.enabledTypes,
                        enabled = MathProblemType.DOUBLING !in safe.enabledTypes || safe.enabledTypes.size > 1,
                        onToggle = {
                            onUpdate(toggleType(safe, MathProblemType.DOUBLING))
                        }
                    )
                    MathTypeCheckboxRow(
                        title = "Пропущенное слагаемое (MISSING_ADDEND)",
                        subtitle = "Например: 3 + ? = 10",
                        checked = MathProblemType.MISSING_ADDEND in safe.enabledTypes,
                        enabled = MathProblemType.MISSING_ADDEND !in safe.enabledTypes || safe.enabledTypes.size > 1,
                        onToggle = {
                            onUpdate(toggleType(safe, MathProblemType.MISSING_ADDEND))
                        }
                    )
                }
            }

            // ADDITION settings
            if (MathProblemType.ADDITION in safe.enabledTypes) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Настройки сложения (ADDITION)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Text("Количество слагаемых: ${safe.additionAddendCount}")
                        Slider(
                            value = safe.additionAddendCount.toFloat(),
                            onValueChange = {
                                onUpdate(
                                    safe.copy(
                                        additionAddendCount = it.roundToInt().coerceIn(
                                            MathChallengeSettings.MIN_ADDENDS,
                                            MathChallengeSettings.MAX_ADDENDS
                                        )
                                    )
                                )
                            },
                            valueRange = 2f..5f,
                            steps = 2
                        )

                        Spacer(modifier = Modifier.height(4.dp))
                        val preview = (0 until safe.additionAddendCount)
                            .joinToString(" + ") { index ->
                                formatNumberSet(safe.additionOptionsForSlot(index))
                            }
                        Text(
                            text = "Формат: ($preview) = ?",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )

                        if (safe.additionAddendCount == 2) {
                            Spacer(modifier = Modifier.height(6.dp))
                            SwitchSettingRow(
                                title = "Разрешить одинаковые слагаемые",
                                subtitle = "Например: 4 + 4 = ? в обычном сложении",
                                checked = safe.allowDoublesInAddition,
                                onCheckedChange = { onUpdate(safe.copy(allowDoublesInAddition = it)) }
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        for (slotIndex in 0 until safe.additionAddendCount) {
                            if (slotIndex > 0) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            }
                            AddendSlotEditor(
                                slotNumber = slotIndex + 1,
                                selectedNumbers = safe.additionOptionsForSlot(slotIndex),
                                initiallyExpanded = slotIndex < 2,
                                onSelectionChanged = { values ->
                                    onUpdate(safe.withAdditionSlot(slotIndex, values))
                                }
                            )
                        }
                    }
                }
            }

            // DOUBLING settings
            if (MathProblemType.DOUBLING in safe.enabledTypes) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Настройки удвоения (DOUBLING)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        var doublingMaxSliderValue by remember(safe.doublingMaxNumber) {
                            mutableFloatStateOf(safe.doublingMaxNumber.toFloat())
                        }
                        val displayedDoublingMax = doublingMaxSliderValue.roundToInt().coerceIn(
                            MathChallengeSettings.MIN_DOUBLING_MAX,
                            MathChallengeSettings.MAX_DOUBLING_MAX
                        )
                        Text("Максимальное число: $displayedDoublingMax")
                        Slider(
                            value = doublingMaxSliderValue,
                            onValueChange = { doublingMaxSliderValue = it },
                            onValueChangeFinished = {
                                onUpdate(
                                    safe.copy(
                                        doublingMaxNumber = doublingMaxSliderValue.roundToInt().coerceIn(
                                            MathChallengeSettings.MIN_DOUBLING_MAX,
                                            MathChallengeSettings.MAX_DOUBLING_MAX
                                        )
                                    )
                                )
                            },
                            valueRange = 2f..50f
                        )

                        Text("Количество слагаемых: ${safe.doublingAddendCount}")
                        Slider(
                            value = safe.doublingAddendCount.toFloat(),
                            onValueChange = {
                                onUpdate(
                                    safe.copy(
                                        doublingAddendCount = it.roundToInt().coerceIn(
                                            MathChallengeSettings.MIN_ADDENDS,
                                            MathChallengeSettings.MAX_ADDENDS
                                        )
                                    )
                                )
                            },
                            valueRange = 2f..5f,
                            steps = 2
                        )

                        val exampleNum = safe.doublingMaxNumber.coerceAtMost(4)
                        val exampleExpr = List(safe.doublingAddendCount) { exampleNum }.joinToString(" + ")
                        Text(
                            text = "Числа от 1 до ${safe.doublingMaxNumber}. Пример: $exampleExpr = ?",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // MISSING_ADDEND settings
            if (MathProblemType.MISSING_ADDEND in safe.enabledTypes) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Пропущенное слагаемое (MISSING_ADDEND)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Text("Количество слагаемых: ${safe.missingAddendCount}")
                        Slider(
                            value = safe.missingAddendCount.toFloat(),
                            onValueChange = {
                                val nextCount = it.roundToInt().coerceIn(
                                    MathChallengeSettings.MIN_ADDENDS,
                                    MathChallengeSettings.MAX_ADDENDS
                                )
                                val nextPositions = safe.missingAddendPositions
                                    .filter { pos -> pos < nextCount }
                                    .toSet()
                                    .ifEmpty { (0 until nextCount).toSet() }
                                onUpdate(
                                    safe.copy(
                                        missingAddendCount = nextCount,
                                        missingAddendPositions = nextPositions
                                    )
                                )
                            },
                            valueRange = 2f..5f,
                            steps = 2
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Где может быть знак вопроса (?):",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for (pos in 0 until safe.missingAddendCount) {
                                val selected = pos in safe.missingAddendPositions
                                val canToggleOff = !selected || safe.missingAddendPositions.size > 1
                                FilterChip(
                                    selected = selected,
                                    enabled = canToggleOff,
                                    onClick = {
                                        if (canToggleOff) {
                                            val updated = if (selected) {
                                                safe.missingAddendPositions - pos
                                            } else {
                                                safe.missingAddendPositions + pos
                                            }
                                            onUpdate(safe.copy(missingAddendPositions = updated))
                                        }
                                    },
                                    label = { Text("${pos + 1}-е слагаемое") }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        for (slotIndex in 0 until safe.missingAddendCount) {
                            if (slotIndex > 0) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            }
                            AddendSlotEditor(
                                slotNumber = slotIndex + 1,
                                selectedNumbers = safe.missingOptionsForSlot(slotIndex),
                                initiallyExpanded = slotIndex < 2,
                                onSelectionChanged = { values ->
                                    onUpdate(safe.withMissingSlot(slotIndex, values))
                                }
                            )
                        }
                    }
                }
            }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun MathTypeCheckboxRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onToggle)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            enabled = enabled,
            onCheckedChange = { if (enabled) onToggle() }
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddendSlotEditor(
    slotNumber: Int,
    selectedNumbers: Set<Int>,
    initiallyExpanded: Boolean,
    onSelectionChanged: (Set<Int>) -> Unit
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Слагаемое $slotNumber",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Числа: ${formatNumberSet(selectedNumbers)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (expanded) "Свернуть" else "Развернуть"
            )
        }

        if (expanded) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                TextButton(onClick = { onSelectionChanged(setOf(1)) }) {
                    Text("Только 1")
                }
                TextButton(onClick = { onSelectionChanged((1..7).toSet()) }) {
                    Text("1–7")
                }
                TextButton(onClick = { onSelectionChanged((1..9).toSet()) }) {
                    Text("1–9")
                }
                TextButton(onClick = { onSelectionChanged((1..10).toSet()) }) {
                    Text("1–10")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                for (num in 1..MathChallengeSettings.MAX_SELECTABLE_NUMBER) {
                    val isSelected = num in selectedNumbers
                    val canToggleOff = !isSelected || selectedNumbers.size > 1
                    FilterChip(
                        selected = isSelected,
                        enabled = canToggleOff,
                        onClick = {
                            if (canToggleOff) {
                                val next = if (isSelected) {
                                    selectedNumbers - num
                                } else {
                                    selectedNumbers + num
                                }
                                onSelectionChanged(next)
                            }
                        },
                        label = { Text(num.toString()) }
                    )
                }
            }
        }
    }
}

private fun toggleType(
    settings: MathChallengeSettings,
    type: MathProblemType
): MathChallengeSettings {
    val current = settings.enabledTypes
    if (type in current && current.size <= 1) return settings
    val updated = if (type in current) current - type else current + type
    return settings.copy(enabledTypes = updated)
}

internal fun formatNumberSet(numbers: Set<Int>): String {
    if (numbers.isEmpty()) return "—"
    val sorted = numbers.sorted()
    val ranges = mutableListOf<String>()
    var start = sorted[0]
    var prev = sorted[0]
    for (i in 1 until sorted.size) {
        val curr = sorted[i]
        if (curr == prev + 1) {
            prev = curr
        } else {
            ranges.add(if (start == prev) "$start" else "$start–$prev")
            start = curr
            prev = curr
        }
    }
    ranges.add(if (start == prev) "$start" else "$start–$prev")
    return ranges.joinToString(", ")
}
