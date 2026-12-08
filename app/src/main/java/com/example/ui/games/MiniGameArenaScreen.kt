package com.example.ui.games

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.model.MiniGameId
import com.example.ui.theme.DeepSlateSurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldReward
import com.example.ui.theme.GoldCoin
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.ObsidianBg

@Composable
fun MiniGameArenaScreen(
    game: MiniGameId,
    onSubmitScore: (gameId: String, title: String, score: Int, durationMs: Long) -> Unit,
    onExit: () -> Unit
) {
    BackHandler { onExit() }

    var completionData by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    var submitted by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = ObsidianBg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onExit) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Games"
                        )
                    }
                    Column {
                        Text(game.title, style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${game.category} • Up to ${game.maxRewardCoins} Coins",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ElectricBlue
                        )
                    }
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = DeepSlateSurface),
                    border = BorderStroke(1.dp, EmeraldReward.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Filled.VerifiedUser,
                            contentDescription = "Anti-Cheat Active",
                            tint = EmeraldReward
                        )
                        Text("Anti-Cheat", style = MaterialTheme.typography.labelSmall, color = EmeraldReward)
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val handleComplete: (Int, Long) -> Unit = { score, durationMs ->
                if (!submitted) {
                    submitted = true
                    completionData = score to durationMs
                    onSubmitScore(game.id, game.title, score, durationMs)
                }
            }

            when (game) {
                MiniGameId.QUIZ_CHALLENGE -> QuizChallengeGame(handleComplete)
                MiniGameId.NUMBER_GUESSING -> NumberGuessingGame(handleComplete)
                MiniGameId.MEMORY_MATCH -> MemoryMatchGame(handleComplete)
                MiniGameId.SPIN_WHEEL -> SpinWheelGame(handleComplete)
                MiniGameId.SCRATCH_CARD -> ScratchCardGame(handleComplete)
                MiniGameId.BUBBLE_SHOOTER -> BubbleShooterGame(handleComplete)
            }
        }
    }

    completionData?.let { (finalScore, duration) ->
        AlertDialog(
            onDismissRequest = onExit,
            containerColor = DeepSlateSurface,
            title = { Text("${game.title} Complete!", color = GoldCoin) },
            text = {
                Text(
                    "Skill Score: $finalScore pts\nPlay Time: ${duration / 1000}s\n\n" +
                        "Your run has been logged to Firestore and sent for anti-cheat reward verification."
                )
            },
            confirmButton = {
                Button(
                    onClick = onExit,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                ) {
                    Text("Back to Arena")
                }
            }
        )
    }
}
