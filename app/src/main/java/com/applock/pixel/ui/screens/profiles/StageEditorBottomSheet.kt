package com.applock.pixel.ui.screens.profiles

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.applock.pixel.data.ChallengeRegistry
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.domain.profile.GameSelector
import com.applock.pixel.domain.profile.GameSelectorPicker
import com.applock.pixel.domain.profile.LockStage
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StageEditorBottomSheet(
    stage: LockStage,
    isSimpleMode: Boolean,
    canDelete: Boolean,
    playableTypes: List<ChallengeType> = ChallengeRegistry.playable,
    onDismiss: () -> Unit,
    onSave: (LockStage) -> Unit,
    onDelete: () -> Unit
) {
    val safePlayable = if (playableTypes.isNotEmpty()) playableTypes else listOf(ChallengeType.MATH)

    var intervalMinutes by remember(stage.id) { mutableIntStateOf(stage.intervalMinutes) }
    var repeatCount by remember(stage.id) {
        mutableIntStateOf(if (isSimpleMode) LockStage.INFINITE_REPEAT else stage.repeatCount)
    }
    var useWeighted by remember(stage.id) {
        mutableStateOf(stage.gameSelector is GameSelector.Weighted)
    }
    var fixedGame by remember(stage.id) {
        val initial = (stage.gameSelector as? GameSelector.Fixed)?.challengeType
        mutableStateOf(if (initial != null && initial in safePlayable) initial else safePlayable.first())
    }
    var weights by remember(stage.id) {
        val initial = (stage.gameSelector as? GameSelector.Weighted)?.weights
        val map = if (initial != null && initial.values.sum() > 0) {
            val base = safePlayable.associateWith { (initial[it] ?: 0).coerceAtLeast(0) }
            val sum = base.values.sum()
            if (sum > 0) {
                var acc = 0
                safePlayable.mapIndexed { idx, type ->
                    val pct = if (idx == safePlayable.lastIndex) {
                        100 - acc
                    } else {
                        ((base.getValue(type).toLong() * 100) / sum).toInt().also { acc += it }
                    }
                    type to pct
                }.toMap()
            } else {
                equalWeights(safePlayable)
            }
        } else {
            equalWeights(safePlayable)
        }
        mutableStateOf(map)
    }

    val totalWeight = weights.values.sum()
    val isValid = intervalMinutes in LockStage.MIN_INTERVAL_MINUTES..LockStage.MAX_INTERVAL_MINUTES &&
        (!useWeighted || totalWeight > 0)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Настройка шага",
                style = MaterialTheme.typography.titleLarge
            )

            // Interval minutes
            Column {
                Text(
                    text = "Интервал: $intervalMinutes мин",
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(3, 5, 10, 15, 20).forEach { preset ->
                        FilterChip(
                            selected = intervalMinutes == preset,
                            onClick = { intervalMinutes = preset },
                            label = { Text("$preset мин") }
                        )
                    }
                }
                Slider(
                    value = intervalMinutes.toFloat(),
                    onValueChange = {
                        intervalMinutes = it.roundToInt()
                            .coerceIn(LockStage.MIN_INTERVAL_MINUTES, LockStage.MAX_INTERVAL_MINUTES)
                    },
                    valueRange = 1f..60f
                )
            }

            // Repeats (only for scenario mode)
            if (!isSimpleMode) {
                Column {
                    val repeatLabel = if (repeatCount == LockStage.INFINITE_REPEAT) "∞" else "$repeatCount"
                    Text(
                        text = "Повторов: $repeatLabel",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1, 2, 3, 5, LockStage.INFINITE_REPEAT).forEach { count ->
                            val label = if (count == LockStage.INFINITE_REPEAT) "∞" else "×$count"
                            FilterChip(
                                selected = repeatCount == count,
                                onClick = { repeatCount = count },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            // Game selector mode
            Column {
                Text(
                    text = "Выбор мини-игры",
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(modifier = Modifier.height(6.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !useWeighted,
                        onClick = { useWeighted = false },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text("Одна игра")
                    }
                    SegmentedButton(
                        selected = useWeighted,
                        onClick = { useWeighted = true },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        enabled = safePlayable.size > 1
                    ) {
                        Text("Вероятности")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (!useWeighted) {
                    safePlayable.forEach { type ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { fixedGame = type }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = fixedGame == type,
                                onClick = { fixedGame = type }
                            )
                            Text(text = ChallengeRegistry.displayName(type))
                        }
                    }
                } else {
                    safePlayable.forEach { type ->
                        val pct = weights[type] ?: 0
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(text = ChallengeRegistry.displayName(type))
                                Text(
                                    text = "$pct%",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = pct.toFloat(),
                                onValueChange = { value ->
                                    weights = GameSelectorPicker.normalizeToPercent(
                                        rawWeights = weights,
                                        changedType = type,
                                        newPercent = value.roundToInt(),
                                        playableTypes = safePlayable
                                    )
                                },
                                valueRange = 0f..100f
                            )
                        }
                    }
                    Text(
                        text = "Сумма вероятностей: $totalWeight%",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (totalWeight == 100) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (canDelete) {
                    OutlinedButton(
                        onClick = onDelete,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Удалить")
                    }
                } else {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Отмена")
                    }
                }

                Button(
                    enabled = isValid,
                    onClick = {
                        val selector = if (useWeighted) {
                            GameSelector.Weighted(weights)
                        } else {
                            GameSelector.Fixed(fixedGame)
                        }
                        onSave(
                            stage.copy(
                                intervalMinutes = intervalMinutes,
                                repeatCount = if (isSimpleMode) LockStage.INFINITE_REPEAT else repeatCount,
                                gameSelector = selector
                            )
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stage_save_button")
                ) {
                    Text("Готово")
                }
            }
        }
    }
}

private fun equalWeights(types: List<ChallengeType>): Map<ChallengeType, Int> {
    if (types.isEmpty()) return emptyMap()
    val base = 100 / types.size
    var rem = 100 - base * types.size
    return types.associateWith {
        if (rem > 0) {
            rem--
            base + 1
        } else {
            base
        }
    }
}
