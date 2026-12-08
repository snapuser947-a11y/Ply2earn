package com.example.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.DeepSlateSurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldReward
import com.example.ui.theme.GoldCoin
import com.example.ui.theme.NeonPurple
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

private data class GridBubble(
    val row: Int,
    val col: Int,
    val colorIndex: Int
)

private val BUBBLE_PALETTE = listOf(
    NeonPurple,
    ElectricBlue,
    EmeraldReward,
    GoldCoin,
    CoralAlert
)

@Composable
fun BubbleShooterGame(
    onGameComplete: (score: Int, durationMs: Long) -> Unit
) {
    val cols = 8
    val startMs = remember { System.currentTimeMillis() }
    val gridBubbles = remember {
        mutableStateListOf<GridBubble>().apply {
            for (r in 0 until 4) {
                for (c in 0 until cols) {
                    add(GridBubble(r, c, Random.nextInt(BUBBLE_PALETTE.size)))
                }
            }
        }
    }

    var score by remember { mutableIntStateOf(0) }
    var shotsLeft by remember { mutableIntStateOf(15) }
    var nextColor by remember { mutableIntStateOf(Random.nextInt(BUBBLE_PALETTE.size)) }
    var aimAngleRad by remember { mutableFloatStateOf((-Math.PI / 2.0).toFloat()) }
    var projectilePos by remember { mutableStateOf<Offset?>(null) }
    var projectileVel by remember { mutableStateOf(Offset.Zero) }
    var canvasWidth by remember { mutableFloatStateOf(0f) }
    var canvasHeight by remember { mutableFloatStateOf(0f) }
    var finished by remember { mutableStateOf(false) }

    fun finishGame() {
        if (!finished) {
            finished = true
            val duration = (System.currentTimeMillis() - startMs).coerceAtLeast(5000L)
            onGameComplete(score.coerceIn(0, 1000), duration)
        }
    }

    fun popMatchingCluster(startRow: Int, startCol: Int, colorIdx: Int) {
        val visited = mutableSetOf<Pair<Int, Int>>()
        val queue = ArrayDeque<Pair<Int, Int>>()
        queue.add(startRow to startCol)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            if (!visited.add(cur)) continue
            val neighbors = listOf(
                cur.first - 1 to cur.second,
                cur.first + 1 to cur.second,
                cur.first to cur.second - 1,
                cur.first to cur.second + 1
            )
            for (n in neighbors) {
                if (n !in visited && gridBubbles.any { it.row == n.first && it.col == n.second && it.colorIndex == colorIdx }) {
                    queue.add(n)
                }
            }
        }
        if (visited.size >= 3) {
            gridBubbles.removeAll { (it.row to it.col) in visited }
            score += visited.size * 35
        } else {
            score += 10
        }
    }

    // Physics loop when projectile is in flight
    LaunchedEffect(projectilePos != null) {
        while (projectilePos != null && canvasWidth > 0f) {
            val bubbleRadius = canvasWidth / (cols * 2f)
            val current = projectilePos ?: break
            var nextX = current.x + projectileVel.x
            var nextY = current.y + projectileVel.y
            var vx = projectileVel.x
            val vy = projectileVel.y

            if (nextX - bubbleRadius <= 0f) {
                nextX = bubbleRadius
                vx = -vx
            } else if (nextX + bubbleRadius >= canvasWidth) {
                nextX = canvasWidth - bubbleRadius
                vx = -vx
            }

            // Check collision with existing bubbles or ceiling
            val hitBubble = gridBubbles.firstOrNull { gb ->
                val gx = gb.col * (bubbleRadius * 2f) + bubbleRadius
                val gy = gb.row * (bubbleRadius * 2f) + bubbleRadius
                hypot(gx - nextX, gy - nextY) <= bubbleRadius * 1.9f
            }

            if (nextY - bubbleRadius <= 0f || hitBubble != null) {
                val targetRow = ((nextY - bubbleRadius) / (bubbleRadius * 2f)).toInt().coerceIn(0, 10)
                val targetCol = ((nextX - bubbleRadius) / (bubbleRadius * 2f)).toInt().coerceIn(0, cols - 1)
                var placeRow = targetRow
                while (gridBubbles.any { it.row == placeRow && it.col == targetCol } && placeRow < 11) {
                    placeRow++
                }
                val placedColor = nextColor
                gridBubbles.add(GridBubble(placeRow, targetCol, placedColor))
                popMatchingCluster(placeRow, targetCol, placedColor)

                projectilePos = null
                shotsLeft--
                nextColor = Random.nextInt(BUBBLE_PALETTE.size)
                if (shotsLeft <= 0 || gridBubbles.isEmpty()) {
                    finishGame()
                }
            } else if (nextY > canvasHeight) {
                projectilePos = null
                shotsLeft--
                if (shotsLeft <= 0) finishGame()
            } else {
                projectilePos = Offset(nextX, nextY)
                projectileVel = Offset(vx, vy)
            }
            delay(16L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Score: $score", style = MaterialTheme.typography.titleMedium, color = GoldCoin)
            Text("Shots Left: $shotsLeft", style = MaterialTheme.typography.titleMedium, color = ElectricBlue)
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(DeepSlateSurface)
                .testTag("bubble_shooter_canvas")
                .pointerInput(finished, projectilePos != null) {
                    detectTapGestures { tap ->
                        if (finished || projectilePos != null || shotsLeft <= 0) return@detectTapGestures
                        val launcher = Offset(size.width / 2f, size.height - 48f)
                        val dx = tap.x - launcher.x
                        val dy = (tap.y - launcher.y).coerceAtMost(-40f)
                        aimAngleRad = atan2(dy, dx)
                        val speed = 22f
                        projectilePos = launcher
                        projectileVel = Offset(cos(aimAngleRad) * speed, sin(aimAngleRad) * speed)
                    }
                }
        ) {
            canvasWidth = size.width
            canvasHeight = size.height
            val bubbleRadius = size.width / (cols * 2f)

            // Draw grid bubbles
            gridBubbles.forEach { gb ->
                val cx = gb.col * (bubbleRadius * 2f) + bubbleRadius
                val cy = gb.row * (bubbleRadius * 2f) + bubbleRadius
                val color = BUBBLE_PALETTE[gb.colorIndex]
                drawCircle(color = color, radius = bubbleRadius * 0.88f, center = Offset(cx, cy))
                drawCircle(
                    color = Color.White.copy(alpha = 0.35f),
                    radius = bubbleRadius * 0.28f,
                    center = Offset(cx - bubbleRadius * 0.25f, cy - bubbleRadius * 0.25f)
                )
            }

            // Aim guide
            val launcher = Offset(size.width / 2f, size.height - 48f)
            val guideEnd = Offset(
                launcher.x + cos(aimAngleRad) * 260f,
                launcher.y + sin(aimAngleRad) * 260f
            )
            drawLine(
                color = Color.White.copy(alpha = 0.45f),
                start = launcher,
                end = guideEnd,
                strokeWidth = 4f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f))
            )

            // Flying projectile or loaded bubble
            val activeCenter = projectilePos ?: launcher
            drawCircle(
                color = BUBBLE_PALETTE[nextColor],
                radius = bubbleRadius * 0.88f,
                center = activeCenter
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.5f),
                radius = bubbleRadius * 0.92f,
                center = launcher,
                style = Stroke(width = 3f)
            )
        }

        Button(
            onClick = { finishGame() },
            enabled = !finished,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
        ) {
            Text("Finish & Submit Score ($score pts)")
        }
    }
}
