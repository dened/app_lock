package com.applock.pixel.ui.screens

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.applock.pixel.service.AppLockAccessibilityService
import com.applock.pixel.ui.components.DevBadge
import com.applock.pixel.ui.components.PatternLockView

@Composable
fun OnboardingScreen(
    hasPattern: Boolean,
    onPatternSaved: (List<Int>) -> Unit,
    onFinish: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasAccessibility by remember { mutableStateOf(isAccessibilityEnabled(context)) }
    var hasBatteryIgnored by remember { mutableStateOf(isBatteryOptimizationIgnored(context)) }

    var firstPattern by remember { mutableStateOf<List<Int>?>(null) }
    var patternError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlay = Settings.canDrawOverlays(context)
                hasAccessibility = isAccessibilityEnabled(context)
                hasBatteryIgnored = isBatteryOptimizationIgnored(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Настройка App Lock",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    DevBadge()
                }

                Text(
                    text = "Для надёжной работы блокировки на этом устройстве выполните настройку:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

            // Step 1: Pattern
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "1. Родительский ключ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        StatusBadge(granted = hasPattern)
                    }

                    if (!hasPattern) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = when {
                                patternError != null -> patternError!!
                                firstPattern == null -> "Нарисуйте графический ключ (минимум 4 точки)"
                                else -> "Повторите графический ключ для подтверждения"
                            },
                            color = if (patternError != null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        PatternLockView(
                            modifier = Modifier.widthIn(max = 240.dp),
                            isError = patternError != null,
                            onPatternComplete = { pattern ->
                                patternError = null
                                if (pattern.size < 4) {
                                    patternError = "Соедините минимум 4 точки"
                                    return@PatternLockView
                                }
                                val first = firstPattern
                                if (first == null) {
                                    firstPattern = pattern
                                } else if (first == pattern) {
                                    onPatternSaved(pattern)
                                    firstPattern = null
                                } else {
                                    patternError = "Ключи не совпали, попробуйте снова"
                                    firstPattern = null
                                }
                            }
                        )
                    }
                }
            }

            // Step 2: Overlay
            PermissionCard(
                title = "2. Поверх других окон",
                description = "Позволяет показывать экран блокировки и задания поверх запущенных приложений.",
                granted = hasOverlay,
                buttonText = "Открыть разрешение",
                onClick = {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                    context.startActivity(intent)
                }
            )

            // Step 3: Accessibility
            PermissionCard(
                title = "3. Специальные возможности",
                description = "Мгновенно определяет запуск выбранных приложений и отслеживает таймер.",
                granted = hasAccessibility,
                buttonText = "Включить службу App Lock",
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            )

            // Step 4: Battery optimization
            PermissionCard(
                title = "4. Работа в фоне без ограничений",
                description = "Запрещает системе останавливать службу блокировки в фоне и при выключенном экране.",
                granted = hasBatteryIgnored,
                buttonText = "Отключить экономию батареи",
                onClick = {
                    requestIgnoreBatteryOptimizations(context)
                }
            )

            if (isHuaweiOrHonorDevice()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Дополнительно для Huawei / Honor",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Откройте «Запуск приложений», переключите App Lock с «Автоматически» на «Управление вручную» и включите Автозапуск, Косвенный запуск и Работа в фоновом режиме.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { openHuaweiAppLaunchSettings(context) }
                        ) {
                            Text("Открыть «Запуск приложений»")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = onFinish,
                    enabled = hasPattern && hasOverlay && hasAccessibility,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text("Продолжить")
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(
    title: String,
    description: String,
    granted: Boolean,
    buttonText: String,
    onClick: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                StatusBadge(granted = granted)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!granted) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(onClick = onClick) {
                    Text(buttonText)
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(granted: Boolean) {
    Icon(
        imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.Warning,
        contentDescription = null,
        tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    )
}

fun isAccessibilityEnabled(context: Context): Boolean {
    val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
    val expectedId = "${context.packageName}/${AppLockAccessibilityService::class.java.name}"
    val shortId = "${context.packageName}/.service.AppLockAccessibilityService"
    return enabledServices.any {
        it.id == expectedId || it.id == shortId ||
            it.resolveInfo.serviceInfo.name == AppLockAccessibilityService::class.java.name
    }
}
