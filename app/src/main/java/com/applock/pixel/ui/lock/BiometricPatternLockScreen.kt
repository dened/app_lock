package com.applock.pixel.ui.lock

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.applock.pixel.data.PatternHasher
import com.applock.pixel.ui.adaptive.PATTERN_LOCK_MAX_CONTENT_WIDTH_DP
import com.applock.pixel.ui.adaptive.PATTERN_LOCK_SIDE_BY_SIDE_GAP_DP
import com.applock.pixel.ui.adaptive.PATTERN_LOCK_SIDE_BY_SIDE_HORIZONTAL_PADDING_DP
import com.applock.pixel.ui.adaptive.PATTERN_LOCK_SIDE_BY_SIDE_VERTICAL_PADDING_DP
import com.applock.pixel.ui.adaptive.calculatePatternLockLayout
import com.applock.pixel.ui.components.PatternLockView
import kotlinx.coroutines.delay

@Composable
fun BiometricPatternLockScreen(
    appLabel: String,
    expectedPatternHash: String?,
    biometricEnabled: Boolean,
    showAddToUnlockedOption: Boolean = false,
    onUnlocked: (addToUnlocked: Boolean) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val density = LocalDensity.current
    val canUseBiometric = remember(biometricEnabled) {
        biometricEnabled && BiometricHelper.isBiometricAvailable(context)
    }
    val biometricActivity = if (canUseBiometric) activity else null
    val showBiometricButton = biometricActivity != null

    var isError by remember { mutableStateOf(false) }
    var autoPromptShown by rememberSaveable { mutableStateOf(false) }
    var addToUnlocked by rememberSaveable { mutableStateOf(false) }

    val statusText = if (isError) "Неверный графический ключ" else "Введите графический ключ"
    val onPatternComplete = { pattern: List<Int> ->
        if (expectedPatternHash != null && PatternHasher.hash(pattern) == expectedPatternHash) {
            onUnlocked(addToUnlocked)
        } else {
            isError = true
        }
    }

    LaunchedEffect(isError) {
        if (isError) {
            delay(800)
            isError = false
        }
    }

    LaunchedEffect(canUseBiometric) {
        if (canUseBiometric && activity != null && !autoPromptShown) {
            autoPromptShown = true
            BiometricHelper.showBiometricPrompt(
                activity = activity,
                subtitle = "Разблокировать «$appLabel»",
                onSuccess = { onUnlocked(addToUnlocked) }
            )
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            val viewportHeight = maxHeight
            val layout = calculatePatternLockLayout(
                widthDp = maxWidth.value,
                heightDp = maxHeight.value,
                fontScale = density.fontScale,
                hasBiometricButton = showBiometricButton,
                hasAddToUnlockedOption = showAddToUnlockedOption,
                titleTextLength = appLabel.length,
                statusTextLength = statusText.length
            )
            val patternModifier = Modifier.size(layout.patternSizeDp.dp)

            if (layout.useSideBySide) {
                val sideHorizontalPadding = PATTERN_LOCK_SIDE_BY_SIDE_HORIZONTAL_PADDING_DP.dp
                val sideVerticalPadding = PATTERN_LOCK_SIDE_BY_SIDE_VERTICAL_PADDING_DP.dp
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            horizontal = sideHorizontalPadding,
                            vertical = sideVerticalPadding
                        ),
                    horizontalArrangement = Arrangement.spacedBy(
                        PATTERN_LOCK_SIDE_BY_SIDE_GAP_DP.dp
                    ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .heightIn(
                                    min = (viewportHeight - sideVerticalPadding * 2)
                                        .coerceAtLeast(0.dp)
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            LockHeader(
                                appLabel = appLabel,
                                statusText = statusText,
                                isError = isError,
                                compact = true
                            )
                            if (biometricActivity != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                BiometricButton(
                                    activity = biometricActivity,
                                    appLabel = appLabel,
                                    onUnlocked = { onUnlocked(addToUnlocked) }
                                )
                            }
                            if (showAddToUnlockedOption) {
                                Spacer(modifier = Modifier.height(8.dp))
                                AddToUnlockedCheckbox(
                                    checked = addToUnlocked,
                                    onCheckedChange = { addToUnlocked = it }
                                )
                            }
                        }
                    }
                    Box(
                        modifier = patternModifier,
                        contentAlignment = Alignment.Center
                    ) {
                        PatternLockView(
                            modifier = Modifier.fillMaxSize(),
                            isError = isError,
                            onPatternComplete = onPatternComplete
                        )
                    }
                }
            } else {
                val compact = layout.compact
                val horizontalPadding = if (compact) 16.dp else 24.dp
                val verticalPadding = if (compact) 12.dp else 20.dp
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = PATTERN_LOCK_MAX_CONTENT_WIDTH_DP.dp)
                            .fillMaxWidth()
                            .heightIn(min = viewportHeight)
                            .padding(
                                horizontal = horizontalPadding,
                                vertical = verticalPadding
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        LockHeader(
                            appLabel = appLabel,
                            statusText = statusText,
                            isError = isError,
                            compact = compact
                        )

                        Spacer(modifier = Modifier.height(if (compact) 10.dp else 24.dp))

                        Box(
                            modifier = patternModifier,
                            contentAlignment = Alignment.Center
                        ) {
                            PatternLockView(
                                modifier = Modifier.fillMaxSize(),
                                isError = isError,
                                onPatternComplete = onPatternComplete
                            )
                        }

                        if (biometricActivity != null) {
                            Spacer(modifier = Modifier.height(if (compact) 10.dp else 20.dp))
                            BiometricButton(
                                activity = biometricActivity,
                                appLabel = appLabel,
                                onUnlocked = { onUnlocked(addToUnlocked) }
                            )
                        }
                        if (showAddToUnlockedOption) {
                            Spacer(modifier = Modifier.height(if (compact) 8.dp else 12.dp))
                            AddToUnlockedCheckbox(
                                checked = addToUnlocked,
                                onCheckedChange = { addToUnlocked = it }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LockHeader(
    appLabel: String,
    statusText: String,
    isError: Boolean,
    compact: Boolean
) {
    Icon(
        imageVector = Icons.Default.Lock,
        contentDescription = null,
        modifier = Modifier.size(if (compact) 36.dp else 48.dp),
        tint = MaterialTheme.colorScheme.primary
    )

    Spacer(modifier = Modifier.height(if (compact) 6.dp else 12.dp))

    Text(
        text = appLabel,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center
    )

    Spacer(modifier = Modifier.height(if (compact) 2.dp else 6.dp))

    Text(
        text = statusText,
        style = MaterialTheme.typography.bodyMedium,
        color = if (isError) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        textAlign = TextAlign.Center
    )
}

@Composable
private fun BiometricButton(
    activity: FragmentActivity,
    appLabel: String,
    onUnlocked: () -> Unit
) {
    OutlinedButton(
        onClick = {
            BiometricHelper.showBiometricPrompt(
                activity = activity,
                subtitle = "Разблокировать «$appLabel»",
                onSuccess = onUnlocked
            )
        }
    ) {
        Icon(
            imageVector = Icons.Default.Face,
            contentDescription = null,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text("Биометрия")
    }
}

@Composable
private fun AddToUnlockedCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
        Text(
            text = "Добавить в разблокированные",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
