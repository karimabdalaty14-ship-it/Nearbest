package com.example.data.model

import androidx.annotation.Keep
import com.example.config.NearbestConfig
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val preferredLang: String = "ar",
    val savedLocation: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Place(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val category: String = "",
    val description: String = "",
    val countryCode: String = "EG",
    val phoneCode: String = "+20",
    val businessPhone: String = "",
    val village: String = "",
    val city: String = "",
    val district: String = "",
    val governorate: String = "",
    val country: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val logoUri: String? = null,
    val photoUris: List<String> = emptyList(),
    val status: String = "active",
    val sponsored: Boolean = false,
    val verifiedBadge: Boolean = false,
    val verifiedCount: Long = 0L,
    val ratingSum: Double = 0.0,
    val recommendCount: Long = 0L,
    val opinionCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val averageOutOf10: Double?
        get() = if (verifiedCount > 0L) ratingSum / verifiedCount.toDouble() else null

    val satisfactionPercent: Int?
        get() = if (verifiedCount > 0L) ((recommendCount.toDouble() / verifiedCount.toDouble()) * 100.0).toInt().coerceIn(0, 100) else null

    /**
     * Bayesian average ensures a place with 5 reviews at 10/10 does not outrank
     * a place with 2000 reviews at 9.2/10.
     */
    fun bayesianScore(
        m: Int = NearbestConfig.DEFAULT_BAYESIAN_M,
        c: Double = NearbestConfig.DEFAULT_BAYESIAN_C
    ): Double {
        if (verifiedCount <= 0L) return 0.0
        val v = verifiedCount.toDouble()
        val r = ratingSum / v
        return (v / (v + m)) * r + (m / (v + m)) * c
    }

    fun displayLocationLine(): String {
        return listOf(village, city, district, governorate, country)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("، ")
    }
}

@Keep
@IgnoreExtraProperties
data class Review(
    @DocumentId val id: String = "",
    val placeId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val kind: String = "verified", // "verified" | "opinion"
    val rating: Long = 0L, // 1..10 for verified, 0 for opinion
    val recommends: Boolean = true,
    val comment: String = "",
    val invoiceKey: String? = null,
    val deviceFingerprint: String = "",
    val suspiciousFlag: Boolean = false,
    val ownerReply: String? = null,
    @ServerTimestamp val ownerRepliedAt: Timestamp? = null,
    val status: String = "published",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReviewToken(
    @DocumentId val id: String = "",
    val placeId: String = "",
    val ownerId: String = "",
    val code: String = "",
    val status: String = "issued",
    val redeemedBy: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AbuseReport(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val placeId: String = "",
    val reviewId: String = "",
    val reason: String = "",
    val status: String = "open",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SubscriptionRecord(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val placeId: String = "",
    val planTier: String = "monthly",
    val businessSize: String = "small",
    val countryCode: String = "EG",
    val currency: String = "EGP",
    val amountLocal: Double = 0.0,
    val billingPhone: String = "",
    val paymentProvider: String = "merchant_of_record",
    val sponsored: Boolean = false,
    val firstMonthFreeApplied: Boolean = true,
    val status: String = "active",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LiveAppConfig(
    val published: Boolean = true,
    val firstMonthFree: Boolean = NearbestConfig.FIRST_MONTH_FREE_DEFAULT,
    val bayesianM: Int = NearbestConfig.DEFAULT_BAYESIAN_M,
    val bayesianC: Double = NearbestConfig.DEFAULT_BAYESIAN_C,
    val categories: List<String> = NearbestConfig.DEFAULT_CATEGORIES,
    val countryPricing: List<NearbestConfig.CountryPricing> = NearbestConfig.DEFAULT_COUNTRY_PRICING,
    val translationOverrides: Map<String, Map<String, String>> = emptyMap()
)

data class DetectedLocation(
    val village: String = "",
    val city: String = "",
    val district: String = "",
    val governorate: String = "",
    val country: String = "",
    val countryCode: String = "EG",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val savedForFutureSessions: Boolean = false
) {
    fun shortBadge(): String {
        val parts = listOf(city.ifBlank { village }, governorate.ifBlank { district }, country)
            .filter { it.isNotBlank() }
            .distinct()
        return if (parts.isEmpty()) "" else parts.joinToString("، ")
    }
}

object InputSanitizer {
    private val controlRegex = Regex("[\\p{Cntrl}&&[^\n\t]]")
    private val htmlTagRegex = Regex("<[^>]*>")

    fun cleanText(raw: String, maxLen: Int): String {
        return raw
            .replace(controlRegex, "")
            .replace(htmlTagRegex, "")
            .trim()
            .take(maxLen)
    }

    fun cleanIdKey(raw: String): String {
        return raw.trim()
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .take(100)
    }
}
