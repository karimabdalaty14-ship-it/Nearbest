package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.AddBusiness
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.DetectedLocation
import com.example.data.model.LiveAppConfig
import com.example.data.model.Place
import com.example.ui.components.LocationBanner
import com.example.ui.components.ManualLocationDialog
import com.example.ui.components.PlaceCard
import com.example.ui.components.SingleLevelSearchBar
import com.example.ui.viewmodel.GpsUiState
import com.example.ui.viewmodel.SortOrder
import com.example.ui.viewmodel.UiState

@Composable
fun ExploreScreen(
    placesState: UiState<List<Place>>,
    filteredPlaces: List<Place>,
    config: LiveAppConfig,
    searchQuery: String,
    selectedCategory: String?,
    sortOrder: SortOrder,
    gpsState: GpsUiState,
    activeLocation: DetectedLocation?,
    searchLevelIndex: Int,
    compareIds: List<String>,
    tr: (String) -> String,
    onSearchQueryChange: (String) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onSelectSortOrder: (SortOrder) -> Unit,
    onRequestGps: () -> Unit,
    onSetManualLocation: (DetectedLocation, Boolean) -> Unit,
    onClearLocation: () -> Unit,
    onSelectSearchLevel: (Int) -> Unit,
    onOpenPlace: (String) -> Unit,
    onToggleCompare: (String) -> Unit,
    onNavigateCompare: () -> Unit,
    onNavigateAddPlace: () -> Unit
) {
    var showManualDialog by remember { mutableStateOf(false) }

    if (showManualDialog) {
        ManualLocationDialog(
            initial = activeLocation,
            onDismiss = { showManualDialog = false },
            onConfirm = { loc, rememberFlag ->
                onSetManualLocation(loc, rememberFlag)
                showManualDialog = false
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text(tr("search_hint")) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("explore_search_input")
                )
            }

            item {
                LocationBanner(
                    gpsState = gpsState,
                    activeLocation = activeLocation,
                    tr = tr,
                    onRequestGps = onRequestGps,
                    onOpenManualPicker = { showManualDialog = true },
                    onClearLocation = onClearLocation
                )
            }

            item {
                SingleLevelSearchBar(
                    countryCode = activeLocation?.countryCode ?: "EG",
                    selectedIndex = searchLevelIndex,
                    tr = tr,
                    onSelectIndex = onSelectSearchLevel
                )
            }

            // Category chips
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { onSelectCategory(null) },
                        label = { Text("الكل / All") }
                    )
                    config.categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { onSelectCategory(if (selectedCategory == cat) null else cat) },
                            label = { Text(cat) }
                        )
                    }
                }
            }

            // Sort options
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = sortOrder == SortOrder.BAYESIAN,
                        onClick = { onSelectSortOrder(SortOrder.BAYESIAN) },
                        label = { Text(tr("sort_bayesian")) }
                    )
                    FilterChip(
                        selected = sortOrder == SortOrder.MOST_REVIEWED,
                        onClick = { onSelectSortOrder(SortOrder.MOST_REVIEWED) },
                        label = { Text(tr("sort_most_reviewed")) }
                    )
                    FilterChip(
                        selected = sortOrder == SortOrder.NEWEST,
                        onClick = { onSelectSortOrder(SortOrder.NEWEST) },
                        label = { Text(tr("sort_newest")) }
                    )
                }
            }

            if (compareIds.isNotEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${tr("nav_compare")}: ${compareIds.size}/2",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Button(onClick = onNavigateCompare) {
                                Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = null)
                                Spacer(Modifier.size(6.dp))
                                Text(tr("nav_compare"))
                            }
                        }
                    }
                }
            }

            when (placesState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(
                                text = placesState.message,
                                modifier = Modifier.padding(16.dp),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (filteredPlaces.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Storefront,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Text(
                                        text = tr("no_places_title"),
                                        style = MaterialTheme.typography.titleLarge,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = tr("no_places_desc"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Button(
                                        onClick = onNavigateAddPlace,
                                        modifier = Modifier.testTag("empty_add_place_button")
                                    ) {
                                        Icon(Icons.Rounded.AddBusiness, contentDescription = null)
                                        Spacer(Modifier.size(8.dp))
                                        Text(tr("home_card_add_title"))
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredPlaces, key = { it.id }) { place ->
                            PlaceCard(
                                place = place,
                                bayesianM = config.bayesianM,
                                bayesianC = config.bayesianC,
                                isSelectedForCompare = place.id in compareIds,
                                tr = tr,
                                onOpenPlace = { onOpenPlace(place.id) },
                                onToggleCompare = { onToggleCompare(place.id) }
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }

        FloatingActionButton(
            onClick = onNavigateAddPlace,
            containerColor = MaterialTheme.colorScheme.secondary,
            contentColor = MaterialTheme.colorScheme.onSecondary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("explore_fab_add_place")
        ) {
            Icon(Icons.Rounded.AddBusiness, contentDescription = tr("home_card_add_title"))
        }
    }
}
