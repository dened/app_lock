package com.applock.pixel.ui.lock.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun StarsProgressRow(
    totalStars: Int,
    earnedStars: Int,
    modifier: Modifier = Modifier,
    starSize: Dp = 44.dp,
    horizontalSpacing: Dp = 12.dp,
    pendingStarIndex: Int? = null,
    onTargetStarPosition: ((Int, Offset) -> Unit)? = null
) {
    val safeTotal = totalStars.coerceIn(1, 10)
    val safeEarned = earnedStars.coerceIn(0, safeTotal)

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(safeTotal) { index ->
            val earned = index < safeEarned && index != pendingStarIndex

            val starScale by animateFloatAsState(
                targetValue = if (earned) 1.15f else 0.85f,
                animationSpec = spring(
                    dampingRatio = 0.45f,
                    stiffness = 300f
                ),
                label = "star_scale_$index"
            )

            Icon(
                imageVector = if (earned) {
                    Icons.Filled.Star
                } else {
                    Icons.Outlined.StarOutline
                },
                contentDescription = if (earned) {
                    "Полученная звезда"
                } else {
                    "Ещё не полученная звезда"
                },
                modifier = Modifier
                    .size(starSize)
                    .scale(starScale)
                    .onGloballyPositioned { coordinates ->
                        if (onTargetStarPosition != null) {
                            val position = coordinates.positionInRoot()
                            onTargetStarPosition(
                                index,
                                Offset(
                                    x = position.x + coordinates.size.width / 2f,
                                    y = position.y + coordinates.size.height / 2f
                                )
                            )
                        }
                    },
                tint = if (earned) {
                    Color(0xFFFFB300)
                } else {
                    MaterialTheme.colorScheme.outline
                }
            )
        }
    }
}
