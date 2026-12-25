package com.applock.pixel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.applock.pixel.data.remote.RemoteAuthUser
import com.applock.pixel.data.remote.RemoteSyncStatus
import kotlinx.coroutines.launch

@Composable
fun RemoteControlCard(
    authUser: RemoteAuthUser?,
    syncStatus: RemoteSyncStatus,
    deviceId: String?,
    deviceName: String?,
    onSignIn: suspend (String, String) -> Result<Unit>,
    onSignUp: suspend (String, String) -> Result<Unit>,
    onSignOut: () -> Unit,
    onSaveDeviceName: (String) -> Unit,
    onSyncNow: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var authLoading by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    var editedDeviceName by remember(deviceName) {
        mutableStateOf(deviceName.orEmpty())
    }
    LaunchedEffect(deviceName) {
        if (!deviceName.isNullOrBlank()) {
            editedDeviceName = deviceName
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Удалённое управление (Firebase)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            if (authUser == null) {
                Text(
                    text = "Войдите в аккаунт, чтобы управлять профилями и блокировкой с компьютера. Для каждого устройства хранятся отдельные настройки.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = email,
                    onValueChange = {
                        email = it
                        authError = null
                    },
                    label = { Text("Email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        authError = null
                    },
                    label = { Text("Пароль") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )

                if (authError != null) {
                    Text(
                        text = authError.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        enabled = !authLoading && email.isNotBlank() && password.length >= 6,
                        onClick = {
                            authLoading = true
                            authError = null
                            scope.launch {
                                val res = onSignIn(email, password)
                                authLoading = false
                                res.onFailure { err ->
                                    authError = err.localizedMessage ?: "Не удалось войти"
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        if (authLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Войти")
                        }
                    }

                    OutlinedButton(
                        enabled = !authLoading && email.isNotBlank() && password.length >= 6,
                        onClick = {
                            authLoading = true
                            authError = null
                            scope.launch {
                                val res = onSignUp(email, password)
                                authLoading = false
                                res.onFailure { err ->
                                    authError = err.localizedMessage ?: "Не удалось зарегистрироваться"
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Регистрация")
                    }
                }
            } else {
                Text(
                    text = "Аккаунт: ${authUser.email ?: authUser.uid}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                val statusText = when (syncStatus) {
                    RemoteSyncStatus.NotSignedIn -> "Не подключено"
                    RemoteSyncStatus.Connecting -> "Подключение к Firestore..."
                    is RemoteSyncStatus.Synced -> "Синхронизировано в реальном времени"
                    is RemoteSyncStatus.Error -> "Ошибка: ${syncStatus.message}"
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (syncStatus is RemoteSyncStatus.Error) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )

                if (!deviceId.isNullOrBlank()) {
                    Text(
                        text = "ID устройства: $deviceId",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = editedDeviceName,
                        onValueChange = { editedDeviceName = it },
                        label = { Text("Имя устройства (например, Телефон / Планшет)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        enabled = editedDeviceName.isNotBlank() && editedDeviceName.trim() != deviceName,
                        onClick = { onSaveDeviceName(editedDeviceName.trim()) }
                    ) {
                        Text("Сохранить")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onSyncNow,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Синхронизировать")
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Выйти")
                    }
                }
            }
        }
    }
}
