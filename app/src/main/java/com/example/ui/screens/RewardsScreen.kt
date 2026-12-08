package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ads.AdLoadState
import com.example.data.model.AdReward
import com.example.data.model.AppConfig
import com.example.data.model.DailyRewardClaim
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.Wallet
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedCardSurface
import com.example.ui.theme.EmeraldReward
import com.example.ui.theme.GoldCoin
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceBorder
import com.example.ui.viewmodel.Play2EarnViewModel
import java.util.Locale

@Composable
fun RewardsScreen(
    userProfile: UserProfile?,
    wallet: Wallet?,
    appConfig: AppConfig,
    adLoadState: AdLoadState,
    cooldownSeconds: Long,
    todayKey: String,
    nextDailyClaimText: String,
    dailyClaimMessage: String?,
    isBusy: Boolean,
    adRewardsState: UiState<List<AdReward>>,
    dailyRewardsState: UiState<List<DailyRewardClaim>>,
    onWatchAd: (Activity) -> Unit,
    onReloadAd: () -> Unit,
    onClaimDaily: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val availableCoins = wallet?.availableCoins ?: userProfile?.coins ?: 0L
    val redeemableInr = availableCoins.toDouble() / appConfig.coinsPerInr.coerceAtLeast(1L).toDouble()
    val dailyAdsWatched = userProfile?.dailyAdsWatched ?: 0L
    val dailyAdLimit = appConfig.dailyAdLimit.coerceAtLeast(1L)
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
                    .height(155.dp)
                    .clip(RoundedCornerShape(22.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_rewards_vault_1796736339652),
                    contentDescription = "Rewards Vault",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, ObsidianBg.copy(alpha = 0.9f))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Text("Rewards & AdMob SSV Vault", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Text(
                        String.format(Locale.US, "Wallet: %d Coins (₹%.2f) • Verified server-side", availableCoins, redeemableInr),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ElectricBlue
                    )
                }
            }
        }

        // AdMob Rewarded Ads Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
                border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Rewarded Video Ads", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "1 completed ad = +${appConfig.adRewardCoins} Coins (SSV)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = GoldCoin
                            )
                        }
                        IconButton(onClick = onReloadAd) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Reload Ad", tint = ElectricBlue)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Daily Ads Watched", style = MaterialTheme.typography.bodyMedium)
                        Text("$dailyAdsWatched / $dailyAdLimit", style = MaterialTheme.typography.labelLarge, color = ElectricBlue)
                    }
                    LinearProgressIndicator(
                        progress = { (dailyAdsWatched.toFloat() / dailyAdLimit.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        color = ElectricBlue,
                        trackColor = SurfaceBorder
                    )

                    when (adLoadState) {
                        is AdLoadState.Loading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("Loading AdMob rewarded video...", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        is AdLoadState.Error -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Ad unavailable: ${adLoadState.message}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CoralAlert
                                )
                                OutlinedButton(
                                    onClick = onReloadAd,
                                    border = BorderStroke(1.dp, ElectricBlue),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("retry_ad_button")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Retry Ad", tint = ElectricBlue, modifier = Modifier.padding(end = 6.dp))
                                    Text("Retry Loading Ad", color = ElectricBlue)
                                }
                            }
                        }
                        AdLoadState.Ready -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Filled.Verified, contentDescription = null, tint = EmeraldReward)
                                Text("AdMob Rewarded Video Ready (SSV Enabled)", style = MaterialTheme.typography.bodyMedium, color = EmeraldReward)
                            }
                        }
                        AdLoadState.Idle -> Unit
                    }

                    Button(
                        onClick = { if (activity != null) onWatchAd(activity) },
                        enabled = activity != null && cooldownSeconds == 0L && dailyAdsWatched < dailyAdLimit && adLoadState !is AdLoadState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("watch_ad_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                    ) {
                        Icon(Icons.Filled.PlayCircle, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                        Text(
                            when {
                                dailyAdsWatched >= dailyAdLimit -> "Daily Limit Reached"
                                cooldownSeconds > 0L -> "Cooldown Active (${cooldownSeconds}s)"
                                adLoadState is AdLoadState.Loading -> "Loading Rewarded Ad..."
                                else -> stringResource(R.string.watch_ad_earn)
                            }
                        )
                    }

                    Text(
                        "Policy Notice: Watching ads is optional. Clicking ads or closing videos early never grants rewards.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Daily Bonus Card (5 Coins per server calendar day)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
                border = BorderStroke(1.dp, SurfaceBorder),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = EmeraldReward)
                            Column {
                                Text("Daily Bonus", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Today's Reward: +${Play2EarnViewModel.DAILY_BONUS_COINS} Coins",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = GoldCoin
                                )
                            }
                        }
                        Text(
                            text = if (claimedToday) "CLAIMED" else "AVAILABLE",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (claimedToday) EmeraldReward else ElectricBlue
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val activeDay = ((userProfile?.streakDays ?: 0L) % 7L).toInt()
                        (1..7).forEach { day ->
                            val reached = day <= activeDay
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (reached) EmeraldReward.copy(alpha = 0.25f) else SurfaceBorder)
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("D$day", style = MaterialTheme.typography.labelSmall, color = if (reached) EmeraldReward else Color.White)
                            }
                        }
                    }

                    Text(
                        text = if (claimedToday) {
                            "Claimed for $todayKey • Next eligible claim in $nextDailyClaimText"
                        } else {
                            "Ready to claim (+${Play2EarnViewModel.DAILY_BONUS_COINS} Coins) • Server date: $todayKey UTC"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (!dailyClaimMessage.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldReward, modifier = Modifier.size(18.dp))
                            Text(dailyClaimMessage, style = MaterialTheme.typography.bodyMedium, color = EmeraldReward)
                        }
                    }

                    Button(
                        onClick = onClaimDaily,
                        enabled = !claimedToday && !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rewards_daily_claim_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldReward)
                    ) {
                        Text(
                            when {
                                isBusy -> "Verifying Claim..."
                                claimedToday -> "Claimed Today (+${Play2EarnViewModel.DAILY_BONUS_COINS} Coins)"
                                else -> "Claim Bonus (+${Play2EarnViewModel.DAILY_BONUS_COINS} Coins)"
                            }
                        )
                    }
                }
            }
        }

        // Referral Card
        item {
            val code = userProfile?.referralCode ?: "PLAY2EARN"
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
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Invite Friends", style = MaterialTheme.typography.titleMedium)
                        Text("Your Code: $code", style = MaterialTheme.typography.titleLarge, color = ElectricBlue)
                    }
                    OutlinedButton(onClick = {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Join Play2Earn skill games! Use my referral code: $code"
                            )
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share Referral Code"))
                    }) {
                        Icon(Icons.Filled.Share, contentDescription = "Share Code")
                        Text(" Share")
                    }
                }
            }
        }

        // Daily Reward History
        item {
            Text("Daily Bonus History", style = MaterialTheme.typography.titleLarge)
        }

        when (dailyRewardsState) {
            is UiState.Loading -> item { Text("Loading daily bonus history...") }
            is UiState.Error -> item { Text(dailyRewardsState.message, color = CoralAlert) }
            is UiState.Success -> {
                if (dailyRewardsState.data.isEmpty()) {
                    item {
                        Text(
                            "No daily bonuses claimed yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(dailyRewardsState.data.take(15)) { claim ->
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
                                    Text("Date: ${claim.effectiveDate}", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        if (claim.transactionId.isNotBlank()) "Tx: ${claim.transactionId}" else "Verified Daily Claim",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricBlue
                                    )
                                }
                                Text("+${claim.coinsAwarded} Coins", style = MaterialTheme.typography.titleMedium, color = EmeraldReward)
                            }
                        }
                    }
                }
            }
        }

        item {
            Text("SSV Verified Ad History", style = MaterialTheme.typography.titleLarge)
        }

        when (adRewardsState) {
            is UiState.Loading -> item { Text("Loading ad history...") }
            is UiState.Error -> item { Text(adRewardsState.message, color = CoralAlert) }
            is UiState.Success -> {
                if (adRewardsState.data.isEmpty()) {
                    item {
                        Text(
                            "No SSV ad rewards credited yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(adRewardsState.data.take(15)) { ad ->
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
                                    Text("Tx: ${ad.transactionId.take(16)}", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        if (ad.ssvVerified) "SSV Verified" else "Pending",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldReward
                                    )
                                }
                                Text("+${ad.rewardAmount} ${ad.rewardItem}", style = MaterialTheme.typography.titleMedium, color = GoldCoin)
                            }
                        }
                    }
                }
            }
        }
    }
}
