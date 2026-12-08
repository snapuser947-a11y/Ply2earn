package com.example

import com.example.ads.RewardedAdManager
import com.example.data.model.AppConfig
import com.example.data.model.MiniGameId
import com.example.ui.viewmodel.Play2EarnViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun allSixMiniGamesHaveValidAntiCheatThresholds() {
        assertEquals(6, MiniGameId.entries.size)
        MiniGameId.entries.forEach { game ->
            assertTrue(game.minDurationMs >= 2000L)
            assertTrue(game.maxRewardCoins in 10..50)
        }
    }

    @Test
    fun walletConversionAndMinimumWithdrawalMatchPolicy() {
        val cfg = AppConfig()
        assertEquals(100L, cfg.coinsPerInr) // 1000 Coins = ₹10
        assertEquals(50L, cfg.minWithdrawalInr) // ₹50 minimum = 5000 Coins
        assertEquals(10L, cfg.adRewardCoins)
        assertEquals(5L, Play2EarnViewModel.DAILY_BONUS_COINS)

        val coinsForMinWithdrawal = cfg.minWithdrawalInr * cfg.coinsPerInr
        assertEquals(5000L, coinsForMinWithdrawal)
    }

    @Test
    fun upiRegexAcceptsValidHandlesAndRejectsInvalidOnes() {
        assertTrue(Play2EarnViewModel.UPI_REGEX.matches("player.one@okicici"))
        assertTrue(Play2EarnViewModel.UPI_REGEX.matches("gamer99@ybl"))
        assertFalse(Play2EarnViewModel.UPI_REGEX.matches("invalid-upi"))
        assertFalse(Play2EarnViewModel.UPI_REGEX.matches("a@b"))
    }

    @Test
    fun adMobUsesOfficialTestIdInDebugAndValidatesReleaseId() {
        assertEquals(
            "ca-app-pub-3940256099942544/5224354917",
            RewardedAdManager.TEST_REWARDED_AD_UNIT_ID
        )
        assertEquals(
            RewardedAdManager.TEST_REWARDED_AD_UNIT_ID,
            RewardedAdManager.resolveRewardedAdUnitId(
                isDebugBuild = true,
                configuredReleaseAdUnitId = "ca-app-pub-1234567890123456/9999999999"
            )
        )
        assertEquals(
            "ca-app-pub-1234567890123456/9999999999",
            RewardedAdManager.resolveRewardedAdUnitId(
                isDebugBuild = false,
                configuredReleaseAdUnitId = "ca-app-pub-1234567890123456/9999999999"
            )
        )
        assertEquals(
            "",
            RewardedAdManager.resolveRewardedAdUnitId(
                isDebugBuild = false,
                configuredReleaseAdUnitId = "UNCONFIGURED"
            )
        )
    }

    @Test
    fun dailyBonusUtcDateAndNextClaimCountdownFormatCorrectly() {
        // 2026-12-08T22:30:15Z -> 01h 29m 45s left until 00:00 UTC
        val sampleUtcMs = 1796769015000L
        assertEquals("2026-12-08", Play2EarnViewModel.utcTodayKey(sampleUtcMs))
        assertEquals(
            "01h 29m 45s (00:00 UTC)",
            Play2EarnViewModel.formatNextUtcClaimCountdown(sampleUtcMs)
        )
    }
}
