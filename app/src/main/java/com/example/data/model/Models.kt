package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val coins: Long = 0L,
    val totalEarnedCoins: Long = 0L,
    val dailyCoinsEarned: Long = 0L,
    val dailyAdsWatched: Long = 0L,
    val streakDays: Long = 0L,
    val lastDailyClaimDate: String? = null,
    val lastAdWatchedAt: Timestamp? = null,
    val referralCode: String = "",
    val referredBy: String? = null,
    val accountStatus: String = "ACTIVE",
    val fcmToken: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Wallet(
    @DocumentId val id: String = "",
    val userId: String = "",
    val totalCoins: Long = 0L,
    val availableCoins: Long = 0L,
    val lockedCoins: Long = 0L,
    val redeemedCoins: Long = 0L,
    val redeemableInr: Double = 0.0,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WalletTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = "GAME_REWARD",
    val amountCoins: Long = 0L,
    val direction: String = "CREDIT",
    val status: String = "COMPLETED",
    val referenceId: String = "",
    val description: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GameCatalogItem(
    @DocumentId val id: String = "",
    val gameId: String = "",
    val title: String = "",
    val category: String = "",
    val maxRewardCoins: Long = 20L,
    val dailyPlayLimit: Long = 20L,
    val enabled: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GameHistory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val gameId: String = "",
    val gameTitle: String = "",
    val score: Long = 0L,
    val durationMs: Long = 0L,
    val sessionToken: String = "",
    val coinsAwarded: Long = 0L,
    val status: String = "PENDING_VERIFICATION",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdReward(
    @DocumentId val id: String = "",
    val userId: String = "",
    val transactionId: String = "",
    val adUnitId: String = "",
    val rewardAmount: Long = 10L,
    val rewardItem: String = "Coins",
    val ssvVerified: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WithdrawalRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val upiId: String = "",
    val amountInr: Double = 50.0,
    val coinsDebited: Long = 5000L,
    val status: String = "PENDING",
    val payoutReference: String? = null,
    val adminNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DailyRewardClaim(
    @DocumentId val id: String = "",
    val userId: String = "",
    val rewardDate: String = "",
    val claimDate: String = "",
    val streakDay: Long = 1L,
    val coinsAwarded: Long = 5L,
    val transactionId: String = "",
    @ServerTimestamp val claimedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    @get:com.google.firebase.firestore.Exclude
    val effectiveDate: String
        get() = rewardDate.ifBlank { claimDate }
}

@Keep
@IgnoreExtraProperties
data class AppConfig(
    @DocumentId val id: String = "",
    val minWithdrawalInr: Long = 50L,
    val coinsPerInr: Long = 100L,
    val adRewardCoins: Long = 10L,
    val dailyAdLimit: Long = 10L,
    val adCooldownSeconds: Long = 45L,
    val dailyGameCoinLimit: Long = 200L,
    val maintenanceMode: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class MiniGameId(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val maxRewardCoins: Int,
    val minDurationMs: Long
) {
    QUIZ_CHALLENGE(
        id = "quiz_challenge",
        title = "Quiz Challenge",
        subtitle = "5-round timed trivia with streak multipliers",
        category = "Trivia Skill",
        maxRewardCoins = 25,
        minDurationMs = 5000L
    ),
    NUMBER_GUESSING(
        id = "number_guessing",
        title = "Number Guessing",
        subtitle = "Crack the 1-100 code in 7 binary-search turns",
        category = "Logic Puzzle",
        maxRewardCoins = 20,
        minDurationMs = 3000L
    ),
    MEMORY_MATCH(
        id = "memory_match",
        title = "Memory Match",
        subtitle = "4x4 cyber matrix pair matching under time pressure",
        category = "Memory Skill",
        maxRewardCoins = 25,
        minDurationMs = 6000L
    ),
    SPIN_WHEEL(
        id = "spin_wheel",
        title = "Precision Spin",
        subtitle = "Skill-timed wheel lock onto high-multiplier sectors",
        category = "Timing Skill",
        maxRewardCoins = 30,
        minDurationMs = 2500L
    ),
    SCRATCH_CARD(
        id = "scratch_card",
        title = "Scratch Vault",
        subtitle = "Clear >=75% foil & match bonus skill tiles",
        category = "Arcade Reveal",
        maxRewardCoins = 20,
        minDurationMs = 2000L
    ),
    BUBBLE_SHOOTER(
        id = "bubble_shooter",
        title = "Bubble Shooter",
        subtitle = "Aim & pop 3+ neon clusters on a live physics canvas",
        category = "Arcade Aim",
        maxRewardCoins = 30,
        minDurationMs = 5000L
    )
}
