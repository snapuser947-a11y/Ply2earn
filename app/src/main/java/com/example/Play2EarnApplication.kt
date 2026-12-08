package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.util.Log
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class Play2EarnApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initializeMobileAds()
        createNotificationChannel()
    }

    private fun initializeMobileAds() {
        try {
            val requestConfiguration = RequestConfiguration.Builder()
                .setTagForChildDirectedTreatment(RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_FALSE)
                .build()
            MobileAds.setRequestConfiguration(requestConfiguration)

            MobileAds.initialize(this) { initializationStatus ->
                initializationStatus.adapterStatusMap.forEach { (adapterClass, status) ->
                    Log.d(
                        TAG,
                        "AdMob adapter $adapterClass state=${status.initializationState} desc=${status.description}"
                    )
                }
                _mobileAdsInitialized.value = true
                if (!mobileAdsDeferred.isCompleted) {
                    mobileAdsDeferred.complete(Unit)
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize Google Mobile Ads SDK", t)
            if (!mobileAdsDeferred.isCompleted) {
                mobileAdsDeferred.complete(Unit)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channelId = getString(R.string.fcm_channel_id)
            val channelName = getString(R.string.fcm_channel_name)
            val channel = NotificationChannel(
                channelId,
                channelName,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily rewards, verified ad credits, and UPI withdrawal alerts"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val TAG = "Play2EarnApp"
        private val mobileAdsDeferred = CompletableDeferred<Unit>()
        private val _mobileAdsInitialized = MutableStateFlow(false)
        val mobileAdsInitialized: StateFlow<Boolean> = _mobileAdsInitialized.asStateFlow()

        suspend fun awaitMobileAdsInitialized() {
            mobileAdsDeferred.await()
        }

        fun markMobileAdsInitializedForExternalCall() {
            _mobileAdsInitialized.value = true
            if (!mobileAdsDeferred.isCompleted) {
                mobileAdsDeferred.complete(Unit)
            }
        }
    }
}
