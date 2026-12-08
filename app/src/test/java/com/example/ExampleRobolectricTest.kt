package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AppConfig
import com.example.data.model.MiniGameId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Ignore("Requires online Maven fetch of Robolectric android-all jar")
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name and firestore database id are configured`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Play2Earn", context.getString(R.string.app_name))
        assertTrue(context.getString(R.string.firestore_database_id).isNotBlank())
    }

    @Test
    fun `all six mini games and conversion defaults are valid`() {
        assertEquals(6, MiniGameId.entries.size)
        val cfg = AppConfig()
        assertEquals(100L, cfg.coinsPerInr) // 1000 Coins = ₹10
        assertEquals(50L, cfg.minWithdrawalInr) // ₹50 min = 5000 Coins
        assertEquals(10L, cfg.adRewardCoins)
    }
}
