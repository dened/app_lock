package com.applock.pixel.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.applock.pixel.data.ChallengeRegistry
import com.applock.pixel.data.ChallengeSessionRecord
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.data.MathFactProgress
import com.applock.pixel.domain.StatsFormatter

private enum class FactSortMode(val label: String) {
    HARDEST("Сложные сначала"),
    MOST_SHOWN("Частые"),
    ALPHABETICAL("По порядку")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsTab(
    sessions: List<ChallengeSessionRecord>,
    mathProgress: Map<String, MathFactProgress>,
    onClearStatistics: () -> Unit,
    showClearDialog: Boolean,
    onDismissClearDialog: () -> Unit
) {
    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = onDismissClearDialog,
            title = { Text("Очистить статистику?") },
            text = {
                Text("Будут удалены вся история запусков миниигр и статистика по математическим примерам.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearStatistics()
                        onDismissClearDialog()
                    }
                ) {
                    Text("Очистить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissClearDialog) {
                    Text("Отмена")
                }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = selectedSubTab) {
            Tab(
                selected = selectedSubTab == 0,
                onClick = { selectedSubTab = 0 },
                text = { Text("История (${sessions.size})") }
            )
            Tab(
                selected = selectedSubTab == 1,
                onClick = { selectedSubTab = 1 },
                text = { Text("Примеры (${mathProgress.size})") }
            )
        }

        when (selectedSubTab) {
            0 -> ChallengeHistoryList(sessions = sessions)
            else -> MathFactsStatsList(mathProgress = mathProgress)
        }
    }
}

@Composable
private fun ChallengeHistoryList(sessions: List<ChallengeSessionRecord>) {
    if (sessions.isEmpty()) {
        EmptyStatsPlaceholder(
            title = "Пока нет записей",
            subtitle = "Завершённые математические и memory-задания появятся здесь."
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(items = sessions, key = { it.id }) { session ->
            ChallengeSessionCard(session = session)
        }
    }
}

@Composable
private fun ChallengeSessionCard(session: ChallengeSessionRecord) {
    val gameTitle = when (session.challengeType) {
        ChallengeType.MATH -> "Математика"
        ChallengeType.MEMORY,
        ChallengeType.WHAT_CHANGED,
        ChallengeType.MUSICAL_ANIMALS,
        ChallengeType.WHAT_SOUNDED -> ChallengeRegistry.displayName(session.challengeType)
    }
    val gameIcon = when (session.challengeType) {
        ChallengeType.MATH -> Icons.Default.Calculate
        ChallengeType.MEMORY -> Icons.Default.Extension
        ChallengeType.WHAT_CHANGED -> Icons.Default.Visibility
        ChallengeType.MUSICAL_ANIMALS -> Icons.Default.MusicNote
        ChallengeType.WHAT_SOUNDED -> Icons.Default.Hearing
    }
    val gameColor = when (session.challengeType) {
        ChallengeType.MATH -> MaterialTheme.colorScheme.primaryContainer
        ChallengeType.MEMORY -> MaterialTheme.colorScheme.secondaryContainer
        ChallengeType.WHAT_CHANGED -> MaterialTheme.colorScheme.tertiaryContainer
        ChallengeType.MUSICAL_ANIMALS -> MaterialTheme.colorScheme.secondaryContainer
        ChallengeType.WHAT_SOUNDED -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val gameContentColor = when (session.challengeType) {
        ChallengeType.MATH -> MaterialTheme.colorScheme.onPrimaryContainer
        ChallengeType.MEMORY -> MaterialTheme.colorScheme.onSecondaryContainer
        ChallengeType.WHAT_CHANGED -> MaterialTheme.colorScheme.onTertiaryContainer
        ChallengeType.MUSICAL_ANIMALS -> MaterialTheme.colorScheme.onSecondaryContainer
        ChallengeType.WHAT_SOUNDED -> MaterialTheme.colorScheme.onTertiaryContainer
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = session.appLabel.ifBlank { session.packageName },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = gameColor
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = gameIcon,
                            contentDescription = null,
                            tint = gameContentColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = gameTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = gameContentColor,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = StatsFormatter.formatDateTime(session.startedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = StatsFormatter.formatDuration(session.durationMillis),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            when (session.challengeType) {
                ChallengeType.MATH -> {
                    if (session.mathSolvedCount != null || session.mathErrorsCount != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "Решено: ${session.mathSolvedCount ?: 0}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF2E7D32),
                                fontWeight = FontWeight.Medium
                            )
                            val errors = session.mathErrorsCount ?: 0
                            Text(
                                text = "Ошибок: $errors",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (errors > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    if (session.mathProblems.isNotEmpty()) {
                        var expanded by rememberSaveable(session.id) { mutableStateOf(false) }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { expanded = !expanded }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Примеры (${session.mathProblems.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                            Icon(
                                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (expanded) "Свернуть" else "Развернуть",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        AnimatedVisibility(visible = expanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                session.mathProblems.forEach { item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (item.solvedFirstTry) Icons.Default.Check else Icons.Default.Close,
                                            contentDescription = if (item.solvedFirstTry) "С первой попытки" else "С ошибками",
                                            tint = if (item.solvedFirstTry) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = item.formattedWithAnswer,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (item.errorsCount > 0) {
                                            Text(
                                                text = "ошибок: ${item.errorsCount}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                ChallengeType.MEMORY -> {
                    if (session.memoryFlipsCount != null || session.memoryIdealFlips != null) {
                        val flips = session.memoryFlipsCount ?: 0
                        val ideal = session.memoryIdealFlips
                        val isIdeal = ideal != null && flips <= ideal
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "Переворотов: $flips",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isIdeal) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium
                            )
                            if (ideal != null) {
                                Text(
                                    text = "Идеал: $ideal",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                ChallengeType.WHAT_CHANGED,
                ChallengeType.MUSICAL_ANIMALS,
                ChallengeType.WHAT_SOUNDED -> {
                    if (session.tasksCount > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Заданий: ${session.tasksCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            if (!session.isUnlocked || session.abandonedCount > 0) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (!session.isUnlocked) "Не завершено (выход)" else "Прерываний: ${session.abandonedCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun MathFactsStatsList(mathProgress: Map<String, MathFactProgress>) {
    var sortMode by rememberSaveable { mutableStateOf(FactSortMode.HARDEST) }

    val sortedEntries = remember(mathProgress, sortMode) {
        val entries = mathProgress.entries.toList()
        when (sortMode) {
            FactSortMode.HARDEST -> entries.sortedWith(
                compareBy<Map.Entry<String, MathFactProgress>>(
                    { it.value.lastFiveAccuracyPercent ?: 101 },
                    { -it.value.errors },
                    { -it.value.shownCount },
                    { it.key }
                )
            )

            FactSortMode.MOST_SHOWN -> entries.sortedWith(
                compareByDescending<Map.Entry<String, MathFactProgress>> { it.value.shownCount }
                    .thenByDescending { it.value.solvedCount }
                    .thenBy { it.key }
            )

            FactSortMode.ALPHABETICAL -> entries.sortedBy { StatsFormatter.formatMathFact(it.key).expression }
        }
    }

    if (sortedEntries.isEmpty()) {
        EmptyStatsPlaceholder(
            title = "Статистика по примерам пуста",
            subtitle = "После первых показанных и решённых примеров здесь появится сводка."
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FactSortMode.entries.forEach { mode ->
                FilterChip(
                    selected = sortMode == mode,
                    onClick = { sortMode = mode },
                    label = { Text(mode.label) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(items = sortedEntries, key = { it.key }) { (factKey, progress) ->
                MathFactStatCard(factKey = factKey, progress = progress)
            }
            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun MathFactStatCard(
    factKey: String,
    progress: MathFactProgress
) {
    val formatted = remember(factKey) { StatsFormatter.formatMathFact(factKey) }
    val accuracy = progress.lastFiveAccuracyPercent
    val accuracyColor = when {
        accuracy == null -> MaterialTheme.colorScheme.onSurfaceVariant
        accuracy >= 80 -> Color(0xFF2E7D32)
        accuracy >= 50 -> Color(0xFFEF6C00)
        else -> MaterialTheme.colorScheme.error
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = formatted.expression,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = formatted.typeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = if (accuracy != null) "$accuracy%" else "—",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = accuracyColor
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Показан: ${progress.shownCount} • Решён: ${progress.solvedCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (progress.recentResults.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        progress.recentResults.forEach { isCorrect ->
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isCorrect) Color(0xFF4CAF50) else Color(0xFFE53935)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isCorrect) Icons.Default.Check else Icons.Default.Close,
                                    contentDescription = if (isCorrect) "Верно" else "Ошибка",
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Нет попыток",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyStatsPlaceholder(
    title: String,
    subtitle: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
