package com.example.ui.viewmodel

import android.app.Activity
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ads.AdLoadState
import com.example.ads.RewardedAdManager
import com.example.data.model.AdReward
import com.example.data.model.AppConfig
import com.example.data.model.DailyRewardClaim
import com.example.data.model.GameHistory
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.Wallet
import com.example.data.model.WalletTransaction
import com.example.data.model.WithdrawalRequest
import com.example.data.remote.CloudFunctionsClient
import com.example.data.repository.Play2EarnRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class Play2EarnViewModel(
    private val repository: Play2EarnRepository,
    private val adManager: RewardedAdManager,
    val currentUserId: String
) : ViewModel() {

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _dailyClaimMessage = MutableStateFlow<String?>(null)
    val dailyClaimMessage: StateFlow<String?> = _dailyClaimMessage.asStateFlow()

    private val _cooldownSecondsLeft = MutableStateFlow(0L)
    val cooldownSecondsLeft: StateFlow<Long> = _cooldownSecondsLeft.asStateFlow()

    private val _nextDailyClaimText = MutableStateFlow(formatNextUtcClaimCountdown())
    val nextDailyClaimText: StateFlow<String> = _nextDailyClaimText.asStateFlow()

    private val _isActionBusy = MutableStateFlow(false)
    val isActionBusy: StateFlow<Boolean> = _isActionBusy.asStateFlow()

    val adLoadState: StateFlow<AdLoadState> = adManager.adState
    val isBackendConfigured: Boolean = CloudFunctionsClient.isConfigured()

    private fun <T> Flow<T>.toUiState(tag: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Stream error in $tag", rootError)
                emit(UiState.Error(rootError.message ?: "Unable to sync $tag"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val userProfile: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toUiState("profile")

    val wallet: StateFlow<UiState<Wallet?>> =
        repository.observeWallet(currentUserId).toUiState("wallet")

    val transactions: StateFlow<UiState<List<WalletTransaction>>> =
        repository.observeTransactions(currentUserId).toUiState("transactions")

    val gameHistory: StateFlow<UiState<List<GameHistory>>> =
        repository.observeGameHistory(currentUserId).toUiState("game_history")

    val adRewards: StateFlow<UiState<List<AdReward>>> =
        repository.observeAdRewards(currentUserId).toUiState("ad_rewards")

    val withdrawals: StateFlow<UiState<List<WithdrawalRequest>>> =
        repository.observeWithdrawals(currentUserId).toUiState("withdrawals")

    val dailyRewards: StateFlow<UiState<List<DailyRewardClaim>>> =
        repository.observeDailyRewards(currentUserId).toUiState("daily_rewards")

    val appConfig: StateFlow<UiState<AppConfig>> =
        repository.observeAppConfig().toUiState("app_config")

    init {
        viewModelScope.launch {
            repository.ensureUserInitialized()
            _isAdmin.value = repository.checkIsAdmin(currentUserId)
            adManager.loadRewardedAd(currentUserId)
        }
        viewModelScope.launch {
            while (true) {
                val nowMs = System.currentTimeMillis()
                val user = (userProfile.value as? UiState.Success)?.data
                val cfg = (appConfig.value as? UiState.Success)?.data ?: AppConfig()
                val lastAtMs = user?.lastAdWatchedAt?.toDate()?.time ?: 0L
                if (lastAtMs > 0L) {
                    val elapsedSec = (nowMs - lastAtMs) / 1000L
                    _cooldownSecondsLeft.value = (cfg.adCooldownSeconds - elapsedSec).coerceAtLeast(0L)
                } else {
                    _cooldownSecondsLeft.value = 0L
                }
                _nextDailyClaimText.value = formatNextUtcClaimCountdown(nowMs)
                delay(1000L)
            }
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun showMessage(message: String) {
        _statusBanner.value = message
    }

    fun saveFcmToken(token: String) {
        viewModelScope.launch {
            repository.saveFcmToken(token)
        }
    }

    fun todayKey(): String = utcTodayKey()

    fun updateProfileName(name: String) {
        viewModelScope.launch {
            _isActionBusy.value = true
            val res = repository.updateDisplayName(name)
            _isActionBusy.value = false
            _statusBanner.value = res.fold(
                onSuccess = { "Display name updated." },
                onFailure = { it.localizedMessage ?: "Failed to update name." }
            )
        }
    }

    fun submitGameRun(gameId: String, gameTitle: String, score: Int, durationMs: Long) {
        viewModelScope.launch {
            _isActionBusy.value = true
            val res = repository.submitGameSession(gameId, gameTitle, score, durationMs)
            _isActionBusy.value = false
            _statusBanner.value = res.fold(
                onSuccess = { it },
                onFailure = { it.localizedMessage ?: "Could not verify game session." }
            )
        }
    }

    fun claimDailyCheckIn() {
        if (_isActionBusy.value) return
        viewModelScope.launch {
            _isActionBusy.value = true
            val res = repository.claimDailyReward()
            _isActionBusy.value = false
            res.fold(
                onSuccess = { msg ->
                    _dailyClaimMessage.value = msg
                    _statusBanner.value = msg
                },
                onFailure = { err ->
                    val errMsg = err.localizedMessage ?: "Daily bonus unavailable."
                    _dailyClaimMessage.value = errMsg
                    _statusBanner.value = errMsg
                }
            )
        }
    }

    fun watchRewardedAd(activity: Activity) {
        val user = (userProfile.value as? UiState.Success)?.data
        val cfg = (appConfig.value as? UiState.Success)?.data ?: AppConfig()

        if (_cooldownSecondsLeft.value > 0L) {
            _statusBanner.value = "Ad cooldown active: wait ${_cooldownSecondsLeft.value}s."
            return
        }
        val watchedToday = user?.dailyAdsWatched ?: 0L
        if (watchedToday >= cfg.dailyAdLimit) {
            _statusBanner.value = "Daily rewarded ad limit reached (${cfg.dailyAdLimit}/${cfg.dailyAdLimit})."
            return
        }

        if (adManager.adState.value !is AdLoadState.Ready) {
            adManager.loadRewardedAd(currentUserId, forceRetry = true)
            _statusBanner.value = "Loading rewarded video ad... Please try again once ready."
            return
        }

        adManager.showRewardedAd(
            activity = activity,
            userId = currentUserId,
            onAdCompleted = { _, _, ssvNonce ->
                _statusBanner.value = "Ad completed! Verifying AdMob SSV reward (+${cfg.adRewardCoins} Coins)..."
                viewModelScope.launch {
                    if (!isBackendConfigured) {
                        _statusBanner.value = "Ad completed! Deploy firebase/functions & set AdMob SSV URL to credit +${cfg.adRewardCoins} Coins."
                        return@launch
                    }
                    delay(1500L)
                    val check = repository.verifyAdRewardStatus(ssvNonce, adManager.activeAdUnitId)
                    check.fold(
                        onSuccess = { body ->
                            _statusBanner.value = if (body.verified) {
                                "AdMob SSV verified! +${body.coinsAwarded} Coins credited to your wallet."
                            } else {
                                body.message ?: "Waiting for AdMob SSV server callback to credit +${cfg.adRewardCoins} Coins."
                            }
                        },
                        onFailure = { err ->
                            _statusBanner.value = err.localizedMessage
                                ?: "Waiting for AdMob SSV server callback (+${cfg.adRewardCoins} Coins)."
                        }
                    )
                }
            },
            onAdDismissedIncomplete = {
                _statusBanner.value = "Ad closed early. Incomplete ads are never rewarded."
            },
            onAdFailed = { msg ->
                _statusBanner.value = msg
            }
        )
    }

    fun reloadAd() {
        adManager.loadRewardedAd(currentUserId, forceRetry = true)
    }

    fun submitUpiWithdrawal(upiId: String, amountInr: Double) {
        if (_isActionBusy.value) return
        if (!UPI_REGEX.matches(upiId.trim())) {
            _statusBanner.value = "Enter a valid UPI ID (e.g., player@upi)."
            return
        }
        val cfg = (appConfig.value as? UiState.Success)?.data ?: AppConfig()
        if (amountInr < cfg.minWithdrawalInr) {
            _statusBanner.value = "Minimum withdrawal is ₹${cfg.minWithdrawalInr}."
            return
        }
        val existingWithdrawals = (withdrawals.value as? UiState.Success)?.data.orEmpty()
        if (existingWithdrawals.any { it.status in listOf("PENDING", "APPROVED", "PROCESSING") }) {
            _statusBanner.value = "You already have an active withdrawal request under review."
            return
        }
        val walletData = (wallet.value as? UiState.Success)?.data
        val userData = (userProfile.value as? UiState.Success)?.data
        val availableCoins = walletData?.availableCoins ?: userData?.coins ?: 0L
        val requiredCoins = (amountInr * cfg.coinsPerInr).toLong()
        if (availableCoins < requiredCoins) {
            _statusBanner.value = "Insufficient coins: need $requiredCoins Coins (available: $availableCoins)."
            return
        }

        viewModelScope.launch {
            _isActionBusy.value = true
            val res = repository.requestUpiWithdrawal(upiId, amountInr)
            _isActionBusy.value = false
            _statusBanner.value = res.fold(
                onSuccess = { it },
                onFailure = { it.localizedMessage ?: "Withdrawal request failed." }
            )
        }
    }

    // --- Admin Streams & Actions ---
    val adminUsers: StateFlow<UiState<List<UserProfile>>> =
        repository.observeAllUsersAdmin().toUiState("admin_users")

    val adminWithdrawals: StateFlow<UiState<List<WithdrawalRequest>>> =
        repository.observeAllWithdrawalsAdmin().toUiState("admin_withdrawals")

    val adminTransactions: StateFlow<UiState<List<WalletTransaction>>> =
        repository.observeAllTransactionsAdmin().toUiState("admin_transactions")

    fun adminUpdateWithdrawal(
        withdrawalId: String,
        newStatus: String,
        payoutReference: String?,
        adminNote: String?
    ) {
        viewModelScope.launch {
            _isActionBusy.value = true
            val res = repository.adminProcessWithdrawal(withdrawalId, newStatus, payoutReference, adminNote)
            _isActionBusy.value = false
            _statusBanner.value = res.fold(
                onSuccess = { it },
                onFailure = { it.localizedMessage ?: "Admin update failed." }
            )
        }
    }

    fun adminToggleUserSuspension(targetUid: String, currentStatus: String) {
        val next = if (currentStatus == "ACTIVE") "SUSPENDED" else "ACTIVE"
        viewModelScope.launch {
            _isActionBusy.value = true
            val res = repository.adminToggleUserStatus(targetUid, next)
            _isActionBusy.value = false
            _statusBanner.value = res.fold(
                onSuccess = { "Account status updated to $next." },
                onFailure = { it.localizedMessage ?: "Could not update user status." }
            )
        }
    }

    fun adminSaveConfig(config: AppConfig) {
        viewModelScope.launch {
            _isActionBusy.value = true
            val res = repository.adminSaveAppConfig(config)
            _isActionBusy.value = false
            _statusBanner.value = res.fold(
                onSuccess = { "App settings saved." },
                onFailure = { it.localizedMessage ?: "Could not save settings." }
            )
        }
    }

    companion object {
        private const val TAG = "Play2EarnVM"
        const val DAILY_BONUS_COINS = 5L
        val UPI_REGEX = Regex("^[a-zA-Z0-9._-]{2,256}@[a-zA-Z0-9]{2,64}$")

        fun utcTodayKey(nowMillis: Long = System.currentTimeMillis()): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("UTC")
            return fmt.format(Date(nowMillis))
        }

        fun formatNextUtcClaimCountdown(nowMillis: Long = System.currentTimeMillis()): String {
            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val diffSec = ((utcCal.timeInMillis - nowMillis) / 1000L).coerceAtLeast(0L)
            val hrs = diffSec / 3600L
            val mins = (diffSec % 3600L) / 60L
            val secs = diffSec % 60L
            return String.format(Locale.US, "%02dh %02dm %02ds (00:00 UTC)", hrs, mins, secs)
        }
    }
}
