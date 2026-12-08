package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ads.RewardedAdManager
import com.example.data.model.AppConfig
import com.example.data.model.MiniGameId
import com.example.data.model.UiState
import com.example.data.repository.Play2EarnRepository
import com.example.data.repository.authStateFlow
import com.example.ui.games.MiniGameArenaScreen
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.GamesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RewardsScreen
import com.example.ui.screens.WalletScreen
import com.example.ui.theme.DeepSlateSurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.Play2EarnViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging

private enum class BottomNavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
    GAMES("games", "Games", Icons.Filled.SportsEsports, Icons.Outlined.SportsEsports),
    WALLET("wallet", "Wallet", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    REWARDS("rewards", "Rewards", Icons.Filled.CardGiftcard, Icons.Outlined.CardGiftcard),
    PROFILE("profile", "Profile", Icons.Filled.Person, Icons.Outlined.Person)
}

@Composable
fun Play2EarnApp() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedPlay2EarnShell(currentUserId = user.uid)
        }
    }
}

@Composable
private fun AuthenticatedPlay2EarnShell(currentUserId: String) {
    val viewModel: Play2EarnViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                Play2EarnViewModel(
                    repository = Play2EarnRepository(db),
                    adManager = RewardedAdManager(app),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val userState by viewModel.userProfile.collectAsStateWithLifecycle()
    val walletState by viewModel.wallet.collectAsStateWithLifecycle()
    val transactionsState by viewModel.transactions.collectAsStateWithLifecycle()
    val gameHistoryState by viewModel.gameHistory.collectAsStateWithLifecycle()
    val adRewardsState by viewModel.adRewards.collectAsStateWithLifecycle()
    val withdrawalsState by viewModel.withdrawals.collectAsStateWithLifecycle()
    val dailyRewardsState by viewModel.dailyRewards.collectAsStateWithLifecycle()
    val appConfigState by viewModel.appConfig.collectAsStateWithLifecycle()
    val adLoadState by viewModel.adLoadState.collectAsStateWithLifecycle()
    val cooldownSeconds by viewModel.cooldownSecondsLeft.collectAsStateWithLifecycle()
    val nextDailyClaimText by viewModel.nextDailyClaimText.collectAsStateWithLifecycle()
    val dailyClaimMessage by viewModel.dailyClaimMessage.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val isBusy by viewModel.isActionBusy.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val adminUsersState by viewModel.adminUsers.collectAsStateWithLifecycle()
    val adminWithdrawalsState by viewModel.adminWithdrawals.collectAsStateWithLifecycle()
    val adminTransactionsState by viewModel.adminTransactions.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var activeGame by remember { mutableStateOf<MiniGameId?>(null) }
    var showAdminDashboard by remember { mutableStateOf(false) }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: BottomNavDestination.HOME.route

    // Sync FCM device token for authenticated user
    LaunchedEffect(currentUserId) {
        try {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                if (!token.isNullOrBlank()) {
                    viewModel.saveFcmToken(token)
                }
            }
        } catch (_: Exception) {
            // FCM unavailable on devices without Play Services
        }
    }

    LaunchedEffect(statusBanner) {
        val message = statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearBanner()
    }

    if (activeGame != null) {
        MiniGameArenaScreen(
            game = activeGame!!,
            onSubmitScore = { gameId, title, score, durationMs ->
                viewModel.submitGameRun(gameId, title, score, durationMs)
            },
            onExit = { activeGame = null }
        )
        return
    }

    if (showAdminDashboard) {
        AdminDashboardScreen(
            isAdmin = isAdmin,
            usersState = adminUsersState,
            withdrawalsState = adminWithdrawalsState,
            transactionsState = adminTransactionsState,
            appConfig = (appConfigState as? UiState.Success)?.data ?: AppConfig(),
            onProcessWithdrawal = viewModel::adminUpdateWithdrawal,
            onToggleUserStatus = viewModel::adminToggleUserSuspension,
            onSaveConfig = viewModel::adminSaveConfig,
            onBack = { showAdminDashboard = false }
        )
        return
    }

    val userProfile = (userState as? UiState.Success)?.data
    val wallet = (walletState as? UiState.Success)?.data
    val appConfig = (appConfigState as? UiState.Success)?.data ?: AppConfig()
    val syncError = (walletState as? UiState.Error)?.message ?: (userState as? UiState.Error)?.message

    Scaffold(
        containerColor = ObsidianBg,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = DeepSlateSurface,
                windowInsets = WindowInsets.navigationBars
            ) {
                BottomNavDestination.entries.forEach { dest ->
                    val selected = currentRoute == dest.route
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(dest.route) {
                                popUpTo(BottomNavDestination.HOME.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = dest.label
                            )
                        },
                        label = { Text(dest.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = ElectricBlue,
                            selectedTextColor = ElectricBlue,
                            indicatorColor = NeonPurple.copy(alpha = 0.25f),
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary
                        ),
                        modifier = Modifier.testTag("nav_${dest.route}")
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(modifier = Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = BottomNavDestination.HOME.route
                ) {
                    composable(BottomNavDestination.HOME.route) {
                        HomeScreen(
                            userProfile = userProfile,
                            wallet = wallet,
                            appConfig = appConfig,
                            adLoadState = adLoadState,
                            cooldownSeconds = cooldownSeconds,
                            todayKey = viewModel.todayKey(),
                            nextDailyClaimText = nextDailyClaimText,
                            dailyRewardsState = dailyRewardsState,
                            isBusy = isBusy,
                            isAdmin = isAdmin,
                            isBackendConfigured = viewModel.isBackendConfigured,
                            syncError = syncError,
                            onLaunchGame = { activeGame = it },
                            onWatchAd = viewModel::watchRewardedAd,
                            onReloadAd = viewModel::reloadAd,
                            onClaimDaily = viewModel::claimDailyCheckIn,
                            onOpenWallet = {
                                navController.navigate(BottomNavDestination.WALLET.route) {
                                    popUpTo(BottomNavDestination.HOME.route) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenAdmin = { showAdminDashboard = true }
                        )
                    }
                    composable(BottomNavDestination.GAMES.route) {
                        GamesScreen(
                            gameHistoryState = gameHistoryState,
                            onLaunchGame = { activeGame = it }
                        )
                    }
                    composable(BottomNavDestination.WALLET.route) {
                        WalletScreen(
                            userProfile = userProfile,
                            wallet = wallet,
                            appConfig = appConfig,
                            transactionsState = transactionsState,
                            withdrawalsState = withdrawalsState,
                            adRewardsState = adRewardsState,
                            dailyRewardsState = dailyRewardsState,
                            syncError = syncError,
                            isBusy = isBusy,
                            onRequestWithdrawal = viewModel::submitUpiWithdrawal
                        )
                    }
                    composable(BottomNavDestination.REWARDS.route) {
                        RewardsScreen(
                            userProfile = userProfile,
                            wallet = wallet,
                            appConfig = appConfig,
                            adLoadState = adLoadState,
                            cooldownSeconds = cooldownSeconds,
                            todayKey = viewModel.todayKey(),
                            nextDailyClaimText = nextDailyClaimText,
                            dailyClaimMessage = dailyClaimMessage,
                            isBusy = isBusy,
                            adRewardsState = adRewardsState,
                            dailyRewardsState = dailyRewardsState,
                            onWatchAd = viewModel::watchRewardedAd,
                            onReloadAd = viewModel::reloadAd,
                            onClaimDaily = viewModel::claimDailyCheckIn
                        )
                    }
                    composable(BottomNavDestination.PROFILE.route) {
                        ProfileScreen(
                            userProfile = userProfile,
                            currentUserId = currentUserId,
                            isAdmin = isAdmin,
                            onUpdateName = viewModel::updateProfileName,
                            onOpenAdmin = { showAdminDashboard = true },
                            onShowMessage = viewModel::showMessage
                        )
                    }
                }
            }
        }
    }
}
