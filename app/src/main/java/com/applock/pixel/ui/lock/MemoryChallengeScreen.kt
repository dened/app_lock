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
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.applock.pixel.domain.MemoryCard
import com.applock.pixel.domain.MemoryGameEngine
import com.applock.pixel.domain.MemoryGameState
import com.applock.pixel.ui.adaptive.MEMORY_BOARD_PADDING_DP
import com.applock.pixel.ui.adaptive.MEMORY_BOARD_SPACING_DP
import com.applock.pixel.ui.adaptive.calculateMemoryBoardLayout
import kotlinx.coroutines.delay
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val MemoryGameStateSaver = Saver<MemoryGameState, String>(
    save = { state -> Json.encodeToString(state) },
    restore = { encoded ->
        runCatching { Json.decodeFromString<MemoryGameState>(encoded) }.getOrNull()
    }
)

@Composable
fun MemoryChallengeScreen(
    appLabel: String,
    columns: Int = MemoryGameState.DEFAULT_COLUMNS,
    rows: Int = MemoryGameState.DEFAULT_ROWS,
    initialGameState: MemoryGameState? = null,
    onGameStateChanged: ((MemoryGameState) -> Unit)? = null,
    onSessionStats: ((flipsCount: Int, idealFlips: Int) -> Unit)? = null,
    onCompleted: () -> Unit
) {
    val safeColumns = columns.coerceIn(MemoryGameState.MIN_COLUMNS, MemoryGameState.MAX_COLUMNS)
    val safeRows = rows.coerceIn(MemoryGameState.MIN_ROWS, MemoryGameState.MAX_ROWS)
    var gameState by rememberSaveable(safeColumns, safeRows, stateSaver = MemoryGameStateSaver) {
        mutableStateOf(
            initialGameState?.takeIf { saved ->
                saved.columns == safeColumns &&
                    saved.rows == safeRows &&
                    saved.cards.size == safeColumns * safeRows
            } ?: MemoryGameEngine.createNewGame(columns = safeColumns, rows = safeRows)
        )
    }

    LaunchedEffect(gameState) {
        onGameStateChanged?.invoke(gameState)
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
            onSessionStats?.invoke(gameState.flipsCount, gameState.idealFlips)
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
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Найди все пары (Мемо ${gameState.columns}×${gameState.rows})",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(4.dp))

            val giftSuffix = if (gameState.hasGift) " • 🎁" else ""
            Text(
                text = "$appLabel • Найдено: ${gameState.matchedPairs} / ${gameState.totalPairs}$giftSuffix",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                val boardLayout = calculateMemoryBoardLayout(
                    availableWidthDp = maxWidth.value,
                    availableHeightDp = maxHeight.value,
                    columns = gameState.columns,
                    rows = gameState.rows
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(gameState.columns),
                    modifier = Modifier
                        .width(boardLayout.boardWidthDp.dp)
                        .height(boardLayout.boardHeightDp.dp)
                        .testTag("memory_board"),
                    contentPadding = PaddingValues(MEMORY_BOARD_PADDING_DP.dp),
                    horizontalArrangement = Arrangement.spacedBy(MEMORY_BOARD_SPACING_DP.dp),
                    verticalArrangement = Arrangement.spacedBy(MEMORY_BOARD_SPACING_DP.dp),
                    userScrollEnabled = false
                ) {
                    itemsIndexed(
                        items = gameState.cards,
                        key = { _, card -> card.id }
                    ) { index, card ->
                        val revealed = card.isFaceUp || card.isMatched
                        MemoryCardTile(
                            card = card,
                            index = index,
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
}

@Composable
private fun MemoryCardTile(
    card: MemoryCard,
    index: Int,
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
            .testTag("memory_card_$index")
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
