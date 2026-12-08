package com.example.ui.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldReward
import com.example.ui.theme.ElevatedCardSurface
import com.example.ui.theme.GoldCoin
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.CoralAlert
import kotlinx.coroutines.delay

private data class TriviaQuestion(
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int
)

private val TRIVIA_BANK = listOf(
    TriviaQuestion("Which protocol secures AdMob Server-Side Verification callbacks?", listOf("ECDSA SHA-256 signature", "Plain HTTP GET", "Local SharedPrefs", "Client-side MD5"), 0),
    TriviaQuestion("How many Play2Earn Coins equal ₹10 in your Wallet?", listOf("100 Coins", "500 Coins", "1,000 Coins", "2,500 Coins"), 2),
    TriviaQuestion("What is the minimum UPI withdrawal threshold in Play2Earn?", listOf("₹10", "₹25", "₹50", "₹100"), 2),
    TriviaQuestion("Which Android Jetpack library renders Play2Earn's UI?", listOf("XML Views", "Jetpack Compose", "Flutter Engine", "Cordova"), 1),
    TriviaQuestion("Why are wallet balances updated only in atomic Cloud Functions?", listOf("Faster animations", "Prevent duplicate & fake credits", "Save battery", "Offline caching"), 1),
    TriviaQuestion("What is the time complexity of Binary Search in Number Guessing?", listOf("O(n^2)", "O(n)", "O(log n)", "O(1)"), 2),
    TriviaQuestion("Which color model uses Red, Green, and Blue light?", listOf("CMYK", "RGB", "HSL-Only", "Grayscale"), 1),
    TriviaQuestion("In Android, which component prevents dynamic dex loading exploits?", listOf("Google Play Integrity", "Bluetooth", "WallpaperManager", "AlarmClock"), 0)
)

@Composable
fun QuizChallengeGame(
    onGameComplete: (score: Int, durationMs: Long) -> Unit
) {
    val questions = remember { TRIVIA_BANK.shuffled().take(5) }
    val startTimeMs = remember { System.currentTimeMillis() }
    var currentIndex by remember { mutableIntStateOf(0) }
    var selectedOption by remember { mutableIntStateOf(-1) }
    var score by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    var secondsLeft by remember { mutableIntStateOf(45) }
    var finished by remember { mutableStateOf(false) }
    var elapsedMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(finished) {
        while (!finished && secondsLeft > 0) {
            delay(1000L)
            secondsLeft--
            if (secondsLeft == 0 && !finished) {
                finished = true
                elapsedMs = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(5000L)
                onGameComplete(score, elapsedMs)
            }
        }
    }

    LaunchedEffect(selectedOption) {
        if (selectedOption >= 0 && !finished) {
            delay(650L)
            if (currentIndex + 1 >= questions.size) {
                finished = true
                val timeBonus = secondsLeft * 2
                val finalScore = (score + timeBonus).coerceIn(0, 500)
                elapsedMs = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(5000L)
                onGameComplete(finalScore, elapsedMs)
            } else {
                currentIndex++
                selectedOption = -1
            }
        }
    }

    val currentQ = questions[currentIndex]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Question ${currentIndex + 1} / ${questions.size}",
                style = MaterialTheme.typography.labelLarge,
                color = ElectricBlue
            )
            Text(
                text = "Score: $score  •  ${secondsLeft}s",
                style = MaterialTheme.typography.labelLarge,
                color = GoldCoin
            )
        }

        LinearProgressIndicator(
            progress = { (currentIndex + 1).toFloat() / questions.size.toFloat() },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp),
            color = NeonPurple,
            trackColor = SurfaceBorder
        )

        if (streak > 1) {
            Text(
                text = "Streak x$streak active!",
                style = MaterialTheme.typography.labelLarge,
                color = EmeraldReward
            )
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
            border = BorderStroke(1.dp, SurfaceBorder),
            shape = RoundedCornerShape(20.dp)
        ) {
            Text(
                text = currentQ.prompt,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(20.dp)
            )
        }

        currentQ.options.forEachIndexed { idx, option ->
            val isChosen = selectedOption == idx
            val isCorrect = idx == currentQ.correctIndex
            val borderColor = when {
                selectedOption == -1 -> SurfaceBorder
                isCorrect -> EmeraldReward
                isChosen -> CoralAlert
                else -> SurfaceBorder
            }
            val bgColor = when {
                selectedOption == -1 -> ElevatedCardSurface
                isCorrect -> EmeraldReward.copy(alpha = 0.2f)
                isChosen -> CoralAlert.copy(alpha = 0.2f)
                else -> ElevatedCardSurface
            }

            OutlinedButton(
                onClick = {
                    if (selectedOption == -1 && !finished) {
                        selectedOption = idx
                        if (idx == currentQ.correctIndex) {
                            streak++
                            score += 65 + (streak * 15)
                        } else {
                            streak = 0
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quiz_option_$idx"),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, borderColor),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = bgColor,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = option,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                if (!finished) {
                    finished = true
                    elapsedMs = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(5000L)
                    onGameComplete(score.coerceIn(0, 500), elapsedMs)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = SurfaceBorder)
        ) {
            Text("Finish Early & Submit Score")
        }
    }
}
