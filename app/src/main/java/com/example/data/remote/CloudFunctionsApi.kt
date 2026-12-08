package com.example.data.remote

import com.example.BuildConfig
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONObject
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class ClaimGameRewardRequest(
    val historyId: String,
    val gameId: String,
    val score: Int,
    val durationMs: Long,
    val sessionToken: String
)

@JsonClass(generateAdapter = true)
data class ClaimGameRewardResponse(
    val success: Boolean = false,
    val coinsAwarded: Long = 0L,
    val error: String? = null
)

@JsonClass(generateAdapter = true)
data class ClaimDailyRewardResponse(
    val success: Boolean = false,
    val rewardDate: String? = null,
    val streakDay: Long = 1L,
    val coinsAwarded: Long = 0L,
    val transactionId: String? = null,
    val nextEligibleAt: String? = null,
    val error: String? = null
)

@JsonClass(generateAdapter = true)
data class RequestWithdrawalPayload(
    val upiId: String,
    val amountInr: Double,
    val clientRequestId: String? = null
)

@JsonClass(generateAdapter = true)
data class RequestWithdrawalResponse(
    val success: Boolean = false,
    val withdrawalId: String? = null,
    val status: String? = null,
    val error: String? = null
)

@JsonClass(generateAdapter = true)
data class AdminProcessWithdrawalPayload(
    val withdrawalId: String,
    val newStatus: String,
    val payoutReference: String? = null,
    val adminNote: String? = null
)

@JsonClass(generateAdapter = true)
data class VerifyAdRewardRequest(
    val nonce: String,
    val adUnitId: String
)

@JsonClass(generateAdapter = true)
data class VerifyAdRewardResponse(
    val verified: Boolean = false,
    val pendingSsv: Boolean = false,
    val coinsAwarded: Long = 0L,
    val transactionId: String? = null,
    val message: String? = null,
    val error: String? = null
)

@JsonClass(generateAdapter = true)
data class AdminActionResponse(
    val success: Boolean = false,
    val status: String? = null,
    val error: String? = null
)

interface CloudFunctionsService {
    @POST("claimGameReward")
    suspend fun claimGameReward(
        @Header("Authorization") bearerToken: String,
        @Body payload: ClaimGameRewardRequest
    ): Response<ClaimGameRewardResponse>

    @POST("claimDailyBonus")
    suspend fun claimDailyBonus(
        @Header("Authorization") bearerToken: String
    ): Response<ClaimDailyRewardResponse>

    @POST("verifyAdReward")
    suspend fun verifyAdReward(
        @Header("Authorization") bearerToken: String,
        @Body payload: VerifyAdRewardRequest
    ): Response<VerifyAdRewardResponse>

    @POST("submitWithdrawal")
    suspend fun submitWithdrawal(
        @Header("Authorization") bearerToken: String,
        @Body payload: RequestWithdrawalPayload
    ): Response<RequestWithdrawalResponse>

    @POST("adminProcessWithdrawal")
    suspend fun adminProcessWithdrawal(
        @Header("Authorization") bearerToken: String,
        @Body payload: AdminProcessWithdrawalPayload
    ): Response<AdminActionResponse>
}

object CloudFunctionsClient {
    fun isConfigured(): Boolean {
        val url = BuildConfig.CLOUD_FUNCTIONS_BASE_URL.trim()
        return url.startsWith("https://") && !url.contains("UNCONFIGURED", ignoreCase = true)
    }

    fun extractErrorMessage(response: Response<*>, fallback: String): String {
        if (response.code() == 404) {
            return "Cloud Function endpoint not found (404). Deploy firebase/functions and verify CLOUD_FUNCTIONS_BASE_URL."
        }
        val rawErr = try {
            response.errorBody()?.string()
        } catch (_: Exception) {
            null
        }
        if (!rawErr.isNullOrBlank()) {
            try {
                val parsed = JSONObject(rawErr).optString("error")
                if (parsed.isNotBlank()) return parsed
            } catch (_: Exception) {
                // ignore non-JSON error body
            }
        }
        return "$fallback (HTTP ${response.code()})"
    }

    fun create(): CloudFunctionsService? {
        if (!isConfigured()) return null
        val rawBaseUrl = BuildConfig.CLOUD_FUNCTIONS_BASE_URL.trim()
        val normalized = if (rawBaseUrl.endsWith("/")) rawBaseUrl else "$rawBaseUrl/"

        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }

        val okHttp = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()

        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(CloudFunctionsService::class.java)
    }
}
