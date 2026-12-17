package com.applock.pixel.ui.lock

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.applock.pixel.domain.MemoryCard
import com.applock.pixel.domain.MemoryGameEngine
import com.applock.pixel.domain.MemoryGameState
import kotlinx.coroutines.delay

@Composable
fun MemoryChallengeScreen(
    appLabel: String,
    columns: Int = MemoryGameState.DEFAULT_COLUMNS,
    rows: Int = MemoryGameState.DEFAULT_ROWS,
    onCompleted: () -> Unit
) {
    var gameState by remember(columns, rows) {
        mutableStateOf(MemoryGameEngine.createNewGame(columns = columns, rows = rows))
    }

    LaunchedEffect(gameState.isWaitingForMismatchReset) {
        if (gameState.isWaitingForMismatchReset) {
            delay(700L)
            gameState = MemoryGameEngine.hideMismatchedCards(gameState)
        }
    }

    LaunchedEffect(gameState.isCompleted) {
        if (gameState.isCompleted) {
            delay(350L)
            onCompleted()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Найди все пары (Мемо ${gameState.columns}×${gameState.rows})",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(4.dp))

            val giftSuffix = if (gameState.hasGift) " • 🎁" else ""
            Text(
                text = "$appLabel • Найдено: ${gameState.matchedPairs} / ${gameState.totalPairs}$giftSuffix",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(16.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(gameState.columns),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(
                    items = gameState.cards,
                    key = { _, card -> card.id }
                ) { index, card ->
                    val revealed = card.isFaceUp || card.isMatched
                    MemoryCardTile(
                        card = card,
                        enabled = !revealed && !gameState.isWaitingForMismatchReset,
                        onClick = {
                            gameState = MemoryGameEngine.onCardClicked(gameState, index)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MemoryCardTile(
    card: MemoryCard,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val revealed = card.isFaceUp || card.isMatched
    val rotation by animateFloatAsState(
        targetValue = if (revealed) 180f else 0f,
        animationSpec = tween(durationMillis = 350),
        label = "card_flip"
    )
    val showFront = rotation > 90f

    val containerColor by animateColorAsState(
        targetValue = when {
            !showFront -> MaterialTheme.colorScheme.surfaceVariant
            card.isGift -> MaterialTheme.colorScheme.secondaryContainer
            card.isMatched -> MaterialTheme.colorScheme.tertiaryContainer
            else -> MaterialTheme.colorScheme.primaryContainer
        },
        label = "card_color"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.85f)
            .graphicsLayer {
                rotationY = rotation
                cameraDistance = 12f * density
            }
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            val minDimension = min(maxWidth, maxHeight)
            val density = LocalDensity.current
            if (showFront) {
                val emojiSize = with(density) { (minDimension * 0.80f).toSp() }
                Text(
                    text = card.emoji,
                    fontSize = emojiSize,
                    lineHeight = emojiSize,
                    modifier = Modifier.graphicsLayer { rotationY = 180f }
                )
            } else {
                val questionSize = with(density) { (minDimension * 0.40f).toSp() }
                Text(
                    text = "?",
                    fontSize = questionSize,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
