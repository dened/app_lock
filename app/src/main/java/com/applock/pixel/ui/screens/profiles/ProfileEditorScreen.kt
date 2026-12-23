package com.applock.pixel.ui.screens.profiles

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.applock.pixel.data.ChallengeRegistry
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.domain.profile.GameSelector
import com.applock.pixel.domain.profile.LockProfile
import com.applock.pixel.domain.profile.LockStage
import com.applock.pixel.domain.profile.ProfileMode
import com.applock.pixel.domain.profile.ResetPolicy
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditorScreen(
    initialProfile: LockProfile,
    onBack: () -> Unit,
    onSave: (LockProfile) -> Unit
) {
    var name by remember(initialProfile.id) { mutableStateOf(initialProfile.name) }
    var mode by remember(initialProfile.id) { mutableStateOf(initialProfile.mode) }
    var stages by remember(initialProfile.id) {
        mutableStateOf(
            initialProfile.stages
                .sortedBy { it.orderIndex }
                .ifEmpty {
                    listOf(
                        LockStage(
                            id = UUID.randomUUID().toString(),
                            orderIndex = 0,
                            intervalMinutes = 10,
                            repeatCount = if (initialProfile.mode == ProfileMode.SIMPLE) LockStage.INFINITE_REPEAT else 1,
                            gameSelector = GameSelector.Fixed(ChallengeRegistry.playable.firstOrNull() ?: ChallengeType.MATH)
                        )
                    )
                }
        )
    }
    var resetPolicy by remember(initialProfile.id) { mutableStateOf(initialProfile.resetPolicy) }
    var editingStageId by remember(initialProfile.id) { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val draftProfile = initialProfile.copy(
        name = name.trim().ifEmpty { "Профиль" },
        mode = mode,
        stages = if (mode == ProfileMode.SIMPLE) {
            listOf(stages.first().copy(orderIndex = 0, repeatCount = LockStage.INFINITE_REPEAT))
        } else {
            stages.mapIndexed { idx, s -> s.copy(orderIndex = idx) }
        },
        resetPolicy = resetPolicy
    )

    val displayedStages = draftProfile.stages
    val canSave = name.isNotBlank() && displayedStages.isNotEmpty() && displayedStages.all { it.intervalMinutes > 0 }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Редактор профиля") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    TextButton(
                        enabled = canSave,
                        onClick = { onSave(draftProfile) },
                        modifier = Modifier.testTag("profile_save_button")
                    ) {
                        Text("Сохранить")
                    }
                }
            )
        },
        bottomBar = {
            if (mode == ProfileMode.SCENARIO) {
                Button(
                    onClick = {
                        val newStage = LockStage(
                            id = UUID.randomUUID().toString(),
                            orderIndex = stages.size,
                            intervalMinutes = 5,
                            repeatCount = 1,
                            gameSelector = GameSelector.Fixed(
                                ChallengeRegistry.playable.firstOrNull() ?: ChallengeType.MATH
                            )
                        )
                        stages = stages + newStage
                        editingStageId = newStage.id
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .testTag("add_stage_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text("Добавить шаг", modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название профиля") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_name_input")
                )
            }

            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = mode == ProfileMode.SIMPLE,
                        onClick = { mode = ProfileMode.SIMPLE },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text("Простой")
                    }
                    SegmentedButton(
                        selected = mode == ProfileMode.SCENARIO,
                        onClick = { mode = ProfileMode.SCENARIO },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text("Сценарий")
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = ProfileUiFormatters.formatTotalDuration(draftProfile),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = ProfileUiFormatters.formatProfileChain(draftProfile),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            itemsIndexed(displayedStages, key = { _, item -> item.id }) { index, stage ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editingStageId = stage.id }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Шаг ${index + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = ProfileUiFormatters.formatStageSummary(stage),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        if (mode == ProfileMode.SCENARIO) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    enabled = index > 0,
                                    onClick = {
                                        val mutable = stages.toMutableList()
                                        val item = mutable.removeAt(index)
                                        mutable.add(index - 1, item)
                                        stages = mutable
                                    }
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Вверх")
                                }
                                IconButton(
                                    enabled = index < stages.lastIndex,
                                    onClick = {
                                        val mutable = stages.toMutableList()
                                        val item = mutable.removeAt(index)
                                        mutable.add(index + 1, item)
                                        stages = mutable
                                    }
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Вниз")
                                }
                                IconButton(
                                    onClick = {
                                        val copy = stage.copy(id = UUID.randomUUID().toString())
                                        val mutable = stages.toMutableList()
                                        mutable.add(index + 1, copy)
                                        stages = mutable
                                    }
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Дублировать")
                                }
                                if (stages.size > 1) {
                                    IconButton(
                                        onClick = {
                                            val removedStage = stages[index]
                                            val removedIndex = index
                                            stages = stages.filterNot { it.id == removedStage.id }
                                            scope.launch {
                                                val result = snackbarHostState.showSnackbar(
                                                    message = "Шаг удалён",
                                                    actionLabel = "Отменить",
                                                    duration = SnackbarDuration.Short
                                                )
                                                if (result == SnackbarResult.ActionPerformed) {
                                                    val mutable = stages.toMutableList()
                                                    mutable.add(removedIndex.coerceIn(0, mutable.size), removedStage)
                                                    stages = mutable
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Удалить")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null)
                            Text(
                                text = "Финал и сброс сценария",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "После завершения всех шагов включается блокировка графическим ключом или биометрией. После разблокировки родителем сценарий сбрасывается на ноль.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = resetPolicy is ResetPolicy.Daily,
                                onClick = { resetPolicy = ResetPolicy.Daily(resetHour = 0) },
                                label = { Text("Ежедневно 00:00") }
                            )
                            FilterChip(
                                selected = resetPolicy is ResetPolicy.Cooldown,
                                onClick = { resetPolicy = ResetPolicy.Cooldown(breakMinutes = 60) },
                                label = { Text("Перерыв 60 мин") }
                            )
                            FilterChip(
                                selected = resetPolicy is ResetPolicy.Manual,
                                onClick = { resetPolicy = ResetPolicy.Manual },
                                label = { Text("Вручную") }
                            )
                        }
                    }
                }
            }
        }
    }

    editingStageId?.let { stageId ->
        val current = displayedStages.firstOrNull { it.id == stageId }
        if (current != null) {
            StageEditorBottomSheet(
                stage = current,
                isSimpleMode = mode == ProfileMode.SIMPLE,
                canDelete = mode == ProfileMode.SCENARIO && stages.size > 1,
                onDismiss = { editingStageId = null },
                onSave = { updated ->
                    stages = stages.map { if (it.id == updated.id) updated else it }
                    editingStageId = null
                },
                onDelete = {
                    val removedIndex = stages.indexOfFirst { it.id == stageId }
                    if (removedIndex != -1 && stages.size > 1) {
                        val removed = stages[removedIndex]
                        stages = stages.filterNot { it.id == stageId }
                        editingStageId = null
                        scope.launch {
                            val result = snackbarHostState.showSnackbar(
                                message = "Шаг удалён",
                                actionLabel = "Отменить",
                                duration = SnackbarDuration.Short
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                val mutable = stages.toMutableList()
                                mutable.add(removedIndex.coerceIn(0, mutable.size), removed)
                                stages = mutable
                            }
                        }
                    } else {
                        editingStageId = null
                    }
                }
            )
        }
    }
}
