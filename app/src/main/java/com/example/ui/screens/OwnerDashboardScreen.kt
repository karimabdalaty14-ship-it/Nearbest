package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Place
import com.example.data.model.ReviewToken
import com.example.data.model.SubscriptionRecord
import com.example.ui.viewmodel.UiState

@Composable
fun OwnerDashboardScreen(
    ownerPlacesState: UiState<List<Place>>,
    subscriptionsState: UiState<List<SubscriptionRecord>>,
    selectedPlaceTokens: List<ReviewToken>,
    tr: (String) -> String,
    onSelectPlaceForTokens: (String) -> Unit,
    onOpenPlace: (String) -> Unit,
    onGenerateToken: (String) -> Unit,
    onCancelSubscription: (subId: String, placeId: String) -> Unit
) {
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
            Text(tr("nav_owner"), style = MaterialTheme.typography.headlineMedium)

            Text(
                text = "يمكن لمالك العلامة الرد علناً على التقييمات وإصدار رموز تقييم لمرة واحدة للعملاء، ولا يمكنه تعديل أو حذف أي تقييم.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            when (ownerPlacesState) {
                is UiState.Loading -> CircularProgressIndicator()
                is UiState.Error -> Text(ownerPlacesState.message, color = MaterialTheme.colorScheme.error)
                is UiState.Success -> {
                    val places = ownerPlacesState.data
                    if (places.isEmpty()) {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Text(
                                text = "لم تضف أي مكان بعد. أضف علامتك أو محلك لمتابعة إحصائياته والرد على العملاء.",
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    } else {
                        places.forEach { place ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(place.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    val statsText = if (place.verifiedCount == 0L) {
                                        tr("no_reviews_yet")
                                    } else {
                                        "التقييم: ${"%.1f".format(place.averageOutOf10)}/10 • ${place.verifiedCount} ${tr("reviews_count_label")} • رضا ${place.satisfactionPercent ?: 0}%"
                                    }
                                    Text(statsText, style = MaterialTheme.typography.bodyMedium)

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { onOpenPlace(place.id) }) {
                                            Text("فتح وردود")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onSelectPlaceForTokens(place.id)
                                                onGenerateToken(place.id)
                                            },
                                            modifier = Modifier.testTag("generate_token_${place.id}")
                                        ) {
                                            Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.size(6.dp))
                                            Text("إصدار رمز تقييم لمرة واحدة")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (selectedPlaceTokens.isNotEmpty()) {
                Text("رموز التقييم الصادرة (مرة واحدة):", style = MaterialTheme.typography.titleMedium)
                selectedPlaceTokens.take(8).forEach { token ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(token.code, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (token.status == "issued") "متاح للاستخدام" else "تم استخدامه",
                                color = if (token.status == "issued") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Text("الاشتراكات النشطة والفواتير:", style = MaterialTheme.typography.titleLarge)
            when (subscriptionsState) {
                is UiState.Loading -> CircularProgressIndicator()
                is UiState.Error -> Text(subscriptionsState.message, color = MaterialTheme.colorScheme.error)
                is UiState.Success -> {
                    val subs = subscriptionsState.data
                    if (subs.isEmpty()) {
                        Text("لا توجد اشتراكات حالياً.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        subs.forEach { sub ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("${sub.planTier} • ${sub.amountLocal.toLong()} ${sub.currency}", fontWeight = FontWeight.Bold)
                                        Text("${sub.paymentProvider} • ${sub.status}", style = MaterialTheme.typography.bodyMedium)
                                    }
                                    if (sub.status == "active") {
                                        OutlinedButton(onClick = { onCancelSubscription(sub.id, sub.placeId) }) {
                                            Text(tr("cancel_subscription"))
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
