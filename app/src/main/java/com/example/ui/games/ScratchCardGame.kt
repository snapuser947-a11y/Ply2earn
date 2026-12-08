package com.example.ui.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedCardSurface
import com.example.ui.theme.EmeraldReward
import com.example.ui.theme.GoldCoin
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.SurfaceBorder
import kotlin.random.Random

@Composable
fun ScratchCardGame(
    onGameComplete: (score: Int, durationMs: Long) -> Unit
) {
    val startMs = remember { System.currentTimeMillis() }
    val cells = remember { List(9) { listOf(20, 25, 30, 35, 40).random() } }
    val clearedCells = remember { mutableStateListOf<Int>() }
    val scratchPoints = remember { mutableStateListOf<Offset>() }
    var submitted by remember { mutableStateOf(false) }
    var progressPct by remember { mutableIntStateOf(0) }

    fun markGridCell(pos: Offset, width: Float, height: Float) {
        if (width <= 0f || height <= 0f) return
        val col = ((pos.x / width) * 3).toInt().coerceIn(0, 2)
        val row = ((pos.y / height) * 3).toInt().coerceIn(0, 2)
        val idx = row * 3 + col
        if (!clearedCells.contains(idx)) {
            clearedCells.add(idx)
            progressPct = ((clearedCells.size / 9f) * 100).toInt()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Scratch Vault Challenge",
            style = MaterialTheme.typography.headlineSmall,
            color = ElectricBlue
        )
        Text(
            text = "Drag across the metallic foil to uncover all 9 cyber vault tiles ($progressPct% revealed).",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        LinearProgressIndicator(
            progress = { progressPct / 100f },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp),
            color = EmeraldReward,
            trackColor = SurfaceBorder
        )

        Card(
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.5.dp, NeonPurple),
            colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
            modifier = Modifier
                .fillMaxWidth()
                .height(270.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    for (row in 0 until 3) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            for (col in 0 until 3) {
                                val idx = row * 3 + col
                                val revealed = clearedCells.contains(idx)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (revealed) NeonPurple.copy(alpha = 0.25f)
                                            else Color(0xFF1E2447)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (revealed) "+${cells[idx]}" else "?",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = if (revealed) GoldCoin else ElectricBlue
                                    )
                                }
                            }
                        }
                    }
                }

                // Interactive foil overlay
                if (clearedCells.size < 9) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("scratch_canvas")
                            .pointerInput(Unit) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    scratchPoints.add(change.position)
                                    markGridCell(
                                        change.position,
                                        size.width.toFloat(),
                                        size.height.toFloat()
                                    )
                                }
                            }
                    ) {
                        drawRect(
                            brush = Brush.linearGradient(
                                listOf(
                                    Color(0xFF334155).copy(alpha = 0.85f),
                                    Color(0xFF475569).copy(alpha = 0.85f)
                                )
                            )
                        )
                        scratchPoints.forEach { pt ->
                            drawCircle(
                                color = Color.Transparent,
                                radius = 48f,
                                center = pt
                            )
                        }
                        for (i in 1 until scratchPoints.size) {
                            val prev = scratchPoints[i - 1]
                            val cur = scratchPoints[i]
                            if ((prev - cur).getDistance() < 120f) {
                                drawLine(
                                    color = NeonPurple.copy(alpha = 0.35f),
                                    start = prev,
                                    end = cur,
                                    strokeWidth = 54f,
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                if (!submitted && clearedCells.size >= 7) {
                    submitted = true
                    val total = clearedCells.sumOf { cells[it] }.coerceIn(50, 250)
                    val duration = (System.currentTimeMillis() - startMs).coerceAtLeast(2000L)
                    onGameComplete(total, duration)
                }
            },
            enabled = !submitted && clearedCells.size >= 7,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("scratch_claim_button"),
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldReward)
        ) {
            Text(
                if (clearedCells.size >= 7) "Submit Revealed Score"
                else "Scratch at least 75% to unlock (${clearedCells.size}/7)"
            )
        }
    }
}
