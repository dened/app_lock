package com.applock.pixel.ui.lock

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.applock.pixel.domain.MemoryGameEngine
import com.applock.pixel.domain.MemoryGameState
import kotlinx.coroutines.delay

@Composable
fun MemoryChallengeScreen(
    appLabel: String,
    onCompleted: () -> Unit
) {
    var gameState by remember { mutableStateOf(MemoryGameEngine.createNewGame()) }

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
                .padding(horizontal = 12.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Найди все пары (Мемо 5×6)",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "$appLabel • Найдено: ${gameState.matchedPairs} / ${MemoryGameState.TOTAL_PAIRS}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(16.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(MemoryGameState.COLUMNS),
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
                    val containerColor by animateColorAsState(
                        targetValue = when {
                            card.isMatched -> MaterialTheme.colorScheme.tertiaryContainer
                            card.isFaceUp -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        label = "card_color"
                    )

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.85f)
                            .clickable(enabled = !revealed && !gameState.isWaitingForMismatchReset) {
                                gameState = MemoryGameEngine.onCardClicked(gameState, index)
                            },
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = containerColor)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (revealed) {
                                Text(
                                    text = card.emoji,
                                    fontSize = 26.sp
                                )
                            } else {
                                Text(
                                    text = "?",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
