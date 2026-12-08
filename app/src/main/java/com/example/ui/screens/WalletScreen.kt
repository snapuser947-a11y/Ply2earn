package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AdReward
import com.example.data.model.AppConfig
import com.example.data.model.DailyRewardClaim
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.Wallet
import com.example.data.model.WalletTransaction
import com.example.data.model.WithdrawalRequest
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedCardSurface
import com.example.ui.theme.EmeraldReward
import com.example.ui.theme.GoldCoin
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.SurfaceBorder
import com.example.ui.viewmodel.Play2EarnViewModel
import java.util.Locale

@Composable
fun WalletScreen(
    userProfile: UserProfile?,
    wallet: Wallet?,
    appConfig: AppConfig,
    transactionsState: UiState<List<WalletTransaction>>,
    withdrawalsState: UiState<List<WithdrawalRequest>>,
    adRewardsState: UiState<List<AdReward>>,
    dailyRewardsState: UiState<List<DailyRewardClaim>>,
    syncError: String?,
    isBusy: Boolean,
    onRequestWithdrawal: (upiId: String, amountInr: Double) -> Unit
) {
    var upiId by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("50") }
    var selectedTab by remember { mutableIntStateOf(0) }

    val availableCoins = wallet?.availableCoins ?: userProfile?.coins ?: 0L
    val totalCoins = wallet?.totalCoins ?: userProfile?.totalEarnedCoins ?: 0L
    val lockedCoins = wallet?.lockedCoins ?: 0L
    val redeemableInr = availableCoins.toDouble() / appConfig.coinsPerInr.coerceAtLeast(1L).toDouble()

    val adRewardsCoins = (adRewardsState as? UiState.Success)?.data?.sumOf { it.rewardAmount } ?: 0L
    val dailyBonusCoins = (dailyRewardsState as? UiState.Success)?.data?.sumOf { it.coinsAwarded } ?: 0L

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (!syncError.isNullOrBlank()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CoralAlert.copy(alpha = 0.14f)),
                    border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Sync Error: $syncError",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CoralAlert,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Color(0xFF311B92),
                                Color(0xFF0E4A6F)
                            )
                        )
                    )
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Play2Earn Wallet", style = MaterialTheme.typography.titleLarge, color = Color.White)
                        Icon(Icons.Filled.AccountBalanceWallet, contentDescription = "Wallet", tint = GoldCoin)
                    }
                    Text(
                        text = "$availableCoins Coins",
                        style = MaterialTheme.typography.displaySmall,
                        color = GoldCoin
                    )
                    Text(
                        text = String.format(Locale.US, "Redeemable Balance: ₹%.2f", redeemableInr),
                        style = MaterialTheme.typography.titleMedium,
                        color = EmeraldReward
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Total Earned", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                            Text("$totalCoins Coins", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("In Payout Review", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                            Text("$lockedCoins Coins", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Ad Rewards", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                            Text("+$adRewardsCoins Coins", style = MaterialTheme.typography.titleMedium, color = GoldCoin)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Daily Bonus", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                            Text("+$dailyBonusCoins Coins", style = MaterialTheme.typography.titleMedium, color = EmeraldReward)
                        }
                    }
                    Text(
                        text = stringResource(R.string.min_withdrawal_note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }

        // UPI Withdrawal Request Form
        item {
            val amt = amountText.toDoubleOrNull() ?: 0.0
            val coinsNeeded = (amt * appConfig.coinsPerInr).toLong()
            val validUpi = upiId.isBlank() || Play2EarnViewModel.UPI_REGEX.matches(upiId.trim())
            val meetsMin = amt >= appConfig.minWithdrawalInr
            val hasSufficientBalance = availableCoins >= coinsNeeded

            Card(
                colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
                border = BorderStroke(1.dp, SurfaceBorder),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("UPI Withdrawal (Test Mode / Admin Verified)", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        value = upiId,
                        onValueChange = { upiId = it },
                        label = { Text("Enter UPI ID (e.g., player@upi)") },
                        isError = !validUpi,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upi_id_input")
                    )
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { raw -> amountText = raw.filter { it.isDigit() }.take(5) },
                        label = { Text("Withdrawal Amount (INR, min ₹${appConfig.minWithdrawalInr})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = amountText.isNotEmpty() && !meetsMin,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("withdrawal_amount_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(50, 100, 250).forEach { preset ->
                            OutlinedButton(
                                onClick = { amountText = preset.toString() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("₹$preset")
                            }
                        }
                    }
                    Text(
                        text = "Coins required: $coinsNeeded Coins (Available: $availableCoins Coins)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (hasSufficientBalance) ElectricBlue else AmberWarning
                    )
                    Button(
                        onClick = { onRequestWithdrawal(upiId, amt) },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("request_withdrawal_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                    ) {
                        Text(if (isBusy) "Submitting..." else "Submit UPI Withdrawal Request")
                    }
                    Text(
                        text = "Test Mode: Requests enter PENDING status for admin approval. Never mark test withdrawals as real payments.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Ledger Tabs
        item {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = ElevatedCardSurface
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Transactions") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Earnings") }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Withdrawals") }
                )
            }
        }

        if (selectedTab == 0 || selectedTab == 1) {
            when (transactionsState) {
                is UiState.Loading -> item { Text("Loading ledger...") }
                is UiState.Error -> item { Text(transactionsState.message, color = CoralAlert) }
                is UiState.Success -> {
                    val items = if (selectedTab == 1) {
                        transactionsState.data.filter { it.direction == "CREDIT" }
                    } else {
                        transactionsState.data
                    }
                    if (items.isEmpty()) {
                        item {
                            Text(
                                "No ledger entries yet. Earn coins from mini-games, daily bonus, or rewarded ads.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(items) { tx ->
                            val isCredit = tx.direction == "CREDIT"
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
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tx.description, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${tx.type} • ${tx.status}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ElectricBlue
                                        )
                                    }
                                    Text(
                                        text = "${if (isCredit) "+" else "-"}${tx.amountCoins}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isCredit) EmeraldReward else CoralAlert
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            when (withdrawalsState) {
                is UiState.Loading -> item { Text("Loading withdrawals...") }
                is UiState.Error -> item { Text(withdrawalsState.message, color = CoralAlert) }
                is UiState.Success -> {
                    val wds = withdrawalsState.data
                    if (wds.isEmpty()) {
                        item {
                            Text(
                                "No UPI withdrawal requests yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(wds) { wd ->
                            val statusColor = when (wd.status) {
                                "PAID" -> EmeraldReward
                                "REJECTED" -> CoralAlert
                                "APPROVED", "PROCESSING" -> ElectricBlue
                                else -> AmberWarning
                            }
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
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            String.format(Locale.US, "₹%.2f → %s", wd.amountInr, wd.upiId),
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            "${wd.coinsDebited} Coins debited",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        wd.payoutReference?.let { ref ->
                                            Text("Ref: $ref", style = MaterialTheme.typography.labelSmall, color = EmeraldReward)
                                        }
                                    }
                                    Text(
                                        text = wd.status,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = statusColor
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
