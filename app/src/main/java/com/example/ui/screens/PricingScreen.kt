package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.config.NearbestConfig
import com.example.data.model.LiveAppConfig
import com.example.data.model.Place
import com.example.data.payment.PaymentProviderType

@Composable
fun PricingScreen(
    config: LiveAppConfig,
    ownerPlaces: List<Place>,
    tr: (String) -> String,
    onSubscribe: (
        place: Place,
        tier: NearbestConfig.PlanTier,
        size: NearbestConfig.BusinessSize,
        billingCountryCode: String,
        billingPhone: String,
        provider: PaymentProviderType,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) -> Unit
) {
    var selectedCountry by remember(config.countryPricing) {
        mutableStateOf(config.countryPricing.firstOrNull() ?: NearbestConfig.DEFAULT_COUNTRY_PRICING.first())
    }
    var selectedSize by remember { mutableStateOf(NearbestConfig.BusinessSize.SMALL) }
    var selectedPlace by remember(ownerPlaces) { mutableStateOf(ownerPlaces.firstOrNull()) }
    var billingPhone by remember(selectedCountry) { mutableStateOf(selectedCountry.phoneCode) }
    var selectedProvider by remember { mutableStateOf(PaymentProviderType.MERCHANT_OF_RECORD) }
    var checkoutMessage by remember { mutableStateOf<String?>(null) }
    var checkoutError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(tr("pricing_title"), style = MaterialTheme.typography.headlineMedium)

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(tr("pricing_free_note"), style = MaterialTheme.typography.bodyMedium)
                }
            }

            if (config.firstMonthFree) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = "🎁 ${tr("first_month_free_badge")}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            // Country PPP selector
            Text("الدولة والعملة (تسعير حسب القوة الشرائية):", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                config.countryPricing.forEach { cp ->
                    FilterChip(
                        selected = selectedCountry.countryCode == cp.countryCode,
                        onClick = {
                            selectedCountry = cp
                            billingPhone = cp.phoneCode
                            if (!cp.supportsPaymobEgypt && selectedProvider != PaymentProviderType.MERCHANT_OF_RECORD) {
                                selectedProvider = PaymentProviderType.MERCHANT_OF_RECORD
                            }
                        },
                        label = { Text("${cp.countryNameAr} (${cp.currency})") }
                    )
                }
            }

            // Business Size selector
            Text("حجم النشاط التجاري:", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedSize == NearbestConfig.BusinessSize.SMALL,
                    onClick = { selectedSize = NearbestConfig.BusinessSize.SMALL },
                    label = { Text("صغير (${selectedCountry.smallThresholdLabel})") }
                )
                FilterChip(
                    selected = selectedSize == NearbestConfig.BusinessSize.MEDIUM,
                    onClick = { selectedSize = NearbestConfig.BusinessSize.MEDIUM },
                    label = { Text("متوسط (${selectedCountry.mediumThresholdLabel})") }
                )
                FilterChip(
                    selected = selectedSize == NearbestConfig.BusinessSize.LARGE,
                    onClick = { selectedSize = NearbestConfig.BusinessSize.LARGE },
                    label = { Text("كبير") }
                )
            }

            // Owner Place & Payment Method
            if (ownerPlaces.isNotEmpty()) {
                Text("اختر مكانك للاشتراك:", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ownerPlaces.forEach { p ->
                        FilterChip(
                            selected = selectedPlace?.id == p.id,
                            onClick = { selectedPlace = p },
                            label = { Text(p.name) }
                        )
                    }
                }
            } else {
                Text(
                    text = "أضف مكانك أولاً من صفحة 'أضف مكاني' لتفعيل اشتراك أعمال.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            OutlinedTextField(
                value = billingPhone,
                onValueChange = { billingPhone = it },
                label = { Text("رقم هاتف الفوترة (${selectedCountry.phoneCode})") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedProvider == PaymentProviderType.MERCHANT_OF_RECORD,
                    onClick = { selectedProvider = PaymentProviderType.MERCHANT_OF_RECORD },
                    label = { Text(PaymentProviderType.MERCHANT_OF_RECORD.labelAr) }
                )
                if (selectedCountry.supportsPaymobEgypt) {
                    FilterChip(
                        selected = selectedProvider == PaymentProviderType.PAYMOB_VODAFONE_CASH,
                        onClick = { selectedProvider = PaymentProviderType.PAYMOB_VODAFONE_CASH },
                        label = { Text(PaymentProviderType.PAYMOB_VODAFONE_CASH.labelAr) }
                    )
                    FilterChip(
                        selected = selectedProvider == PaymentProviderType.PAYMOB_FAWRY,
                        onClick = { selectedProvider = PaymentProviderType.PAYMOB_FAWRY },
                        label = { Text(PaymentProviderType.PAYMOB_FAWRY.labelAr) }
                    )
                }
            }

            if (checkoutMessage != null) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(checkoutMessage!!, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (checkoutError != null) {
                Text(checkoutError!!, color = MaterialTheme.colorScheme.error)
            }

            // 3 Plan Cards
            NearbestConfig.PlanTier.entries.forEach { tier ->
                val localPrice = selectedCountry.calculateLocalPrice(selectedSize, tier)
                val title = when (tier) {
                    NearbestConfig.PlanTier.MONTHLY -> "الباقة الشهرية الأساسية"
                    NearbestConfig.PlanTier.MONTHLY_SPONSORED -> "الباقة الشهرية + ظهور ممول أول البحث"
                    NearbestConfig.PlanTier.ANNUAL_SPONSORED -> "الباقة السنوية + ظهور ممول (خصم 20%)"
                }
                val desc = when (tier) {
                    NearbestConfig.PlanTier.MONTHLY -> "لوحة تحكم كاملة، رموز تقييم لمرة واحدة للعملاء، وإحصائيات موثّقة."
                    NearbestConfig.PlanTier.MONTHLY_SPONSORED -> "كل مميزات الشهرية + أولوية الظهور في نتائج البحث بعلامة \"ممول\" واضحة."
                    NearbestConfig.PlanTier.ANNUAL_SPONSORED -> "توفير 20% سنوياً + ظهور ممول أول البحث مع فاتورة وإلغاء في أي وقت."
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(desc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "$localPrice ${selectedCountry.currency}" + if (tier.isAnnual) " / سنوياً" else " / شهرياً",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Button(
                            onClick = {
                                val place = selectedPlace
                                if (place == null) {
                                    checkoutError = "يرجى إضافة مكان أولاً قبل الاشتراك."
                                    return@Button
                                }
                                checkoutError = null
                                checkoutMessage = null
                                onSubscribe(
                                    place,
                                    tier,
                                    selectedSize,
                                    selectedCountry.countryCode,
                                    billingPhone,
                                    selectedProvider,
                                    { invoice -> checkoutMessage = "تم تفعيل الاشتراك! رقم الفاتورة: $invoice" },
                                    { err -> checkoutError = err }
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("subscribe_${tier.id}")
                        ) {
                            Text(tr("subscribe_now"))
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
