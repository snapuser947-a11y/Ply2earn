package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.GameHistory
import com.example.data.model.MiniGameId
import com.example.data.model.UiState
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedCardSurface
import com.example.ui.theme.EmeraldReward
import com.example.ui.theme.GoldCoin
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.SurfaceBorder

@Composable
fun GamesScreen(
    gameHistoryState: UiState<List<GameHistory>>,
    onLaunchGame: (MiniGameId) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Skill Gaming Arena", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Transparent skill-based rewards with anti-cheat duration & score verification.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(MiniGameId.entries) { game ->
            Card(
                colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
                border = BorderStroke(1.dp, SurfaceBorder),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.SportsEsports,
                            contentDescription = game.title,
                            tint = ElectricBlue
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(game.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                game.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "${game.category} • Up to ${game.maxRewardCoins} Coins",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldCoin
                            )
                        }
                    }
                    Button(
                        onClick = { onLaunchGame(game) },
                        modifier = Modifier
                            .padding(start = 10.dp)
                            .testTag("play_game_${game.id}"),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Text("Play")
                    }
                }
            }
        }

        item {
            Text(
                "Recent Game History",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        when (gameHistoryState) {
            is UiState.Loading -> item {
                Text("Loading game history...", style = MaterialTheme.typography.bodyMedium)
            }
            is UiState.Error -> item {
                Text(gameHistoryState.message, color = MaterialTheme.colorScheme.error)
            }
            is UiState.Success -> {
                val list = gameHistoryState.data
                if (list.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
                            border = BorderStroke(1.dp, SurfaceBorder),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "No game runs recorded yet. Play any game above to test your skill!",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(list.take(15)) { run ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
                            border = BorderStroke(1.dp, SurfaceBorder),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(run.gameTitle, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Score: ${run.score} • ${run.durationMs / 1000}s",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        "+${run.coinsAwarded} Coins",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = GoldCoin
                                    )
                                    Text(
                                        run.status,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (run.status == "VERIFIED") EmeraldReward else ElectricBlue
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
