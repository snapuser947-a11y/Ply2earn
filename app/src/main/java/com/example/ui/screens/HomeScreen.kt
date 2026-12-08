package com.example.ui.screens

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ads.AdLoadState
import com.example.data.model.AppConfig
import com.example.data.model.DailyRewardClaim
import com.example.data.model.MiniGameId
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.Wallet
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.DeepSlateSurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedCardSurface
import com.example.ui.theme.EmeraldReward
import com.example.ui.theme.GoldCoin
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceBorder
import com.example.ui.viewmodel.Play2EarnViewModel
import java.util.Locale

@Composable
fun HomeScreen(
    userProfile: UserProfile?,
    wallet: Wallet?,
    appConfig: AppConfig,
    adLoadState: AdLoadState,
    cooldownSeconds: Long,
    todayKey: String,
    nextDailyClaimText: String,
    dailyRewardsState: UiState<List<DailyRewardClaim>>,
    isBusy: Boolean,
    isAdmin: Boolean,
    isBackendConfigured: Boolean,
    syncError: String?,
    onLaunchGame: (MiniGameId) -> Unit,
    onWatchAd: (Activity) -> Unit,
    onReloadAd: () -> Unit,
    onClaimDaily: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenAdmin: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val availableCoins = wallet?.availableCoins ?: userProfile?.coins ?: 0L
    val inrValue = availableCoins.toDouble() / appConfig.coinsPerInr.coerceAtLeast(1L).toDouble()
    val dailyHistory = (dailyRewardsState as? UiState.Success)?.data.orEmpty()
    val claimedToday = userProfile?.lastDailyClaimDate == todayKey ||
        dailyHistory.any { it.effectiveDate == todayKey }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(24.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_arcade_1796736336459),
                    contentDescription = "Play2Earn Hero Banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    ObsidianBg.copy(alpha = 0.25f),
                                    ObsidianBg.copy(alpha = 0.92f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Welcome, ${userProfile?.name ?: "Player"}",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White
                            )
                            Text(
                                text = "Skill Gaming & Rewards Hub",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ElectricBlue
                            )
                        }
                        if (isAdmin) {
                            OutlinedButton(
                                onClick = onOpenAdmin,
                                border = BorderStroke(1.dp, GoldCoin),
                                modifier = Modifier.testTag("home_admin_button")
                            ) {
                                Icon(
                                    Icons.Filled.AdminPanelSettings,
                                    contentDescription = "Admin",
                                    tint = GoldCoin,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(" Admin", color = GoldCoin)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(DeepSlateSurface.copy(alpha = 0.9f))
                            .clickable { onOpenWallet() }
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Filled.MonetizationOn,
                                contentDescription = "Coin Balance",
                                tint = GoldCoin,
                                modifier = Modifier.size(30.dp)
                            )
                            Column {
                                Text("Available Balance", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                                Text(
                                    "$availableCoins Coins",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = GoldCoin
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Redeemable", style = MaterialTheme.typography.labelSmall)
                            Text(
                                String.format(Locale.US, "₹%.2f", inrValue),
                                style = MaterialTheme.typography.titleLarge,
                                color = EmeraldReward
                            )
                        }
                    }
                }
            }
        }

        if (!syncError.isNullOrBlank()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CoralAlert.copy(alpha = 0.14f)),
                    border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = "Wallet sync notice: $syncError",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CoralAlert,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        if (!isBackendConfigured) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = NeonPurple.copy(alpha = 0.14f)),
                    border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = "Backend Cloud Functions URL is not configured: set CLOUD_FUNCTIONS_BASE_URL after deploying firebase/functions to enable atomic coin & UPI settlement.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        // Daily Bonus + Quick Rewarded Ad Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    modifier = Modifier.weight(1f),
                    colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
                    border = BorderStroke(1.dp, SurfaceBorder),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = EmeraldReward)
                            Text("Daily Bonus", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "+${Play2EarnViewModel.DAILY_BONUS_COINS} Coins / Day",
                            style = MaterialTheme.typography.headlineSmall,
                            color = GoldCoin
                        )
                        Text(
                            text = if (claimedToday) "Next: $nextDailyClaimText" else "Today's reward ready",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onClaimDaily,
                            enabled = !claimedToday && !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_daily_claim_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldReward)
                        ) {
                            Text(if (claimedToday) "Claimed Today" else "Claim Bonus")
                        }
                    }
                }

                Card(
                    modifier = Modifier.weight(1f),
                    colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
                    border = BorderStroke(1.dp, SurfaceBorder),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.PlayCircle, contentDescription = null, tint = ElectricBlue)
                            Text("Rewarded Ad", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "+${appConfig.adRewardCoins} Coins / Ad",
                            style = MaterialTheme.typography.headlineSmall,
                            color = ElectricBlue
                        )
                        when (adLoadState) {
                            is AdLoadState.Loading -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    Text("Loading ad...", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            is AdLoadState.Error -> {
                                Text(
                                    text = adLoadState.message,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CoralAlert,
                                    maxLines = 2
                                )
                            }
                            AdLoadState.Ready -> {
                                Text(
                                    text = "SSV Ad Ready",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldReward
                                )
                            }
                            AdLoadState.Idle -> Unit
                        }

                        if (adLoadState is AdLoadState.Error) {
                            OutlinedButton(
                                onClick = onReloadAd,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_retry_ad_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Retry Ad", modifier = Modifier.size(16.dp))
                                Text(" Retry Ad")
                            }
                        } else {
                            Button(
                                onClick = { if (activity != null) onWatchAd(activity) },
                                enabled = activity != null && cooldownSeconds == 0L && adLoadState !is AdLoadState.Loading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_watch_ad_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                            ) {
                                Text(
                                    when {
                                        cooldownSeconds > 0L -> "Wait ${cooldownSeconds}s"
                                        adLoadState is AdLoadState.Loading -> "Loading..."
                                        else -> "Watch Ad"
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Daily Earnings Meter
        item {
            val dailyEarned = userProfile?.dailyCoinsEarned ?: 0L
            val dailyCap = appConfig.dailyGameCoinLimit.coerceAtLeast(1L)
            Card(
                colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
                border = BorderStroke(1.dp, SurfaceBorder),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Daily Skill Cap", style = MaterialTheme.typography.titleMedium)
                        Text("$dailyEarned / $dailyCap Coins", style = MaterialTheme.typography.labelLarge, color = NeonCyan)
                    }
                    LinearProgressIndicator(
                        progress = { (dailyEarned.toFloat() / dailyCap.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        color = NeonCyan,
                        trackColor = SurfaceBorder
                    )
                }
            }
        }

        // Featured Mini-Games Strip
        item {
            Text("Skill Mini-Games", style = MaterialTheme.typography.titleLarge)
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(MiniGameId.entries) { game ->
                    Card(
                        modifier = Modifier
                            .size(width = 210.dp, height = 165.dp)
                            .clickable { onLaunchGame(game) },
                        colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
                        border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.SportsEsports,
                                    contentDescription = game.title,
                                    tint = ElectricBlue
                                )
                                Text(
                                    text = "Up to ${game.maxRewardCoins}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GoldCoin
                                )
                            }
                            Column {
                                Text(game.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    game.category,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = EmeraldReward, modifier = Modifier.size(16.dp))
                                Text("Play Now", style = MaterialTheme.typography.labelLarge, color = EmeraldReward)
                            }
                        }
                    }
                }
            }
        }
    }
}
