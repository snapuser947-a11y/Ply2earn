package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AdReward
import com.example.data.model.AppConfig
import com.example.data.model.DailyRewardClaim
import com.example.data.model.GameHistory
import com.example.data.model.UserProfile
import com.example.data.model.Wallet
import com.example.data.model.WalletTransaction
import com.example.data.model.WithdrawalRequest
import com.example.data.remote.AdminProcessWithdrawalPayload
import com.example.data.remote.ClaimGameRewardRequest
import com.example.data.remote.CloudFunctionsClient
import com.example.data.remote.CloudFunctionsService
import com.example.data.remote.RequestWithdrawalPayload
import com.example.data.remote.VerifyAdRewardRequest
import com.example.data.remote.VerifyAdRewardResponse
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class Play2EarnRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val functionsService: CloudFunctionsService? = CloudFunctionsClient.create()
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun <T> Flow<T>.logAndRethrow(uid: String, op: OperationType, path: String): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(exceptionToLog, op, path)
            }
            throw error
        }

    suspend fun ensureUserInitialized(): Result<Unit> {
        val currentUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        val uid = currentUser.uid
        val userPath = "users/$uid"
        return try {
            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            if (!userSnap.exists()) {
                val safeName = (currentUser.displayName?.takeIf { it.isNotBlank() } ?: "Player").take(80)
                val safeEmail = (currentUser.email?.takeIf { it.isNotBlank() } ?: "$uid@play2earn.app").take(160)
                val referralCode = "P2E${uid.take(6).uppercase()}"
                val payload = mapOf(
                    "userId" to uid,
                    "name" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to currentUser.photoUrl?.toString()?.take(500),
                    "coins" to 0L,
                    "totalEarnedCoins" to 0L,
                    "dailyCoinsEarned" to 0L,
                    "dailyAdsWatched" to 0L,
                    "streakDays" to 0L,
                    "referralCode" to referralCode,
                    "accountStatus" to "ACTIVE",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userRef.set(payload).await()
            }

            val walletRef = db.collection("wallets").document(uid)
            val walletSnap = walletRef.get().await()
            if (!walletSnap.exists()) {
                val walletPayload = mapOf(
                    "userId" to uid,
                    "totalCoins" to 0L,
                    "availableCoins" to 0L,
                    "lockedCoins" to 0L,
                    "redeemedCoins" to 0L,
                    "redeemableInr" to 0.0,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                walletRef.set(walletPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userPath)
            Result.failure(e)
        }
    }

    suspend fun checkIsAdmin(userId: String): Boolean {
        val email = auth.currentUser?.email
        val verified = auth.currentUser?.isEmailVerified == true
        if (verified && email == "snapuser947@gmail.com") return true
        return try {
            val adminDoc = db.collection("admins").document(userId).get().await()
            if (adminDoc.exists()) return true
            val tokenResult = auth.currentUser?.getIdToken(false)?.await()
            tokenResult?.claims?.get("admin") == true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, OperationType.GET, path)
        )
    }

    fun observeWallet(userId: String): Flow<Wallet?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "wallets/$userId"
        emitAll(
            db.collection("wallets").document(userId)
                .snapshots()
                .map { it.toObject(Wallet::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, OperationType.GET, path)
        )
    }

    fun observeTransactions(userId: String): Flow<List<WalletTransaction>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "transactions"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(WalletTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    fun observeGameHistory(userId: String): Flow<List<GameHistory>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "game_history"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(GameHistory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    fun observeAdRewards(userId: String): Flow<List<AdReward>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "ad_rewards"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AdReward::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    fun observeWithdrawals(userId: String): Flow<List<WithdrawalRequest>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "withdrawals"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(WithdrawalRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    fun observeDailyRewards(userId: String): Flow<List<DailyRewardClaim>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "daily_rewards"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(DailyRewardClaim::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.claimedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    fun observeAppConfig(): Flow<AppConfig> = flow {
        val uid = requireUserId()
        val path = "app_config/global"
        emitAll(
            db.collection("app_config").document("global")
                .snapshots()
                .map { snap ->
                    snap.toObject(AppConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: AppConfig()
                }
                .logAndRethrow(uid, OperationType.GET, path)
        )
    }

    suspend fun updateDisplayName(newName: String): Result<Unit> {
        val clean = newName.trim()
        if (clean.length !in 1..80) {
            return Result.failure(IllegalArgumentException("Name must be between 1 and 80 characters"))
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            db.document(path).update(
                mapOf(
                    "name" to clean,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveFcmToken(token: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            db.document(path).update(
                mapOf(
                    "fcmToken" to token.take(512),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Records a skill-based game play session in Firestore (`PENDING_VERIFICATION`) and invokes
     * the Firebase Cloud Function (`claimGameReward`) for anti-cheat validation & atomic credit.
     */
    suspend fun submitGameSession(
        gameId: String,
        gameTitle: String,
        score: Int,
        durationMs: Long
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val historyId = "run_${UUID.randomUUID().toString().replace("-", "")}"
        val sessionToken = UUID.randomUUID().toString().replace("-", "")
        val safeDuration = durationMs.coerceIn(1000L, 3_600_000L)
        val safeScore = score.coerceIn(0, 100_000)
        val docPath = "game_history/$historyId"

        return try {
            val payload = mapOf(
                "userId" to uid,
                "gameId" to gameId,
                "gameTitle" to gameTitle.take(60),
                "score" to safeScore.toLong(),
                "durationMs" to safeDuration,
                "sessionToken" to sessionToken,
                "coinsAwarded" to 0L,
                "status" to "PENDING_VERIFICATION",
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.document(docPath).set(payload).await()

            val service = functionsService
            if (service == null) {
                return Result.success(
                    "Run recorded ($safeScore pts). Deploy firebase/functions & set CLOUD_FUNCTIONS_BASE_URL to settle coins."
                )
            }

            val idToken = auth.currentUser?.getIdToken(false)?.await()?.token
                ?: return Result.failure(IllegalStateException("Missing auth token"))
            val response = service.claimGameReward(
                bearerToken = "Bearer $idToken",
                payload = ClaimGameRewardRequest(
                    historyId = historyId,
                    gameId = gameId,
                    score = safeScore,
                    durationMs = safeDuration,
                    sessionToken = sessionToken
                )
            )
            if (response.isSuccessful && response.body()?.success == true) {
                val coins = response.body()?.coinsAwarded ?: 0L
                Result.success("Verified! +$coins Coins credited to your wallet.")
            } else {
                val errMsg = response.body()?.error
                    ?: CloudFunctionsClient.extractErrorMessage(response, "Verification failed")
                Result.failure(IllegalStateException(errMsg))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun verifyAdRewardStatus(nonce: String, adUnitId: String): Result<VerifyAdRewardResponse> {
        val service = functionsService
            ?: return Result.failure(IllegalStateException("Deploy firebase/functions and set CLOUD_FUNCTIONS_BASE_URL for SSV verification."))
        return try {
            val idToken = auth.currentUser?.getIdToken(false)?.await()?.token
                ?: return Result.failure(IllegalStateException("Not signed in"))
            val response = service.verifyAdReward(
                bearerToken = "Bearer $idToken",
                payload = VerifyAdRewardRequest(nonce = nonce, adUnitId = adUnitId)
            )
            val body = response.body()
            if (response.isSuccessful && body != null) {
                Result.success(body)
            } else {
                val errMsg = body?.error
                    ?: CloudFunctionsClient.extractErrorMessage(response, "Ad SSV verification check failed")
                Result.failure(IllegalStateException(errMsg))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun claimDailyReward(): Result<String> {
        val service = functionsService
            ?: return Result.failure(IllegalStateException("Deploy firebase/functions and set CLOUD_FUNCTIONS_BASE_URL to claim daily bonus."))
        return try {
            val idToken = auth.currentUser?.getIdToken(false)?.await()?.token
                ?: return Result.failure(IllegalStateException("Not signed in"))
            val response = service.claimDailyBonus("Bearer $idToken")
            if (response.isSuccessful && response.body()?.success == true) {
                val body = response.body()!!
                Result.success("Daily Bonus claimed! +${body.coinsAwarded} Coins credited for ${body.rewardDate ?: "today"}.")
            } else {
                val errMsg = response.body()?.error
                    ?: CloudFunctionsClient.extractErrorMessage(response, "Daily bonus unavailable")
                Result.failure(IllegalStateException(errMsg))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun requestUpiWithdrawal(
        upiId: String,
        amountInr: Double,
        clientRequestId: String = UUID.randomUUID().toString().replace("-", "").take(24)
    ): Result<String> {
        val service = functionsService
            ?: return Result.failure(IllegalStateException("Deploy firebase/functions and set CLOUD_FUNCTIONS_BASE_URL to submit UPI withdrawals."))
        return try {
            val idToken = auth.currentUser?.getIdToken(false)?.await()?.token
                ?: return Result.failure(IllegalStateException("Not signed in"))
            val response = service.submitWithdrawal(
                bearerToken = "Bearer $idToken",
                payload = RequestWithdrawalPayload(
                    upiId = upiId.trim(),
                    amountInr = amountInr,
                    clientRequestId = clientRequestId
                )
            )
            if (response.isSuccessful && response.body()?.success == true) {
                Result.success("Withdrawal submitted (ID: ${response.body()?.withdrawalId ?: "pending"}). Status: PENDING (Test Mode)")
            } else {
                val errMsg = response.body()?.error
                    ?: CloudFunctionsClient.extractErrorMessage(response, "Withdrawal failed")
                Result.failure(IllegalStateException(errMsg))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Admin Operations ---

    fun observeAllUsersAdmin(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("users")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.totalEarnedCoins }
                }
                .logAndRethrow(uid, OperationType.LIST, "users")
        )
    }

    fun observeAllWithdrawalsAdmin(): Flow<List<WithdrawalRequest>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("withdrawals")
                .snapshots()
                .map { snap ->
                    snap.toObjects(WithdrawalRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(uid, OperationType.LIST, "withdrawals")
        )
    }

    fun observeAllTransactionsAdmin(): Flow<List<WalletTransaction>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("transactions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(WalletTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(uid, OperationType.LIST, "transactions")
        )
    }

    suspend fun adminProcessWithdrawal(
        withdrawalId: String,
        newStatus: String,
        payoutReference: String?,
        adminNote: String?
    ): Result<String> {
        val service = functionsService
        if (service != null) {
            return try {
                val idToken = auth.currentUser?.getIdToken(false)?.await()?.token
                    ?: return Result.failure(IllegalStateException("Not signed in"))
                val response = service.adminProcessWithdrawal(
                    bearerToken = "Bearer $idToken",
                    payload = AdminProcessWithdrawalPayload(
                        withdrawalId = withdrawalId,
                        newStatus = newStatus,
                        payoutReference = payoutReference?.takeIf { it.isNotBlank() },
                        adminNote = adminNote?.takeIf { it.isNotBlank() }
                    )
                )
                if (response.isSuccessful && response.body()?.success == true) {
                    Result.success("Withdrawal updated to $newStatus")
                } else {
                    val errMsg = response.body()?.error
                        ?: CloudFunctionsClient.extractErrorMessage(response, "Admin action failed")
                    Result.failure(IllegalStateException(errMsg))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        // Direct Firestore admin update for non-refund status transitions when rules permit isAdmin()
        if (newStatus == "REJECTED") {
            return Result.failure(
                IllegalStateException("Deploy firebase/functions for atomic coin refund when rejecting withdrawals.")
            )
        }
        val path = "withdrawals/$withdrawalId"
        return try {
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            payoutReference?.takeIf { it.isNotBlank() }?.let { updates["payoutReference"] = it.take(120) }
            adminNote?.takeIf { it.isNotBlank() }?.let { updates["adminNote"] = it.take(240) }
            db.document(path).update(updates).await()
            Result.success("Withdrawal status updated to $newStatus")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminToggleUserStatus(targetUid: String, newStatus: String): Result<Unit> {
        val path = "users/$targetUid"
        return try {
            db.document(path).update(
                mapOf(
                    "accountStatus" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminSaveAppConfig(config: AppConfig): Result<Unit> {
        val path = "app_config/global"
        return try {
            val payload = mapOf(
                "minWithdrawalInr" to config.minWithdrawalInr.coerceIn(10L, 10000L),
                "coinsPerInr" to config.coinsPerInr.coerceIn(10L, 10000L),
                "adRewardCoins" to config.adRewardCoins.coerceIn(1L, 500L),
                "dailyAdLimit" to config.dailyAdLimit.coerceIn(1L, 200L),
                "adCooldownSeconds" to config.adCooldownSeconds.coerceIn(10L, 3600L),
                "dailyGameCoinLimit" to config.dailyGameCoinLimit.coerceIn(10L, 10000L),
                "maintenanceMode" to config.maintenanceMode,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.document(path).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
