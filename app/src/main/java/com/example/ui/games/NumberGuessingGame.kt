package com.example.ui.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedCardSurface
import com.example.ui.theme.EmeraldReward
import com.example.ui.theme.GoldCoin
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.SurfaceBorder
import kotlin.math.abs
import kotlin.random.Random

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NumberGuessingGame(
    onGameComplete: (score: Int, durationMs: Long) -> Unit
) {
    val secretNumber = remember { Random.nextInt(1, 101) }
    val startMs = remember { System.currentTimeMillis() }
    val maxAttempts = 7
    var currentGuess by remember { mutableIntStateOf(50) }
    var textInput by remember { mutableStateOf("50") }
    var hint by remember { mutableStateOf("Pick a number between 1 and 100. Use binary search!") }
    val history = remember { mutableStateListOf<Pair<Int, String>>() }
    var finished by remember { mutableStateOf(false) }

    fun submitGuess(value: Int) {
        if (finished || value !in 1..100) return
        val diff = abs(secretNumber - value)
        val tag = when {
            value == secretNumber -> "EXACT!"
            value < secretNumber && diff <= 5 -> "Slightly Higher"
            value < secretNumber -> "Go Higher"
            diff <= 5 -> "Slightly Lower"
            else -> "Go Lower"
        }
        history.add(value to tag)
        hint = when {
            value == secretNumber -> "Bullseye! You cracked $secretNumber in ${history.size} guesses."
            value < secretNumber -> "$value is too low ($tag)."
            else -> "$value is too high ($tag)."
        }

        if (value == secretNumber || history.size >= maxAttempts) {
            finished = true
            val attemptsUsed = history.size
            val score = if (value == secretNumber) {
                ((maxAttempts - attemptsUsed + 1) * 42).coerceIn(40, 300)
            } else {
                (100 - diff).coerceIn(20, 95)
            }
            val duration = (System.currentTimeMillis() - startMs).coerceAtLeast(3000L)
            onGameComplete(score, duration)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Attempts: ${history.size} / $maxAttempts",
                style = MaterialTheme.typography.titleMedium,
                color = ElectricBlue
            )
            Text(
                text = "Max: 300 pts",
                style = MaterialTheme.typography.titleMedium,
                color = GoldCoin
            )
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
            border = BorderStroke(1.dp, SurfaceBorder),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Current Target Selection: $currentGuess",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (finished) EmeraldReward else ElectricBlue
                )
                Slider(
                    value = currentGuess.toFloat(),
                    onValueChange = {
                        val v = it.toInt().coerceIn(1, 100)
                        currentGuess = v
                        textInput = v.toString()
                    },
                    valueRange = 1f..100f
                )
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { raw ->
                        textInput = raw.filter { it.isDigit() }.take(3)
                        textInput.toIntOrNull()?.let { num ->
                            if (num in 1..100) currentGuess = num
                        }
                    },
                    label = { Text("Enter 1 - 100") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("number_guess_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(25, 50, 75).forEach { preset ->
                        OutlinedButton(
                            onClick = {
                                currentGuess = preset
                                textInput = preset.toString()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("$preset")
                        }
                    }
                }
            }
        }

        Button(
            onClick = { submitGuess(currentGuess) },
            enabled = !finished,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("submit_guess_button"),
            colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
        ) {
            Text("Lock Guess ($currentGuess)")
        }

        if (history.isNotEmpty()) {
            Text("Guess History", style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                history.forEach { (num, tag) ->
                    AssistChip(
                        onClick = {},
                        label = { Text("$num • $tag") },
                        border = BorderStroke(
                            1.dp,
                            if (tag == "EXACT!") EmeraldReward else CoralAlert.copy(alpha = 0.6f)
                        )
                    )
                }
            }
        }
    }
}
