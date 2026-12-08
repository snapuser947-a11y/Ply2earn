package com.example.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldReward
import com.example.ui.theme.GoldCoin
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPurple
import kotlinx.coroutines.launch

@Composable
fun SpinWheelGame(
    onGameComplete: (score: Int, durationMs: Long) -> Unit
) {
    val sectors = remember { listOf(50, 150, 100, 300, 75, 200, 120, 250) }
    val sectorColors = remember {
        listOf(
            Color(0xFF312E81),
            NeonPurple,
            Color(0xFF1E3A8A),
            GoldCoin,
            Color(0xFF164E63),
            EmeraldReward,
            ElectricBlue,
            CoralAlert
        )
    }

    val rotation = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val startMs = remember { System.currentTimeMillis() }
    var isSpinning by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Tap START SPIN, then tap LOCK TARGET at the exact moment to aim for 300!") }
    var wonScore by remember { mutableIntStateOf(0) }

    LaunchedEffect(isSpinning) {
        if (isSpinning && !locked) {
            while (isSpinning && !locked) {
                rotation.animateTo(
                    targetValue = rotation.value + 360f,
                    animationSpec = tween(durationMillis = 850, easing = LinearEasing)
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Skill Precision Spin",
            style = MaterialTheme.typography.headlineSmall,
            color = ElectricBlue
        )
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Box(
            modifier = Modifier
                .fillMaxWidth(0.82f)
                .aspectRatio(1f),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val diameter = size.minDimension
                val radius = diameter / 2f
                val sweep = 360f / sectors.size

                rotate(degrees = rotation.value, pivot = center) {
                    sectors.forEachIndexed { index, points ->
                        val startAngle = index * sweep - 90f - (sweep / 2f)
                        drawArc(
                            color = sectorColors[index],
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = true,
                            topLeft = Offset(center.x - radius, center.y - radius),
                            size = Size(diameter, diameter)
                        )
                        val midAngleRad = Math.toRadians((index * sweep - 90f).toDouble())
                        val textX = center.x + (radius * 0.64f * kotlin.math.cos(midAngleRad)).toFloat()
                        val textY = center.y + (radius * 0.64f * kotlin.math.sin(midAngleRad)).toFloat()
                        drawContext.canvas.nativeCanvas.drawText(
                            "$points",
                            textX,
                            textY + 12f,
                            android.graphics.Paint().apply {
                                color = android.graphics.Color.WHITE
                                textSize = 40f
                                textAlign = android.graphics.Paint.Align.CENTER
                                isFakeBoldText = true
                            }
                        )
                    }
                }

                // Center hub
                drawCircle(color = Color(0xFF080A14), radius = radius * 0.18f, center = center)
                drawCircle(color = NeonCyan, radius = radius * 0.09f, center = center)

                // Top pointer triangle
                val pointer = Path().apply {
                    moveTo(center.x, 22f)
                    lineTo(center.x - 20f, -6f)
                    lineTo(center.x + 20f, -6f)
                    close()
                }
                drawPath(pointer, color = GoldCoin)
            }
        }

        if (!isSpinning && !locked) {
            Button(
                onClick = {
                    isSpinning = true
                    statusText = "Watch the Gold 300 zone! Tap LOCK TARGET when it aligns under the top pointer."
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("spin_start_button"),
                colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
            ) {
                Text("Start Precision Spin")
            }
        } else if (isSpinning && !locked) {
            Button(
                onClick = {
                    locked = true
                    isSpinning = false
                    scope.launch {
                        val extraBrake = 135f
                        rotation.animateTo(
                            targetValue = rotation.value + extraBrake,
                            animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing)
                        )
                        val normalized = ((360f - (rotation.value % 360f)) + 360f) % 360f
                        val sweep = 360f / sectors.size
                        val sectorIndex = (((normalized + sweep / 2f) % 360f) / sweep).toInt()
                            .coerceIn(0, sectors.lastIndex)
                        wonScore = sectors[sectorIndex]
                        statusText = "Locked on ${wonScore} pts sector!"
                        val duration = (System.currentTimeMillis() - startMs).coerceAtLeast(2500L)
                        onGameComplete(wonScore, duration)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("spin_lock_button"),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldReward)
            ) {
                Text("LOCK TARGET NOW")
            }
        } else {
            Text(
                text = "Locked Score: $wonScore pts",
                style = MaterialTheme.typography.titleLarge,
                color = GoldCoin
            )
        }
    }
}
