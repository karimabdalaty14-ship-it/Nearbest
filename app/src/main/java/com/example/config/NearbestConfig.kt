package com.example.config

/**
 * Centralized Nearbest configuration.
 * Modify branding, Bayesian ranking weights, feature flags, search hierarchies,
 * categories, and PPP pricing tables here without touching UI or repository logic.
 */
object NearbestConfig {
    const val BRAND_NAME = "Nearbest"
    const val BOOTSTRAP_ADMIN_EMAIL = "karimabdalaty2009@gmail.com"

    // Bayesian Average defaults: score = (v / (v + m)) * R + (m / (v + m)) * C
    const val DEFAULT_BAYESIAN_M = 10
    const val DEFAULT_BAYESIAN_C = 7.0

    // Trust & Anti-Abuse defaults
    const val MAX_SAME_DAY_REVIEWS_BEFORE_FLAG = 3
    const val FIRST_MONTH_FREE_DEFAULT = true

    // Default categories (can be extended or edited in Admin Panel without code changes)
    val DEFAULT_CATEGORIES = listOf(
        "ملابس وأزياء",
        "قطع غيار سيارات",
        "مقاهي ومطاعم",
        "مخابز وحلويات",
        "إلكترونيات وهواتف",
        "صيدليات وصحة",
        "سوبرماركت وبقالة",
        "خدمات وصيانة",
        "أخرى"
    )

    // Search hierarchy levels shown ONE AT A TIME per country
    enum class SearchLevel(val translationKey: String) {
        VILLAGE("level_village"),
        CITY("level_city"),
        DISTRICT("level_district"),
        GOVERNORATE("level_governorate"),
        STATE("level_state"),
        REGION("level_region"),
        COUNTRY("level_country"),
        WORLD("level_world")
    }

    fun searchLevelsForCountry(countryCode: String): List<SearchLevel> {
        return when (countryCode.uppercase()) {
            "EG" -> listOf(
                SearchLevel.VILLAGE,
                SearchLevel.CITY,
                SearchLevel.DISTRICT,
                SearchLevel.GOVERNORATE,
                SearchLevel.COUNTRY,
                SearchLevel.WORLD
            )
            "US" -> listOf(
                SearchLevel.CITY,
                SearchLevel.STATE,
                SearchLevel.COUNTRY,
                SearchLevel.WORLD
            )
            else -> listOf(
                SearchLevel.CITY,
                SearchLevel.REGION,
                SearchLevel.COUNTRY,
                SearchLevel.WORLD
            )
        }
    }

    // Business subscription base USD prices per size & plan tier
    enum class BusinessSize(val id: String, val monthlyUsd: Double, val sponsoredMonthlyUsd: Double, val sponsoredAnnualUsd: Double) {
        SMALL("small", 5.0, 15.0, 144.0),
        MEDIUM("medium", 25.0, 75.0, 720.0),
        LARGE("large", 99.0, 299.0, 2870.0);

        companion object {
            fun fromId(raw: String): BusinessSize = entries.firstOrNull { it.id == raw } ?: SMALL
        }
    }

    enum class PlanTier(val id: String, val sponsored: Boolean, val isAnnual: Boolean) {
        MONTHLY("monthly", false, false),
        MONTHLY_SPONSORED("monthly_sponsored", true, false),
        ANNUAL_SPONSORED("annual_sponsored", true, true);

        companion object {
            fun fromId(raw: String): PlanTier = entries.firstOrNull { it.id == raw } ?: MONTHLY
        }
    }

    data class CountryPricing(
        val countryCode: String,
        val countryNameAr: String,
        val countryNameEn: String,
        val phoneCode: String,
        val currency: String,
        val pppMultiplier: Double,
        val fxPerUsd: Double,
        val smallThresholdLabel: String,
        val mediumThresholdLabel: String,
        val supportsPaymobEgypt: Boolean = false
    ) {
        fun calculateLocalPrice(size: BusinessSize, tier: PlanTier): Long {
            val baseUsd = when (tier) {
                PlanTier.MONTHLY -> size.monthlyUsd
                PlanTier.MONTHLY_SPONSORED -> size.sponsoredMonthlyUsd
                PlanTier.ANNUAL_SPONSORED -> size.sponsoredAnnualUsd
            }
            // Example: Egypt Small Monthly = 5 USD * 0.25 PPP * 50.0 EGP/USD = 62.5 -> 63 EGP
            return kotlin.math.ceil(baseUsd * pppMultiplier * fxPerUsd).toLong()
        }
    }

    val DEFAULT_COUNTRY_PRICING = listOf(
        CountryPricing("EG", "مصر", "Egypt", "+20", "EGP", 0.25, 50.0, "< 50 ألف ج.م/شهر", "50–500 ألف ج.م/شهر", supportsPaymobEgypt = true),
        CountryPricing("SA", "السعودية", "Saudi Arabia", "+966", "SAR", 0.80, 3.75, "< 50 ألف ر.س/شهر", "50–500 ألف ر.س/شهر"),
        CountryPricing("AE", "الإمارات", "UAE", "+971", "AED", 0.95, 3.67, "< 60 ألف د.إ/شهر", "60–600 ألف د.إ/شهر"),
        CountryPricing("US", "أمريكا", "United States", "+1", "USD", 1.00, 1.0, "< $25k/mo", "$25k–$250k/mo"),
        CountryPricing("GB", "بريطانيا", "United Kingdom", "+44", "GBP", 0.95, 0.79, "< £20k/mo", "£20k–£200k/mo"),
        CountryPricing("DE", "ألمانيا", "Germany", "+49", "EUR", 0.90, 0.92, "< €20k/mo", "€20k–€200k/mo"),
        CountryPricing("FR", "فرنسا", "France", "+33", "EUR", 0.90, 0.92, "< €20k/mo", "€20k–€200k/mo"),
        CountryPricing("TR", "تركيا", "Turkey", "+90", "TRY", 0.30, 34.0, "< 300k ₺/mo", "300k–3M ₺/mo"),
        CountryPricing("IN", "الهند", "India", "+91", "INR", 0.20, 84.0, "< ₹5L/mo", "₹5L–₹50L/mo"),
        CountryPricing("BR", "البرازيل", "Brazil", "+55", "BRL", 0.35, 5.7, "< R$30k/mo", "R$30k–R$300k/mo"),
        CountryPricing("ID", "إندونيسيا", "Indonesia", "+62", "IDR", 0.25, 15800.0, "< Rp50M/mo", "Rp50M–Rp500M/mo")
    )
}
