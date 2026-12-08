package com.example.ui.games

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedCardSurface
import com.example.ui.theme.EmeraldReward
import com.example.ui.theme.GoldCoin
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.SurfaceBorder
import kotlinx.coroutines.delay

private data class MemoryCardState(
    val pairId: Int,
    val icon: ImageVector,
    val revealed: Boolean = false,
    val matched: Boolean = false
)

@Composable
fun MemoryMatchGame(
    onGameComplete: (score: Int, durationMs: Long) -> Unit
) {
    val icons = remember {
        listOf(
            Icons.Filled.Bolt,
            Icons.Filled.Diamond,
            Icons.Filled.EmojiEvents,
            Icons.Filled.RocketLaunch,
            Icons.Filled.Star,
            Icons.Filled.Favorite,
            Icons.Filled.Casino,
            Icons.Filled.Extension
        )
    }
    val cards = remember {
        mutableStateListOf<MemoryCardState>().apply {
            val deck = (0 until 8).flatMap { id ->
                listOf(MemoryCardState(id, icons[id]), MemoryCardState(id, icons[id]))
            }.shuffled()
            addAll(deck)
        }
    }

    val startMs = remember { System.currentTimeMillis() }
    var firstPick by remember { mutableIntStateOf(-1) }
    var secondPick by remember { mutableIntStateOf(-1) }
    var moves by remember { mutableIntStateOf(0) }
    var matchedPairs by remember { mutableIntStateOf(0) }
    var isChecking by remember { mutableStateOf(false) }

    LaunchedEffect(secondPick) {
        if (firstPick != -1 && secondPick != -1) {
            isChecking = true
            delay(550L)
            if (cards[firstPick].pairId == cards[secondPick].pairId) {
                cards[firstPick] = cards[firstPick].copy(matched = true)
                cards[secondPick] = cards[secondPick].copy(matched = true)
                matchedPairs++
                if (matchedPairs == 8) {
                    val efficiency = (400 - (moves - 8) * 18).coerceIn(100, 400)
                    val duration = (System.currentTimeMillis() - startMs).coerceAtLeast(6000L)
                    onGameComplete(efficiency, duration)
                }
            } else {
                cards[firstPick] = cards[firstPick].copy(revealed = false)
                cards[secondPick] = cards[secondPick].copy(revealed = false)
            }
            firstPick = -1
            secondPick = -1
            isChecking = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Matched: $matchedPairs / 8", style = MaterialTheme.typography.titleMedium, color = EmeraldReward)
            Text("Moves: $moves", style = MaterialTheme.typography.titleMedium, color = ElectricBlue)
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            itemsIndexed(cards) { idx, card ->
                val isFaceUp = card.revealed || card.matched
                val rotation by animateFloatAsState(
                    targetValue = if (isFaceUp) 180f else 0f,
                    animationSpec = tween(260),
                    label = "card_flip"
                )
                Card(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .graphicsLayer {
                            rotationY = rotation
                            cameraDistance = 12f * density
                        }
                        .testTag("memory_card_$idx")
                        .clickable(enabled = !isChecking && !isFaceUp) {
                            cards[idx] = card.copy(revealed = true)
                            if (firstPick == -1) {
                                firstPick = idx
                            } else {
                                secondPick = idx
                                moves++
                            }
                        },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = when {
                            card.matched -> EmeraldReward.copy(alpha = 0.22f)
                            isFaceUp -> NeonPurple.copy(alpha = 0.25f)
                            else -> ElevatedCardSurface
                        }
                    ),
                    border = BorderStroke(
                        1.5.dp,
                        when {
                            card.matched -> EmeraldReward
                            isFaceUp -> NeonCyan
                            else -> SurfaceBorder
                        }
                    )
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (rotation > 90f) {
                            Icon(
                                imageVector = card.icon,
                                contentDescription = "Matched symbol",
                                tint = if (card.matched) EmeraldReward else GoldCoin,
                                modifier = Modifier
                                    .size(30.dp)
                                    .graphicsLayer { rotationY = 180f }
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.QuestionMark,
                                contentDescription = "Hidden card",
                                tint = ElectricBlue.copy(alpha = 0.65f),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
