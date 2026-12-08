package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AppConfig
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WalletTransaction
import com.example.data.model.WithdrawalRequest
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.DeepSlateSurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElevatedCardSurface
import com.example.ui.theme.EmeraldReward
import com.example.ui.theme.GoldCoin
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceBorder
import java.util.Locale

@Composable
fun AdminDashboardScreen(
    isAdmin: Boolean,
    usersState: UiState<List<UserProfile>>,
    withdrawalsState: UiState<List<WithdrawalRequest>>,
    transactionsState: UiState<List<WalletTransaction>>,
    appConfig: AppConfig,
    onProcessWithdrawal: (id: String, newStatus: String, ref: String?, note: String?) -> Unit,
    onToggleUserStatus: (uid: String, currentStatus: String) -> Unit,
    onSaveConfig: (AppConfig) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var paidTargetWithdrawal by remember { mutableStateOf<WithdrawalRequest?>(null) }
    var payoutReferenceInput by remember { mutableStateOf("") }

    if (!isAdmin) {
        Scaffold(containerColor = ObsidianBg) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Access Restricted", style = MaterialTheme.typography.headlineSmall, color = CoralAlert)
                Text(
                    "Admin access requires server-verified custom claims or an /admins/{uid} entry.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
                Button(onClick = onBack) { Text("Back") }
            }
        }
        return
    }

    val users = (usersState as? UiState.Success)?.data ?: emptyList()
    val withdrawals = (withdrawalsState as? UiState.Success)?.data ?: emptyList()
    val transactions = (transactionsState as? UiState.Success)?.data ?: emptyList()

    val activeUsersCount = users.count { it.accountStatus == "ACTIVE" }
    val totalCoinsDistributed = users.sumOf { it.totalEarnedCoins }
    val adRewardsCount = transactions.count { it.type == "AD_REWARD" }

    Scaffold(
        containerColor = ObsidianBg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column {
                    Text("Admin Control Panel", style = MaterialTheme.typography.titleLarge)
                    Text("Verified Server Claims & Rules Protected", style = MaterialTheme.typography.labelSmall, color = EmeraldReward)
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AdminMetricCard("Users", "${users.size} ($activeUsersCount active)", ElectricBlue, Modifier.weight(1f))
                    AdminMetricCard("Coins Distributed", "$totalCoinsDistributed", GoldCoin, Modifier.weight(1f))
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AdminMetricCard("SSV Ads", "$adRewardsCount", NeonPurple, Modifier.weight(1f))
                    AdminMetricCard("Pending Payouts", "${withdrawals.count { it.status == "PENDING" }}", EmeraldReward, Modifier.weight(1f))
                }
            }

            item {
                TabRow(selectedTabIndex = selectedTab, containerColor = ElevatedCardSurface) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Payouts") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Users") })
                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Ledger") })
                    Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("Settings") })
                }
            }

            when (selectedTab) {
                0 -> {
                    items(withdrawals) { wd ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
                            border = BorderStroke(1.dp, SurfaceBorder),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        String.format(Locale.US, "₹%.2f • %s", wd.amountInr, wd.upiId),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(wd.status, style = MaterialTheme.typography.labelLarge, color = GoldCoin)
                                }
                                Text("UID: ${wd.userId}", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                                if (wd.status in listOf("PENDING", "APPROVED", "PROCESSING")) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (wd.status == "PENDING") {
                                            OutlinedButton(
                                                onClick = { onProcessWithdrawal(wd.id, "APPROVED", null, "Approved by admin") },
                                                modifier = Modifier.weight(1f)
                                            ) { Text("Approve") }
                                        }
                                        if (wd.status == "APPROVED") {
                                            OutlinedButton(
                                                onClick = { onProcessWithdrawal(wd.id, "PROCESSING", null, "Processing payout") },
                                                modifier = Modifier.weight(1f)
                                            ) { Text("Process") }
                                        }
                                        Button(
                                            onClick = {
                                                payoutReferenceInput = ""
                                                paidTargetWithdrawal = wd
                                            },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldReward)
                                        ) { Text("Mark Paid") }
                                        OutlinedButton(
                                            onClick = { onProcessWithdrawal(wd.id, "REJECTED", null, "Rejected by admin") },
                                            border = BorderStroke(1.dp, CoralAlert),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Reject", color = CoralAlert) }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    items(users) { u ->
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
                                    Text(u.name, style = MaterialTheme.typography.titleMedium)
                                    Text(u.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("Coins: ${u.coins} • ${u.accountStatus}", style = MaterialTheme.typography.labelSmall, color = GoldCoin)
                                }
                                OutlinedButton(onClick = { onToggleUserStatus(u.userId, u.accountStatus) }) {
                                    Text(if (u.accountStatus == "ACTIVE") "Suspend" else "Activate")
                                }
                            }
                        }
                    }
                }
                2 -> {
                    items(transactions.take(40)) { tx ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
                            border = BorderStroke(1.dp, SurfaceBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tx.description, style = MaterialTheme.typography.bodyLarge)
                                    Text("${tx.userId.take(10)} • ${tx.type}", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                                }
                                Text(
                                    "${if (tx.direction == "CREDIT") "+" else "-"}${tx.amountCoins}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (tx.direction == "CREDIT") EmeraldReward else CoralAlert
                                )
                            }
                        }
                    }
                }
                3 -> {
                    item {
                        AdminConfigEditor(appConfig = appConfig, onSaveConfig = onSaveConfig)
                    }
                }
            }
        }
    }

    paidTargetWithdrawal?.let { target ->
        val cleanRef = payoutReferenceInput.trim()
        val isRealRef = cleanRef.length >= 4 && !cleanRef.lowercase().startsWith("test")
        AlertDialog(
            onDismissRequest = { paidTargetWithdrawal = null },
            containerColor = DeepSlateSurface,
            title = { Text("Confirm Verified Payout") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Never mark test withdrawals as real payments. Enter verified gateway UTR reference (non-test):")
                    OutlinedTextField(
                        value = payoutReferenceInput,
                        onValueChange = { payoutReferenceInput = it },
                        label = { Text("Payout UTR / Reference ID") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onProcessWithdrawal(target.id, "PAID", payoutReferenceInput, "Payout confirmed")
                        paidTargetWithdrawal = null
                    },
                    enabled = isRealRef,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldReward)
                ) {
                    Text("Confirm Paid")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { paidTargetWithdrawal = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AdminMetricCard(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
        border = BorderStroke(1.dp, SurfaceBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = accent)
            Text(value, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun AdminConfigEditor(
    appConfig: AppConfig,
    onSaveConfig: (AppConfig) -> Unit
) {
    var minWithdrawal by remember(appConfig.minWithdrawalInr) { mutableStateOf(appConfig.minWithdrawalInr.toString()) }
    var adCoins by remember(appConfig.adRewardCoins) { mutableStateOf(appConfig.adRewardCoins.toString()) }
    var dailyAdLimit by remember(appConfig.dailyAdLimit) { mutableStateOf(appConfig.dailyAdLimit.toString()) }
    var adCooldown by remember(appConfig.adCooldownSeconds) { mutableStateOf(appConfig.adCooldownSeconds.toString()) }
    var dailyGameLimit by remember(appConfig.dailyGameCoinLimit) { mutableStateOf(appConfig.dailyGameCoinLimit.toString()) }
    var maintenance by remember(appConfig.maintenanceMode) { mutableStateOf(appConfig.maintenanceMode) }

    Card(
        colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
        border = BorderStroke(1.dp, SurfaceBorder),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Global Limits & App Config", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(value = minWithdrawal, onValueChange = { minWithdrawal = it.filter(Char::isDigit) }, label = { Text("Min Withdrawal (INR)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = adCoins, onValueChange = { adCoins = it.filter(Char::isDigit) }, label = { Text("Coins per Rewarded Ad") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = dailyAdLimit, onValueChange = { dailyAdLimit = it.filter(Char::isDigit) }, label = { Text("Daily Ad Limit") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = adCooldown, onValueChange = { adCooldown = it.filter(Char::isDigit) }, label = { Text("Ad Cooldown (seconds)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = dailyGameLimit, onValueChange = { dailyGameLimit = it.filter(Char::isDigit) }, label = { Text("Daily Game Coin Cap") }, modifier = Modifier.fillMaxWidth())
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Maintenance Mode", style = MaterialTheme.typography.titleMedium)
                Switch(checked = maintenance, onCheckedChange = { maintenance = it })
            }
            Button(
                onClick = {
                    onSaveConfig(
                        appConfig.copy(
                            minWithdrawalInr = minWithdrawal.toLongOrNull() ?: 50L,
                            adRewardCoins = adCoins.toLongOrNull() ?: 10L,
                            dailyAdLimit = dailyAdLimit.toLongOrNull() ?: 10L,
                            adCooldownSeconds = adCooldown.toLongOrNull() ?: 45L,
                            dailyGameCoinLimit = dailyGameLimit.toLongOrNull() ?: 200L,
                            maintenanceMode = maintenance
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_save_config_button"),
                colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
            ) {
                Text("Save App Configuration")
            }
        }
    }
}
