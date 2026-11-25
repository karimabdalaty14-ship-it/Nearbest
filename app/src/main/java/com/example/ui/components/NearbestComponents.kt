package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.config.NearbestConfig
import com.example.data.i18n.AppLanguage
import com.example.data.location.LocationService
import com.example.data.model.DetectedLocation
import com.example.data.model.Place
import com.example.ui.theme.VerifiedGreen
import com.example.ui.viewmodel.GpsUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NearbestTopBar(
    brandTitle: String,
    languages: List<AppLanguage>,
    currentLanguage: AppLanguage,
    onSelectLanguage: (String) -> Unit,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onOpenAssistant: () -> Unit,
    onSignOut: () -> Unit
) {
    var showLangMenu by remember { mutableStateOf(false) }

    TopAppBar(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = brandTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        actions = {
            IconButton(
                onClick = onOpenAssistant,
                modifier = Modifier.testTag("top_ai_assistant_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = "AI Assistant",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            Box {
                IconButton(
                    onClick = { showLangMenu = true },
                    modifier = Modifier.testTag("top_language_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = "Language"
                    )
                }
                DropdownMenu(
                    expanded = showLangMenu,
                    onDismissRequest = { showLangMenu = false }
                ) {
                    languages.forEach { lang ->
                        DropdownMenuItem(
                            text = { Text("${lang.name} (${lang.code})") },
                            onClick = {
                                showLangMenu = false
                                onSelectLanguage(lang.code)
                            }
                        )
                    }
                }
            }

            IconButton(
                onClick = onToggleTheme,
                modifier = Modifier.testTag("top_theme_toggle_button")
            ) {
                Icon(
                    imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = "Theme toggle",
                    tint = MaterialTheme.colorScheme.secondary
                )
            }

            IconButton(
                onClick = onSignOut,
                modifier = Modifier.testTag("top_sign_out_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = "Sign out"
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    )
}

@Composable
fun PlaceCard(
    place: Place,
    bayesianM: Int,
    bayesianC: Double,
    isSelectedForCompare: Boolean,
    tr: (String) -> String,
    onOpenPlace: () -> Unit,
    onToggleCompare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val avg = place.averageOutOf10
    val satisfaction = place.satisfactionPercent
    val bayesian = place.bayesianScore(bayesianM, bayesianC)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenPlace)
            .testTag("place_card_${place.id}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!place.logoUri.isNullOrBlank()) {
                        AsyncImage(
                            model = place.logoUri,
                            contentDescription = place.name,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Storefront,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = place.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (place.verifiedBadge) {
                                Icon(
                                    imageVector = Icons.Rounded.Verified,
                                    contentDescription = tr("verified_badge"),
                                    tint = VerifiedGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = place.category,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (place.sponsored) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = tr("sponsored_badge"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onToggleCompare,
                        modifier = Modifier.testTag("compare_toggle_${place.id}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.CompareArrows,
                            contentDescription = tr("nav_compare"),
                            tint = if (isSelectedForCompare) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (place.description.isNotBlank()) {
                Text(
                    text = place.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = place.displayLocationLine(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Score row: never show a score if 0 verified reviews!
            if (avg == null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = tr("no_reviews_yet"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "${"%.1f".format(avg)} / 10",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "(${place.verifiedCount} ${tr("reviews_count_label")})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (satisfaction != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "$satisfaction% 👍",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "B: ${"%.1f".format(bayesian)}",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LocationBanner(
    gpsState: GpsUiState,
    activeLocation: DetectedLocation?,
    tr: (String) -> String,
    onRequestGps: () -> Unit,
    onOpenManualPicker: () -> Unit,
    onClearLocation: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = activeLocation?.shortBadge()?.takeIf { it.isNotBlank() }?.let { "📍 $it" }
                            ?: tr("use_my_location"),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onRequestGps,
                        modifier = Modifier.testTag("use_my_location_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(tr("use_my_location"))
                    }
                }
            }

            when (gpsState) {
                GpsUiState.Waiting -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(tr("location_waiting"), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                GpsUiState.PermissionDenied -> {
                    Text(
                        text = tr("location_denied"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                GpsUiState.Unavailable -> {
                    Text(
                        text = tr("location_unavailable"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                else -> Unit
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onOpenManualPicker,
                    modifier = Modifier.testTag("manual_location_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (activeLocation == null) "اختيار يدوي / Manual" else "تغيير / Change")
                }
                if (activeLocation != null) {
                    TextButton(onClick = onClearLocation) {
                        Text("الكل / Clear")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SingleLevelSearchBar(
    countryCode: String,
    selectedIndex: Int,
    tr: (String) -> String,
    onSelectIndex: (Int) -> Unit
) {
    val levels = NearbestConfig.searchLevelsForCountry(countryCode)
    val safeIdx = selectedIndex.coerceIn(0, levels.lastIndex)
    val activeLevel = levels[safeIdx]

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "${tr("search_level_prefix")} ${tr(activeLevel.translationKey)}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            levels.forEachIndexed { idx, level ->
                FilterChip(
                    selected = idx == safeIdx,
                    onClick = { onSelectIndex(idx) },
                    label = { Text(tr(level.translationKey)) },
                    modifier = Modifier.testTag("search_level_${level.name.lowercase()}")
                )
            }
        }
    }
}

@Composable
fun ManualLocationDialog(
    initial: DetectedLocation?,
    onDismiss: () -> Unit,
    onConfirm: (DetectedLocation, Boolean) -> Unit
) {
    var countryCode by remember { mutableStateOf(initial?.countryCode ?: "EG") }
    var country by remember { mutableStateOf(initial?.country ?: "مصر") }
    var governorate by remember { mutableStateOf(initial?.governorate ?: "الشرقية") }
    var district by remember { mutableStateOf(initial?.district ?: "فاقوس") }
    var city by remember { mutableStateOf(initial?.city ?: "فاقوس") }
    var village by remember { mutableStateOf(initial?.village ?: "") }
    var rememberLocation by remember { mutableStateOf(initial?.savedForFutureSessions ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تحديد الموقع يدوياً / Select Location") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(
                        onClick = {
                            countryCode = "EG"; country = "مصر"
                            governorate = "الشرقية"; district = "فاقوس"; city = "فاقوس"
                        },
                        label = { Text("مصر") }
                    )
                    AssistChip(
                        onClick = {
                            countryCode = "SA"; country = "السعودية"
                            governorate = "الرياض"; district = ""; city = "الرياض"
                        },
                        label = { Text("السعودية") }
                    )
                    AssistChip(
                        onClick = {
                            countryCode = "US"; country = "United States"
                            governorate = "California"; district = ""; city = "San Francisco"
                        },
                        label = { Text("USA") }
                    )
                }

                if (countryCode == "EG") {
                    Text("اختر المحافظة والمركز:", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LocationService.EGYPT_GOVERNORATES.keys.take(3).forEach { gov ->
                            FilterChip(
                                selected = governorate == gov,
                                onClick = {
                                    governorate = gov
                                    val firstCity = LocationService.EGYPT_GOVERNORATES[gov]?.firstOrNull().orEmpty()
                                    district = firstCity
                                    city = firstCity
                                },
                                label = { Text(gov) }
                            )
                        }
                    }
                    val cities = LocationService.EGYPT_GOVERNORATES[governorate].orEmpty()
                    if (cities.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            cities.take(3).forEach { c ->
                                FilterChip(
                                    selected = city == c,
                                    onClick = { city = c; district = c },
                                    label = { Text(c) }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = governorate,
                    onValueChange = { governorate = it },
                    label = { Text("المحافظة / الولاية / المنطقة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    label = { Text("المدينة / المركز") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = village,
                    onValueChange = { village = it },
                    label = { Text("القرية (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = rememberLocation,
                        onCheckedChange = { rememberLocation = it }
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("حفظ الموقع للجلسات القادمة (اختياري)", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        DetectedLocation(
                            village = village,
                            city = city,
                            district = district,
                            governorate = governorate,
                            country = country,
                            countryCode = countryCode,
                            savedForFutureSessions = rememberLocation
                        ),
                        rememberLocation
                    )
                }
            ) {
                Text("تأكيد")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
