package com.applock.pixel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.applock.pixel.data.ChallengeRegistry
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.data.TimedAppRule
import com.applock.pixel.domain.profile.ActiveLockState
import com.applock.pixel.domain.profile.LockProfile
import com.applock.pixel.domain.profile.LockProfileEngine
import com.applock.pixel.ui.InstalledAppInfo
import com.applock.pixel.ui.InstalledAppsLoader
import com.applock.pixel.ui.screens.profiles.ProfileUiFormatters

@Composable
fun TimedLockTab(
    apps: List<InstalledAppInfo>,
    timedRules: Map<String, TimedAppRule>,
    activeProfile: LockProfile?,
    activeLockState: ActiveLockState?,
    memoryColumns: Int = 5,
    memoryRows: Int = 6,
    onToggleWaitingApp: (String, Boolean) -> Unit,
    onOpenProfilesList: () -> Unit,
    onEditActiveProfile: () -> Unit,
    onResetProgress: () -> Unit,
    headerContent: (@Composable () -> Unit)? = null
) {
    var query by remember { mutableStateOf("") }

    val filtered = remember(apps, query, timedRules) {
        InstalledAppsLoader.filterAndSortApps(apps, query, timedRules.keys)
    }

    val availableGamesLabel = remember(memoryColumns, memoryRows) {
        ChallengeRegistry.playable.joinToString(", ") { type ->
            if (type == ChallengeType.MEMORY) {
                "Мемо ${memoryColumns}×${memoryRows}"
            } else {
                ChallengeRegistry.displayName(type)
            }
        }
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        if (headerContent != null) {
            item(key = "header_banner") {
                headerContent()
            }
        }

        item(key = "active_profile_banner") {
            ActiveProfileBanner(
                activeProfile = activeProfile,
                activeLockState = activeLockState,
                onOpenProfilesList = onOpenProfilesList,
                onEditActiveProfile = onEditActiveProfile,
                onResetProgress = onResetProgress
            )
        }

        item(key = "description") {
            Text(
                text = "Список ожидания: один общий таймер на все выбранные приложения. Ставится на паузу при выключении экрана и продолжается только при открытии приложения из списка. Доступные задания: $availableGamesLabel.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Поиск приложения...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        items(filtered, key = { it.packageName }) { app ->
            val isInWaitingList = app.packageName in timedRules
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIconBox(app)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = app.label,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isInWaitingList) {
                                "По активному профилю"
                            } else {
                                app.packageName
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isInWaitingList) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Switch(
                    checked = isInWaitingList,
                    onCheckedChange = { checked ->
                        onToggleWaitingApp(app.packageName, checked)
                    }
                )
            }
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
}

@Composable
private fun ActiveProfileBanner(
    activeProfile: LockProfile?,
    activeLockState: ActiveLockState?,
    onOpenProfilesList: () -> Unit,
    onEditActiveProfile: () -> Unit,
    onResetProgress: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (activeLockState?.isHardLocked == true) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.secondaryContainer
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (activeLockState?.isHardLocked == true) {
                            Icons.Default.Lock
                        } else {
                            Icons.Default.Tune
                        },
                        contentDescription = null
                    )
                    Text(
                        text = activeProfile?.name ?: "Загрузка профиля...",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (activeProfile != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = ProfileUiFormatters.formatProfileChain(activeProfile),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                )

                if (activeLockState != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    val statusText = formatActiveStatus(activeProfile, activeLockState)
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (activeLockState.isHardLocked) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TextButton(onClick = onOpenProfilesList) {
                    Icon(Icons.Default.Tune, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Профили")
                }
                if (activeProfile != null) {
                    TextButton(onClick = onEditActiveProfile) {
                        Icon(Icons.Default.Edit, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Изменить")
                    }
                    TextButton(onClick = onResetProgress) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Сброс")
                    }
                }
            }
        }
    }
}

private fun formatActiveStatus(
    profile: LockProfile,
    state: ActiveLockState
): String {
    if (state.isHardLocked) {
        return "Заблокировано до разблокировки родителем"
    }
    val sorted = profile.stages.sortedBy { it.orderIndex }
    val stage = LockProfileEngine.currentStage(profile, state) ?: return "Нет активных шагов"
    val stagePos = (state.currentStageIndex.coerceIn(0, (sorted.size - 1).coerceAtLeast(0))) + 1
    val totalMs = stage.intervalMinutes * 60_000L
    val remaining = (totalMs - state.accumulatedUsageMillis).coerceAtLeast(0L)
    val repeatText = if (stage.isInfinite) {
        "повтор ∞"
    } else {
        "повтор ${state.currentRepeatIndex + 1}/${stage.repeatCount.coerceAtLeast(1)}"
    }
    return "Шаг $stagePos/${sorted.size} ($repeatText) • осталось ${LockProfileEngine.formatRemainingMillis(remaining)}"
}
