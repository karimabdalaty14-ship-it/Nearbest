package com.example.ui.screens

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import com.example.data.model.AbuseReport
import com.example.data.model.LiveAppConfig
import com.example.data.model.Place
import com.example.ui.viewmodel.UiState

@Composable
fun AdminPanelScreen(
    isAdmin: Boolean,
    config: LiveAppConfig,
    placesState: UiState<List<Place>>,
    reportsState: UiState<List<AbuseReport>>,
    tr: (String) -> String,
    onSaveConfig: (LiveAppConfig) -> Unit,
    onTogglePlaceStatus: (placeId: String, status: String) -> Unit,
    onTogglePlaceVerified: (placeId: String, verified: Boolean) -> Unit,
    onResolveReport: (reportId: String, status: String) -> Unit,
    onModerateReview: (placeId: String, reviewId: String, status: String) -> Unit
) {
    if (!isAdmin) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "لوحة الإدارة متاحة لحساب المالك فقط.",
                style = MaterialTheme.typography.titleMedium
            )
        }
        return
    }

    var firstMonthFree by remember(config) { mutableStateOf(config.firstMonthFree) }
    var newCategory by remember { mutableStateOf("") }
    var categoriesList by remember(config) { mutableStateOf(config.categories) }
    var egyptPppInput by remember(config) {
        mutableStateOf(config.countryPricing.firstOrNull { it.countryCode == "EG" }?.pppMultiplier?.toString() ?: "0.25")
    }
    var translationKey by remember { mutableStateOf("home_welcome_title") }
    var translationLang by remember { mutableStateOf("ar") }
    var translationValue by remember { mutableStateOf("") }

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
            Text(tr("nav_admin"), style = MaterialTheme.typography.headlineMedium)

            // Feature flags & PPP & Categories
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("إعدادات المنصة بدون برمجة", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("مفتاح الشهر الأول مجاناً (Feature Flag)")
                        Switch(
                            checked = firstMonthFree,
                            onCheckedChange = { firstMonthFree = it },
                            modifier = Modifier.testTag("admin_first_month_free_switch")
                        )
                    }

                    OutlinedTextField(
                        value = egyptPppInput,
                        onValueChange = { egyptPppInput = it },
                        label = { Text("معامل القوة الشرائية لمصر (PPP)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newCategory,
                            onValueChange = { newCategory = it },
                            label = { Text("إضافة فئة جديدة") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            val trimmed = newCategory.trim()
                            if (trimmed.isNotBlank() && trimmed !in categoriesList) {
                                categoriesList = categoriesList + trimmed
                                newCategory = ""
                            }
                        }) { Text("إضافة") }
                    }

                    Text("تعديل ترجمة نص حيّاً (بدون كود):", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = translationLang,
                            onValueChange = { translationLang = it },
                            label = { Text("اللغة (ar/en)") },
                            singleLine = true,
                            modifier = Modifier.weight(0.35f)
                        )
                        OutlinedTextField(
                            value = translationKey,
                            onValueChange = { translationKey = it },
                            label = { Text("المفتاح") },
                            singleLine = true,
                            modifier = Modifier.weight(0.65f)
                        )
                    }
                    OutlinedTextField(
                        value = translationValue,
                        onValueChange = { translationValue = it },
                        label = { Text("النص الجديد") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            val ppp = egyptPppInput.toDoubleOrNull() ?: 0.25
                            val updatedPricing = config.countryPricing.map {
                                if (it.countryCode == "EG") it.copy(pppMultiplier = ppp) else it
                            }
                            val updatedOverrides = config.translationOverrides.toMutableMap()
                            if (translationValue.isNotBlank()) {
                                val langMap = (updatedOverrides[translationLang] ?: emptyMap()).toMutableMap()
                                langMap[translationKey] = translationValue.trim()
                                updatedOverrides[translationLang] = langMap
                            }
                            onSaveConfig(
                                config.copy(
                                    firstMonthFree = firstMonthFree,
                                    categories = categoriesList,
                                    countryPricing = updatedPricing,
                                    translationOverrides = updatedOverrides
                                )
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_save_config_button")
                    ) {
                        Text("حفظ ونشر الإعدادات")
                    }
                }
            }

            // Places moderation
            Text("مراجعة الأماكن والتوثيق", style = MaterialTheme.typography.titleLarge)
            when (placesState) {
                is UiState.Loading -> CircularProgressIndicator()
                is UiState.Error -> Text(placesState.message, color = MaterialTheme.colorScheme.error)
                is UiState.Success -> {
                    placesState.data.forEach { place ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("${place.name} (${place.status})", fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = {
                                        val next = if (place.status == "active") "suspended" else "active"
                                        onTogglePlaceStatus(place.id, next)
                                    }) {
                                        Text(if (place.status == "active") "إيقاف" else "تفعيل")
                                    }
                                    Button(onClick = {
                                        onTogglePlaceVerified(place.id, !place.verifiedBadge)
                                    }) {
                                        Text(if (place.verifiedBadge) "إزالة شارة التوثيق" else "منح شارة توثيق")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Abuse Reports moderation
            Text("البلاغات الواردة", style = MaterialTheme.typography.titleLarge)
            when (reportsState) {
                is UiState.Loading -> CircularProgressIndicator()
                is UiState.Error -> Text(reportsState.message, color = MaterialTheme.colorScheme.error)
                is UiState.Success -> {
                    if (reportsState.data.isEmpty()) {
                        Text("لا توجد بلاغات.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        reportsState.data.forEach { rep ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("${rep.reason} (${rep.status})", fontWeight = FontWeight.Bold)
                                    if (rep.status == "open") {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(onClick = {
                                                onModerateReview(rep.placeId, rep.reviewId, "removed")
                                                onResolveReport(rep.id, "resolved")
                                            }) { Text("إزالة التقييم") }
                                            OutlinedButton(onClick = {
                                                onResolveReport(rep.id, "dismissed")
                                            }) { Text("رفض البلاغ") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
