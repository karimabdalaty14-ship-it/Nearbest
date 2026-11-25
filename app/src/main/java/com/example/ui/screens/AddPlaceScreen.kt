package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.config.NearbestConfig
import com.example.data.model.DetectedLocation
import com.example.data.model.LiveAppConfig
import com.example.ui.viewmodel.GpsUiState

@Composable
fun AddPlaceScreen(
    config: LiveAppConfig,
    gpsState: GpsUiState,
    activeLocation: DetectedLocation?,
    tr: (String) -> String,
    onRequestGps: () -> Unit,
    onSavePlace: (
        name: String,
        category: String,
        description: String,
        countryCode: String,
        phoneCode: String,
        businessPhone: String,
        village: String,
        city: String,
        district: String,
        governorate: String,
        country: String,
        latitude: Double?,
        longitude: Double?,
        logoUri: String?,
        photoUris: List<String>,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) -> Unit,
    onViewCreatedPlace: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(config.categories.firstOrNull() ?: "أخرى") }
    var description by remember { mutableStateOf("") }
    var countryCode by remember { mutableStateOf(activeLocation?.countryCode ?: "EG") }
    var phoneCode by remember { mutableStateOf("+20") }
    var businessPhone by remember { mutableStateOf("") }
    var village by remember { mutableStateOf(activeLocation?.village ?: "") }
    var city by remember { mutableStateOf(activeLocation?.city ?: "") }
    var district by remember { mutableStateOf(activeLocation?.district ?: "") }
    var governorate by remember { mutableStateOf(activeLocation?.governorate ?: "") }
    var country by remember { mutableStateOf(activeLocation?.country ?: "مصر") }
    var logoUri by remember { mutableStateOf<Uri?>(null) }
    var photoUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var createdPlaceId by remember { mutableStateOf<String?>(null) }

    // Auto-fill location fields when GPS detects a new location
    LaunchedEffect(activeLocation) {
        if (activeLocation != null) {
            countryCode = activeLocation.countryCode
            village = activeLocation.village
            city = activeLocation.city
            district = activeLocation.district
            governorate = activeLocation.governorate
            if (activeLocation.country.isNotBlank()) country = activeLocation.country
            val matchedPricing = config.countryPricing.firstOrNull {
                it.countryCode.equals(activeLocation.countryCode, ignoreCase = true)
            }
            if (matchedPricing != null) phoneCode = matchedPricing.phoneCode
        }
    }

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) logoUri = uri }

    val photosPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris -> if (uris.isNotEmpty()) photoUris = uris }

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
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = tr("add_place_title"),
                style = MaterialTheme.typography.headlineMedium
            )

            if (createdPlaceId != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = tr("add_place_success_title"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = tr("add_place_success_desc"),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = { onViewCreatedPlace(createdPlaceId!!) },
                            modifier = Modifier.testTag("created_place_link_button")
                        ) {
                            Text(tr("view_place_page"))
                        }
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(tr("field_name")) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_place_name_input")
            )

            Text(tr("field_category"), style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                config.categories.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat) }
                    )
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text(tr("field_description")) },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            // Country code & Phone
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = phoneCode,
                    onValueChange = { phoneCode = it },
                    label = { Text("الكود") },
                    singleLine = true,
                    modifier = Modifier.weight(0.32f)
                )
                OutlinedTextField(
                    value = businessPhone,
                    onValueChange = { businessPhone = it },
                    label = { Text(tr("field_phone")) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.68f)
                        .testTag("add_place_phone_input")
                )
            }

            // Optional Logo & Photos via zero-permission Android Photo Picker
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                    Spacer(Modifier.size(6.dp))
                    Text(tr("pick_logo"), maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        photosPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                    Spacer(Modifier.size(6.dp))
                    Text(tr("pick_photos"), maxLines = 1)
                }
            }

            if (logoUri != null || photoUris.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    logoUri?.let {
                        AsyncImage(
                            model = it,
                            contentDescription = "Logo preview",
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                    photoUris.forEach { uri ->
                        AsyncImage(
                            model = uri,
                            contentDescription = "Place photo",
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
            }

            // Location section + GPS auto-fill button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("الموقع / Location", style = MaterialTheme.typography.titleMedium)
                Button(
                    onClick = onRequestGps,
                    modifier = Modifier.testTag("add_place_gps_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (gpsState == GpsUiState.Waiting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.size(6.dp))
                    Text(tr("use_my_location"))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NearbestConfig.DEFAULT_COUNTRY_PRICING.take(4).forEach { cp ->
                    FilterChip(
                        selected = countryCode == cp.countryCode,
                        onClick = {
                            countryCode = cp.countryCode
                            country = cp.countryNameAr
                            phoneCode = cp.phoneCode
                        },
                        label = { Text(cp.countryNameAr) }
                    )
                }
            }

            OutlinedTextField(
                value = village,
                onValueChange = { village = it },
                label = { Text(tr("field_village")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    label = { Text(tr("field_city")) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = district,
                    onValueChange = { district = it },
                    label = { Text(tr("field_district")) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = governorate,
                    onValueChange = { governorate = it },
                    label = { Text(tr("field_governorate")) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = country,
                    onValueChange = { country = it },
                    label = { Text(tr("field_country")) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            if (errorMsg != null) {
                Text(errorMsg!!, color = MaterialTheme.colorScheme.error)
            }

            Button(
                onClick = {
                    isSaving = true
                    errorMsg = null
                    onSavePlace(
                        name, category, description, countryCode, phoneCode, businessPhone,
                        village, city, district, governorate, country,
                        activeLocation?.latitude, activeLocation?.longitude,
                        logoUri?.toString(), photoUris.map { it.toString() },
                        { newId ->
                            isSaving = false
                            createdPlaceId = newId
                        },
                        { err ->
                            isSaving = false
                            errorMsg = err
                        }
                    )
                },
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_place_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Text(tr("save_place"), style = MaterialTheme.typography.titleMedium)
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
