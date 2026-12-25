package com.applock.pixel.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.applock.pixel.update.AppUpdateState
import com.applock.pixel.update.RemoteVersionInfo

@Composable
fun UpdateBanner(
    state: AppUpdateState,
    dismissed: Boolean,
    onDownloadAndInstall: (RemoteVersionInfo) -> Unit,
    onOpenInstallPermission: () -> Unit,
    onInstallReady: (AppUpdateState.ReadyToInstall) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (dismissed) return

    val showBanner = state is AppUpdateState.Available ||
        state is AppUpdateState.Downloading ||
        state is AppUpdateState.NeedsInstallPermission ||
        state is AppUpdateState.ReadyToInstall ||
        state is AppUpdateState.Error

    if (!showBanner) return

    val isError = state is AppUpdateState.Error
    val containerColor = if (isError) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val contentColor = if (isError) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (state) {
                is AppUpdateState.Available -> {
                    BannerHeader(
                        title = "Доступна версия ${state.info.versionName}",
                        onDismiss = onDismiss
                    )
                    if (state.info.releaseNotes.isNotBlank()) {
                        Text(
                            text = state.info.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("Позже")
                        }
                        Button(onClick = { onDownloadAndInstall(state.info) }) {
                            Text("Обновить")
                        }
                    }
                }

                is AppUpdateState.Downloading -> {
                    val percent = state.progressPercent
                    BannerHeader(
                        title = if (percent != null) {
                            "Скачивание ${state.info.versionName}: $percent%"
                        } else {
                            "Скачивание ${state.info.versionName}..."
                        },
                        onDismiss = null
                    )
                    if (percent != null) {
                        LinearProgressIndicator(
                            progress = { percent / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }

                is AppUpdateState.NeedsInstallPermission -> {
                    BannerHeader(
                        title = "Разрешите установку",
                        onDismiss = onDismiss
                    )
                    Text(
                        text = "Включите «Установка неизвестных приложений» для App Lock, чтобы установить версию ${state.info.versionName}.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(onClick = onOpenInstallPermission) {
                            Text("Открыть настройки")
                        }
                    }
                }

                is AppUpdateState.ReadyToInstall -> {
                    BannerHeader(
                        title = "Версия ${state.info.versionName} готова к установке",
                        onDismiss = onDismiss
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("Позже")
                        }
                        Button(onClick = { onInstallReady(state) }) {
                            Text("Установить")
                        }
                    }
                }

                is AppUpdateState.Error -> {
                    BannerHeader(
                        title = "Ошибка обновления",
                        onDismiss = onDismiss
                    )
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("Закрыть")
                        }
                        if (state.retryableInfo != null) {
                            Button(onClick = { onDownloadAndInstall(state.retryableInfo) }) {
                                Text("Повторить")
                            }
                        }
                    }
                }

                else -> Unit
            }
        }
    }
}

@Composable
private fun BannerHeader(
    title: String,
    onDismiss: (() -> Unit)?
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.SystemUpdate,
                contentDescription = null
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
        }
        if (onDismiss != null) {
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Закрыть"
                )
            }
        }
    }
}
