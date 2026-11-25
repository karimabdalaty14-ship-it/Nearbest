package com.example.data.payment

import com.example.config.NearbestConfig

enum class PaymentProviderType(val id: String, val labelAr: String, val labelEn: String) {
    MERCHANT_OF_RECORD("merchant_of_record", "بطاقة عالمية (Merchant of Record)", "Global Card (Merchant of Record)"),
    PAYMOB_VODAFONE_CASH("paymob_vodafone_cash", "فودافون كاش / محافظ مصر (Paymob)", "Vodafone Cash / Wallets (Paymob)"),
    PAYMOB_FAWRY("paymob_fawry", "فوري للدفع النقدي (Paymob)", "Fawry Cash Reference (Paymob)");

    companion object {
        fun fromId(raw: String): PaymentProviderType = entries.firstOrNull { it.id == raw } ?: MERCHANT_OF_RECORD
    }
}

data class CheckoutRequest(
    val placeId: String,
    val placeCountryCode: String,
    val placePhoneCode: String,
    val billingCountryCode: String,
    val billingPhone: String,
    val businessSize: NearbestConfig.BusinessSize,
    val planTier: NearbestConfig.PlanTier,
    val pricing: NearbestConfig.CountryPricing,
    val firstMonthFree: Boolean,
    val provider: PaymentProviderType
)

sealed interface CheckoutValidationResult {
    data class Valid(
        val finalAmountLocal: Long,
        val invoicePreviewCode: String
    ) : CheckoutValidationResult

    data class AntiFraudRejected(val reasonAr: String, val reasonEn: String) : CheckoutValidationResult
}

/**
 * Replaceable payment provider abstraction with PPP anti-fraud validation.
 * Ensures billing country matches business location and local phone code.
 */
interface PaymentGateway {
    fun validateAndPrepareCheckout(request: CheckoutRequest): CheckoutValidationResult
}

class NearbestPaymentGateway : PaymentGateway {
    override fun validateAndPrepareCheckout(request: CheckoutRequest): CheckoutValidationResult {
        // Anti-manipulation rule 1: Billing country must match business country
        if (!request.billingCountryCode.equals(request.placeCountryCode, ignoreCase = true)) {
            return CheckoutValidationResult.AntiFraudRejected(
                reasonAr = "منع التلاعب: دولة الفوترة يجب أن تطابق دولة عنوان النشاط المسجّل.",
                reasonEn = "Anti-fraud check: Billing country must match the registered business country."
            )
        }

        // Anti-manipulation rule 2: Phone number must include the local country dialing code
        val normalizedPhone = request.billingPhone.trim()
        if (!normalizedPhone.startsWith(request.pricing.phoneCode) || normalizedPhone.length < 8) {
            return CheckoutValidationResult.AntiFraudRejected(
                reasonAr = "يرجى إدخال رقم هاتف محلي يبدأ بكود الدولة (${request.pricing.phoneCode}).",
                reasonEn = "Please enter a valid local phone number starting with ${request.pricing.phoneCode}."
            )
        }

        // Anti-manipulation rule 3: Egypt local Paymob methods only for EG businesses
        if ((request.provider == PaymentProviderType.PAYMOB_VODAFONE_CASH ||
                    request.provider == PaymentProviderType.PAYMOB_FAWRY) &&
            !request.pricing.supportsPaymobEgypt
        ) {
            return CheckoutValidationResult.AntiFraudRejected(
                reasonAr = "فودافون كاش وفوري متاحان للأنشطة داخل مصر فقط.",
                reasonEn = "Vodafone Cash & Fawry via Paymob are available for Egypt businesses only."
            )
        }

        val amount = if (request.firstMonthFree && !request.planTier.isAnnual) {
            0L
        } else {
            request.pricing.calculateLocalPrice(request.businessSize, request.planTier)
        }

        val prefix = when (request.provider) {
            PaymentProviderType.MERCHANT_OF_RECORD -> "MOR"
            PaymentProviderType.PAYMOB_VODAFONE_CASH -> "PMB-VC"
            PaymentProviderType.PAYMOB_FAWRY -> "PMB-FWR"
        }
        val invoiceCode = "$prefix-${request.placeCountryCode}-${System.currentTimeMillis().toString().takeLast(6)}"

        return CheckoutValidationResult.Valid(
            finalAmountLocal = amount,
            invoicePreviewCode = invoiceCode
        )
    }
}
