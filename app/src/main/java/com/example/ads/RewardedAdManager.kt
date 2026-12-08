package com.example.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.BuildConfig
import com.example.Play2EarnApplication
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.gms.ads.rewarded.ServerSideVerificationOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

sealed interface AdLoadState {
    data object Idle : AdLoadState
    data object Loading : AdLoadState
    data object Ready : AdLoadState
    data class Error(val message: String, val errorCode: Int? = null) : AdLoadState
}

/**
 * Manages Google AdMob Rewarded Video Ads.
 * - Uses Google's official test ad unit ID in debug builds (and production config in release).
 * - Awaits MobileAds SDK initialization and executes load/show calls on the main thread.
 * - Never rewards on ad click or incomplete views; attaches userId + nonce for AdMob SSV.
 */
class RewardedAdManager(private val appContext: Context) {
    private var rewardedAd: RewardedAd? = null
    private var currentAdNonce: String = ""
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _adState = MutableStateFlow<AdLoadState>(AdLoadState.Idle)
    val adState: StateFlow<AdLoadState> = _adState.asStateFlow()

    val activeAdUnitId: String
        get() = resolveRewardedAdUnitId(
            isDebugBuild = BuildConfig.DEBUG,
            configuredReleaseAdUnitId = BuildConfig.ADMOB_REWARDED_AD_UNIT_ID
        )

    fun loadRewardedAd(userId: String, forceRetry: Boolean = false) {
        if (userId.isBlank()) {
            Log.w(TAG, "Skipping rewarded ad load: missing userId for SSV")
            _adState.value = AdLoadState.Error("Sign in required before loading rewarded ads.")
            return
        }
        if (!forceRetry && (_adState.value is AdLoadState.Loading || rewardedAd != null)) {
            return
        }
        if (forceRetry) {
            rewardedAd = null
        }

        _adState.value = AdLoadState.Loading
        scope.launch {
            if (!Play2EarnApplication.mobileAdsInitialized.value) {
                MobileAds.initialize(appContext) {
                    Play2EarnApplication.markMobileAdsInitializedForExternalCall()
                }
                withTimeoutOrNull(4000L) {
                    Play2EarnApplication.awaitMobileAdsInitialized()
                }
            }
            loadOnMainThread(userId)
        }
    }

    private fun loadOnMainThread(userId: String) {
        val unitId = activeAdUnitId
        if (unitId.isBlank()) {
            Log.e(TAG, "AdMob Rewarded Ad Unit ID is blank. Check release AdMob configuration.")
            _adState.value = AdLoadState.Error("AdMob Rewarded Ad Unit ID is not configured.")
            return
        }

        val loadRunnable = Runnable {
            try {
                Log.d(TAG, "Requesting RewardedAd load (unit=$unitId, debug=${BuildConfig.DEBUG})")
                val request = AdRequest.Builder().build()
                RewardedAd.load(
                    appContext,
                    unitId,
                    request,
                    object : RewardedAdLoadCallback() {
                        override fun onAdLoaded(ad: RewardedAd) {
                            val nonce = UUID.randomUUID().toString().replace("-", "").take(16)
                            currentAdNonce = nonce
                            val ssvOptions = ServerSideVerificationOptions.Builder()
                                .setUserId(userId)
                                .setCustomData("nonce=$nonce")
                                .build()
                            ad.setServerSideVerificationOptions(ssvOptions)
                            rewardedAd = ad
                            _adState.value = AdLoadState.Ready
                            Log.i(TAG, "RewardedAd loaded & SSV attached (unit=$unitId, user=$userId)")
                        }

                        override fun onAdFailedToLoad(loadError: LoadAdError) {
                            Log.e(
                                TAG,
                                "RewardedAd failed to load: code=${loadError.code}, domain=${loadError.domain}, " +
                                    "message=${loadError.message}, responseInfo=${loadError.responseInfo}"
                            )
                            rewardedAd = null
                            currentAdNonce = ""
                            _adState.value = AdLoadState.Error(
                                message = formatLoadError(loadError),
                                errorCode = loadError.code
                            )
                        }
                    }
                )
            } catch (t: Throwable) {
                Log.e(TAG, "Exception while loading RewardedAd", t)
                rewardedAd = null
                currentAdNonce = ""
                _adState.value = AdLoadState.Error(t.localizedMessage ?: "Failed to initialize ad request.")
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            loadRunnable.run()
        } else {
            mainHandler.post(loadRunnable)
        }
    }

    fun showRewardedAd(
        activity: Activity,
        userId: String,
        onAdCompleted: (rewardAmount: Int, rewardType: String, ssvNonce: String) -> Unit,
        onAdDismissedIncomplete: () -> Unit,
        onAdFailed: (String) -> Unit
    ) {
        val showRunnable = Runnable {
            val ad = rewardedAd
            if (ad == null) {
                Log.w(TAG, "showRewardedAd called when ad is not ready; triggering load.")
                loadRewardedAd(userId, forceRetry = true)
                onAdFailed("Rewarded ad is loading. Please try again in a moment.")
                return@Runnable
            }

            val nonceUsed = currentAdNonce
            var earnedReward = false
            var rewardAmount = 0
            var rewardType = "Coins"

            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdShowedFullScreenContent() {
                    Log.i(TAG, "RewardedAd displayed full screen")
                }

                override fun onAdImpression() {
                    Log.d(TAG, "RewardedAd impression recorded")
                }

                override fun onAdClicked() {
                    // Policy enforcement: never reward users for clicking advertisements
                    Log.d(TAG, "RewardedAd clicked (no reward granted on click)")
                }

                override fun onAdDismissedFullScreenContent() {
                    Log.i(TAG, "RewardedAd dismissed (earnedReward=$earnedReward)")
                    rewardedAd = null
                    currentAdNonce = ""
                    _adState.value = AdLoadState.Idle
                    if (earnedReward) {
                        onAdCompleted(rewardAmount, rewardType, nonceUsed)
                    } else {
                        onAdDismissedIncomplete()
                    }
                    loadRewardedAd(userId)
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    Log.e(
                        TAG,
                        "RewardedAd failed to show: code=${adError.code}, domain=${adError.domain}, msg=${adError.message}"
                    )
                    rewardedAd = null
                    currentAdNonce = ""
                    _adState.value = AdLoadState.Error(
                        message = "Display failed (${adError.code}): ${adError.message}",
                        errorCode = adError.code
                    )
                    onAdFailed("Unable to display ad: ${adError.message}")
                }
            }

            ad.show(activity) { rewardItem ->
                // Called ONLY when the user finishes watching the rewarded video completely
                earnedReward = true
                rewardAmount = rewardItem.amount
                rewardType = rewardItem.type
                Log.i(TAG, "RewardedAd user earned reward callback: ${rewardItem.amount} ${rewardItem.type}")
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            showRunnable.run()
        } else {
            activity.runOnUiThread(showRunnable)
        }
    }

    private fun formatLoadError(loadError: LoadAdError): String {
        return when (loadError.code) {
            AdRequest.ERROR_CODE_NETWORK_ERROR -> "Network error while loading ad (code ${loadError.code}). Check internet & tap Retry."
            AdRequest.ERROR_CODE_NO_FILL -> "No ad inventory available right now (code ${loadError.code}). Tap Retry."
            AdRequest.ERROR_CODE_INVALID_REQUEST -> "Invalid AdMob request configuration (code ${loadError.code})."
            AdRequest.ERROR_CODE_INTERNAL_ERROR -> "AdMob internal error (code ${loadError.code}). Tap Retry."
            else -> "${loadError.message} (code ${loadError.code})"
        }
    }

    companion object {
        private const val TAG = "RewardedAdManager"

        // Google's official AdMob Test App ID & Test Rewarded Ad Unit ID
        const val TEST_ADMOB_APP_ID = "ca-app-pub-3940256099942544~3347511713"
        const val TEST_REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"

        fun resolveRewardedAdUnitId(
            isDebugBuild: Boolean,
            configuredReleaseAdUnitId: String
        ): String {
            if (isDebugBuild) return TEST_REWARDED_AD_UNIT_ID
            val clean = configuredReleaseAdUnitId.trim()
            return if (clean.startsWith("ca-app-pub-") && clean.contains("/")) {
                clean
            } else {
                ""
            }
        }
    }
}
