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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.LiveAppConfig
import com.example.data.model.Place

@Composable
fun CompareScreen(
    allPlaces: List<Place>,
    compareIds: List<String>,
    config: LiveAppConfig,
    tr: (String) -> String,
    onToggleCompare: (String) -> Unit,
    onOpenPlace: (String) -> Unit
) {
    val selectedPlaces = compareIds.mapNotNull { id -> allPlaces.firstOrNull { it.id == id } }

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
            Text(tr("compare_title"), style = MaterialTheme.typography.headlineMedium)

            if (allPlaces.isEmpty()) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Text(
                        text = tr("no_places_desc"),
                        modifier = Modifier.padding(20.dp),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
                return@Column
            }

            Text(tr("compare_pick_hint"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            // Quick selector chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                allPlaces.take(6).forEach { place ->
                    FilterChip(
                        selected = place.id in compareIds,
                        onClick = { onToggleCompare(place.id) },
                        label = { Text(place.name, maxLines = 1) }
                    )
                }
            }

            if (selectedPlaces.size < 2) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Text(
                        text = "تم تحديد ${selectedPlaces.size}/2 — اختر مكانين لبدء المقارنة.",
                        modifier = Modifier.padding(18.dp),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            } else {
                val p1 = selectedPlaces[0]
                val p2 = selectedPlaces[1]
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CompareRowHeader(p1, p2, onOpenPlace)
                        HorizontalDivider()
                        CompareMetricRow(
                            label = tr("score_out_of_10"),
                            v1 = p1.averageOutOf10?.let { "${"%.1f".format(it)} / 10" } ?: tr("no_reviews_yet"),
                            v2 = p2.averageOutOf10?.let { "${"%.1f".format(it)} / 10" } ?: tr("no_reviews_yet")
                        )
                        CompareMetricRow(
                            label = tr("reviews_count_label"),
                            v1 = "${p1.verifiedCount}",
                            v2 = "${p2.verifiedCount}"
                        )
                        CompareMetricRow(
                            label = tr("satisfaction_label"),
                            v1 = p1.satisfactionPercent?.let { "$it%" } ?: "—",
                            v2 = p2.satisfactionPercent?.let { "$it%" } ?: "—"
                        )
                        CompareMetricRow(
                            label = "Bayesian",
                            v1 = if (p1.verifiedCount > 0) "%.2f".format(p1.bayesianScore(config.bayesianM, config.bayesianC)) else "—",
                            v2 = if (p2.verifiedCount > 0) "%.2f".format(p2.bayesianScore(config.bayesianM, config.bayesianC)) else "—"
                        )
                        CompareMetricRow(
                            label = tr("field_category"),
                            v1 = p1.category,
                            v2 = p2.category
                        )
                        CompareMetricRow(
                            label = tr("field_city"),
                            v1 = p1.displayLocationLine(),
                            v2 = p2.displayLocationLine()
                        )
                        CompareMetricRow(
                            label = tr("field_phone"),
                            v1 = "${p1.phoneCode} ${p1.businessPhone}",
                            v2 = "${p2.phoneCode} ${p2.businessPhone}"
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun CompareRowHeader(p1: Place, p2: Place, onOpenPlace: (String) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(p1.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            TextButton(onClick = { onOpenPlace(p1.id) }) { Text("فتح / Open") }
        }
        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(p2.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            TextButton(onClick = { onOpenPlace(p2.id) }) { Text("فتح / Open") }
        }
    }
}

@Composable
private fun CompareMetricRow(label: String, v1: String, v2: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(v1, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            Text(v2, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
    }
}
