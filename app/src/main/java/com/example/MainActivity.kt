package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.AddBusiness
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Store
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.configureAppCheck
import com.example.data.i18n.TranslationManager
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.components.NearbestTopBar
import com.example.ui.screens.AddPlaceScreen
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.CompareScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OwnerDashboardScreen
import com.example.ui.screens.PlaceDetailScreen
import com.example.ui.screens.PricingScreen
import com.example.ui.theme.NearbestTheme
import com.example.ui.viewmodel.NearbestViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

enum class NearbestDestination {
    HOME,
    EXPLORE,
    COMPARE,
    PRICING,
    OWNER,
    ADMIN,
    ADD_PLACE,
    PLACE_DETAIL,
    ASSISTANT
}

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // STEP 1: Mandatory App Check setup with launch intent before UI or Firebase operations
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            AppRoot()
        }
    }
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    // Pre-auth preferences for AuthScreen
    val preAuthTranslator = remember(context) { TranslationManager(context.applicationContext) }
    val preAuthLanguages by preAuthTranslator.languages.collectAsStateWithLifecycle()
    val preAuthCurrentLang by preAuthTranslator.currentLanguage.collectAsStateWithLifecycle()
    var preAuthDarkTheme by remember { mutableStateOf(true) }

    val user = currentUser
    if (user == null) {
        CompositionLocalProvider(
            LocalLayoutDirection provides if (preAuthCurrentLang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
        ) {
            NearbestTheme(darkTheme = preAuthDarkTheme) {
                AuthScreen(
                    tr = { key -> preAuthTranslator.tr(key) },
                    languages = preAuthLanguages,
                    currentLanguage = preAuthCurrentLang,
                    onLanguageSelected = { code -> preAuthTranslator.setLanguage(code) },
                    isDarkTheme = preAuthDarkTheme,
                    onToggleTheme = { preAuthDarkTheme = !preAuthDarkTheme },
                    onAuthSuccess = {}
                )
            }
        }
    } else {
        key(user.uid) {
            val viewModel: NearbestViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        NearbestViewModel.create(app, user.uid)
                    }
                }
            )
            NearbestMainScaffold(viewModel = viewModel)
        }
    }
}

@Composable
fun NearbestMainScaffold(viewModel: NearbestViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val isDarkTheme by viewModel.isDarkTheme.collectAsStateWithLifecycle()
    val languages by viewModel.languages.collectAsStateWithLifecycle()
    val currentLanguage by viewModel.currentLanguage.collectAsStateWithLifecycle()
    val liveConfig by viewModel.liveConfig.collectAsStateWithLifecycle()
    val activePlacesState by viewModel.activePlacesState.collectAsStateWithLifecycle()
    val ownerPlacesState by viewModel.ownerPlacesState.collectAsStateWithLifecycle()
    val mySubscriptionsState by viewModel.mySubscriptionsState.collectAsStateWithLifecycle()
    val selectedPlaceReviewsState by viewModel.selectedPlaceReviewsState.collectAsStateWithLifecycle()
    val selectedOwnerTokens by viewModel.selectedOwnerTokens.collectAsStateWithLifecycle()
    val adminPlacesState by viewModel.adminPlacesState.collectAsStateWithLifecycle()
    val adminReportsState by viewModel.adminReportsState.collectAsStateWithLifecycle()

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val gpsState by viewModel.gpsState.collectAsStateWithLifecycle()
    val activeLocation by viewModel.activeLocation.collectAsStateWithLifecycle()
    val searchLevelIndex by viewModel.searchLevelIndex.collectAsStateWithLifecycle()
    val selectedPlaceId by viewModel.selectedPlaceId.collectAsStateWithLifecycle()
    val compareIds by viewModel.comparePlaceIds.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val aiMessages by viewModel.aiMessages.collectAsStateWithLifecycle()
    val aiStreamingText by viewModel.aiStreamingText.collectAsStateWithLifecycle()
    val aiError by viewModel.aiError.collectAsStateWithLifecycle()

    var currentDest by remember { mutableStateOf(NearbestDestination.HOME) }
    var previousDest by remember { mutableStateOf(NearbestDestination.HOME) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    // Location permission launcher triggered ONLY when user taps "Use My Location"
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.detectGpsLocation()
        } else {
            viewModel.onLocationPermissionDenied()
        }
    }

    fun requestGpsOnUserTap() {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCoarse) {
            viewModel.detectGpsLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
            )
        }
    }

    fun navigateTo(dest: NearbestDestination) {
        if (dest != currentDest) {
            previousDest = currentDest
            currentDest = dest
        }
    }

    if (currentDest != NearbestDestination.HOME) {
        BackHandler {
            currentDest = if (currentDest == NearbestDestination.PLACE_DETAIL) {
                previousDest
            } else {
                NearbestDestination.HOME
            }
        }
    }

    val allActivePlaces = (activePlacesState as? UiState.Success)?.data.orEmpty()
    val filteredPlaces = remember(allActivePlaces, searchQuery, selectedCategory, sortOrder, activeLocation, searchLevelIndex, liveConfig) {
        viewModel.filterAndRankPlaces(allActivePlaces)
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides if (currentLanguage.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    ) {
        NearbestTheme(darkTheme = isDarkTheme) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 840.dp

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        Column {
                            NearbestTopBar(
                                brandTitle = viewModel.tr("app_name"),
                                languages = languages,
                                currentLanguage = currentLanguage,
                                onSelectLanguage = { viewModel.selectLanguage(it) },
                                isDarkTheme = isDarkTheme,
                                onToggleTheme = { viewModel.toggleTheme() },
                                onOpenAssistant = { navigateTo(NearbestDestination.ASSISTANT) },
                                onSignOut = {
                                    signOutUser(credentialManager, scope)
                                }
                            )
                            // Top scrollable navigation strip on compact screens so all 6+ sections are 1-tap away
                            if (!useNavRail) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    TopChipNav(currentDest == NearbestDestination.HOME, viewModel.tr("nav_home")) { navigateTo(NearbestDestination.HOME) }
                                    TopChipNav(currentDest == NearbestDestination.EXPLORE, viewModel.tr("nav_explore")) { navigateTo(NearbestDestination.EXPLORE) }
                                    TopChipNav(currentDest == NearbestDestination.COMPARE, viewModel.tr("nav_compare")) { navigateTo(NearbestDestination.COMPARE) }
                                    TopChipNav(currentDest == NearbestDestination.PRICING, viewModel.tr("nav_pricing")) { navigateTo(NearbestDestination.PRICING) }
                                    TopChipNav(currentDest == NearbestDestination.OWNER, viewModel.tr("nav_owner")) { navigateTo(NearbestDestination.OWNER) }
                                    if (viewModel.isAdmin) {
                                        TopChipNav(currentDest == NearbestDestination.ADMIN, viewModel.tr("nav_admin")) { navigateTo(NearbestDestination.ADMIN) }
                                    }
                                    TopChipNav(currentDest == NearbestDestination.ASSISTANT, viewModel.tr("nav_assistant")) { navigateTo(NearbestDestination.ASSISTANT) }
                                }
                            }
                        }
                    },
                    bottomBar = {
                        if (!useNavRail) {
                            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                                NavigationBarItem(
                                    selected = currentDest == NearbestDestination.HOME,
                                    onClick = { navigateTo(NearbestDestination.HOME) },
                                    icon = { Icon(Icons.Rounded.Home, contentDescription = viewModel.tr("nav_home")) },
                                    label = { Text(viewModel.tr("nav_home"), maxLines = 1) }
                                )
                                NavigationBarItem(
                                    selected = currentDest == NearbestDestination.EXPLORE,
                                    onClick = { navigateTo(NearbestDestination.EXPLORE) },
                                    icon = { Icon(Icons.Rounded.Explore, contentDescription = viewModel.tr("nav_explore")) },
                                    label = { Text(viewModel.tr("nav_explore"), maxLines = 1) }
                                )
                                NavigationBarItem(
                                    selected = currentDest == NearbestDestination.COMPARE,
                                    onClick = { navigateTo(NearbestDestination.COMPARE) },
                                    icon = { Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = viewModel.tr("nav_compare")) },
                                    label = { Text(viewModel.tr("nav_compare"), maxLines = 1) }
                                )
                                NavigationBarItem(
                                    selected = currentDest == NearbestDestination.PRICING,
                                    onClick = { navigateTo(NearbestDestination.PRICING) },
                                    icon = { Icon(Icons.Rounded.Payments, contentDescription = viewModel.tr("nav_pricing")) },
                                    label = { Text(viewModel.tr("nav_pricing"), maxLines = 1) }
                                )
                                NavigationBarItem(
                                    selected = currentDest == NearbestDestination.OWNER,
                                    onClick = { navigateTo(NearbestDestination.OWNER) },
                                    icon = { Icon(Icons.Rounded.Store, contentDescription = viewModel.tr("nav_owner")) },
                                    label = { Text(viewModel.tr("nav_owner"), maxLines = 1) }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useNavRail) {
                            NavigationRail(modifier = Modifier.fillMaxHeight()) {
                                NavigationRailItem(
                                    selected = currentDest == NearbestDestination.HOME,
                                    onClick = { navigateTo(NearbestDestination.HOME) },
                                    icon = { Icon(Icons.Rounded.Home, contentDescription = viewModel.tr("nav_home")) },
                                    label = { Text(viewModel.tr("nav_home")) }
                                )
                                NavigationRailItem(
                                    selected = currentDest == NearbestDestination.EXPLORE,
                                    onClick = { navigateTo(NearbestDestination.EXPLORE) },
                                    icon = { Icon(Icons.Rounded.Explore, contentDescription = viewModel.tr("nav_explore")) },
                                    label = { Text(viewModel.tr("nav_explore")) }
                                )
                                NavigationRailItem(
                                    selected = currentDest == NearbestDestination.ADD_PLACE,
                                    onClick = { navigateTo(NearbestDestination.ADD_PLACE) },
                                    icon = { Icon(Icons.Rounded.AddBusiness, contentDescription = viewModel.tr("home_card_add_title")) },
                                    label = { Text(viewModel.tr("home_card_add_title")) }
                                )
                                NavigationRailItem(
                                    selected = currentDest == NearbestDestination.COMPARE,
                                    onClick = { navigateTo(NearbestDestination.COMPARE) },
                                    icon = { Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = viewModel.tr("nav_compare")) },
                                    label = { Text(viewModel.tr("nav_compare")) }
                                )
                                NavigationRailItem(
                                    selected = currentDest == NearbestDestination.PRICING,
                                    onClick = { navigateTo(NearbestDestination.PRICING) },
                                    icon = { Icon(Icons.Rounded.Payments, contentDescription = viewModel.tr("nav_pricing")) },
                                    label = { Text(viewModel.tr("nav_pricing")) }
                                )
                                NavigationRailItem(
                                    selected = currentDest == NearbestDestination.OWNER,
                                    onClick = { navigateTo(NearbestDestination.OWNER) },
                                    icon = { Icon(Icons.Rounded.Store, contentDescription = viewModel.tr("nav_owner")) },
                                    label = { Text(viewModel.tr("nav_owner")) }
                                )
                                if (viewModel.isAdmin) {
                                    NavigationRailItem(
                                        selected = currentDest == NearbestDestination.ADMIN,
                                        onClick = { navigateTo(NearbestDestination.ADMIN) },
                                        icon = { Icon(Icons.Rounded.AdminPanelSettings, contentDescription = viewModel.tr("nav_admin")) },
                                        label = { Text(viewModel.tr("nav_admin")) }
                                    )
                                }
                                NavigationRailItem(
                                    selected = currentDest == NearbestDestination.ASSISTANT,
                                    onClick = { navigateTo(NearbestDestination.ASSISTANT) },
                                    icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = viewModel.tr("nav_assistant")) },
                                    label = { Text(viewModel.tr("nav_assistant")) }
                                )
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            when (currentDest) {
                                NearbestDestination.HOME -> HomeScreen(
                                    tr = { viewModel.tr(it) },
                                    onNavigateExplore = { navigateTo(NearbestDestination.EXPLORE) },
                                    onNavigateAddPlace = { navigateTo(NearbestDestination.ADD_PLACE) }
                                )
                                NearbestDestination.EXPLORE -> ExploreScreen(
                                    placesState = activePlacesState,
                                    filteredPlaces = filteredPlaces,
                                    config = liveConfig,
                                    searchQuery = searchQuery,
                                    selectedCategory = selectedCategory,
                                    sortOrder = sortOrder,
                                    gpsState = gpsState,
                                    activeLocation = activeLocation,
                                    searchLevelIndex = searchLevelIndex,
                                    compareIds = compareIds,
                                    tr = { viewModel.tr(it) },
                                    onSearchQueryChange = { viewModel.setSearchQuery(it) },
                                    onSelectCategory = { viewModel.setSelectedCategory(it) },
                                    onSelectSortOrder = { viewModel.setSortOrder(it) },
                                    onRequestGps = { requestGpsOnUserTap() },
                                    onSetManualLocation = { loc, remember -> viewModel.setManualLocation(loc, remember) },
                                    onClearLocation = { viewModel.clearLocation() },
                                    onSelectSearchLevel = { viewModel.selectSearchLevelIndex(it) },
                                    onOpenPlace = { pid ->
                                        viewModel.selectPlace(pid)
                                        navigateTo(NearbestDestination.PLACE_DETAIL)
                                    },
                                    onToggleCompare = { viewModel.toggleComparePlace(it) },
                                    onNavigateCompare = { navigateTo(NearbestDestination.COMPARE) },
                                    onNavigateAddPlace = { navigateTo(NearbestDestination.ADD_PLACE) }
                                )
                                NearbestDestination.ADD_PLACE -> AddPlaceScreen(
                                    config = liveConfig,
                                    gpsState = gpsState,
                                    activeLocation = activeLocation,
                                    tr = { viewModel.tr(it) },
                                    onRequestGps = { requestGpsOnUserTap() },
                                    onSavePlace = { n, c, d, cc, pc, bp, v, ci, di, g, co, lat, lon, logo, photos, ok, err ->
                                        viewModel.addPlace(n, c, d, cc, pc, bp, v, ci, di, g, co, lat, lon, logo, photos, ok, err)
                                    },
                                    onViewCreatedPlace = { pid ->
                                        viewModel.selectPlace(pid)
                                        navigateTo(NearbestDestination.PLACE_DETAIL)
                                    }
                                )
                                NearbestDestination.PLACE_DETAIL -> {
                                    val selectedPlace = allActivePlaces.firstOrNull { it.id == selectedPlaceId }
                                        ?: (ownerPlacesState as? UiState.Success)?.data?.firstOrNull { it.id == selectedPlaceId }
                                    PlaceDetailScreen(
                                        place = selectedPlace,
                                        reviewsState = selectedPlaceReviewsState,
                                        config = liveConfig,
                                        currentUserId = viewModel.currentUserId,
                                        isSelectedForCompare = selectedPlaceId in compareIds,
                                        tr = { viewModel.tr(it) },
                                        onBack = { currentDest = previousDest },
                                        onToggleCompare = { selectedPlaceId?.let { viewModel.toggleComparePlace(it) } },
                                        onSubmitVerifiedReview = { rating, rec, comment, inv, ok, err ->
                                            val pid = selectedPlace?.id ?: return@PlaceDetailScreen
                                            viewModel.submitVerifiedReview(pid, rating, rec, comment, inv, { ok() }, err)
                                        },
                                        onSubmitPublicOpinion = { rec, comment, ok, err ->
                                            val pid = selectedPlace?.id ?: return@PlaceDetailScreen
                                            viewModel.submitPublicOpinion(pid, rec, comment, ok, err)
                                        },
                                        onPostOwnerReply = { rid, reply ->
                                            val pid = selectedPlace?.id ?: return@PlaceDetailScreen
                                            viewModel.postOwnerReply(pid, rid, reply)
                                        },
                                        onReportReview = { rid, reason ->
                                            val pid = selectedPlace?.id ?: return@PlaceDetailScreen
                                            viewModel.reportReview(pid, rid, reason)
                                        }
                                    )
                                }
                                NearbestDestination.COMPARE -> CompareScreen(
                                    allPlaces = allActivePlaces,
                                    compareIds = compareIds,
                                    config = liveConfig,
                                    tr = { viewModel.tr(it) },
                                    onToggleCompare = { viewModel.toggleComparePlace(it) },
                                    onOpenPlace = { pid ->
                                        viewModel.selectPlace(pid)
                                        navigateTo(NearbestDestination.PLACE_DETAIL)
                                    }
                                )
                                NearbestDestination.PRICING -> PricingScreen(
                                    config = liveConfig,
                                    ownerPlaces = (ownerPlacesState as? UiState.Success)?.data.orEmpty(),
                                    tr = { viewModel.tr(it) },
                                    onSubscribe = { place, tier, size, bCountry, bPhone, provider, ok, err ->
                                        viewModel.subscribeBusiness(place, tier, size, bCountry, bPhone, provider, ok, err)
                                    }
                                )
                                NearbestDestination.OWNER -> OwnerDashboardScreen(
                                    ownerPlacesState = ownerPlacesState,
                                    subscriptionsState = mySubscriptionsState,
                                    selectedPlaceTokens = selectedOwnerTokens,
                                    tr = { viewModel.tr(it) },
                                    onSelectPlaceForTokens = { viewModel.selectPlace(it) },
                                    onOpenPlace = { pid ->
                                        viewModel.selectPlace(pid)
                                        navigateTo(NearbestDestination.PLACE_DETAIL)
                                    },
                                    onGenerateToken = { viewModel.generateOwnerToken(it) },
                                    onCancelSubscription = { sid, pid -> viewModel.cancelSubscription(sid, pid) }
                                )
                                NearbestDestination.ADMIN -> AdminPanelScreen(
                                    isAdmin = viewModel.isAdmin,
                                    config = liveConfig,
                                    placesState = adminPlacesState,
                                    reportsState = adminReportsState,
                                    tr = { viewModel.tr(it) },
                                    onSaveConfig = { viewModel.saveAdminConfig(it) },
                                    onTogglePlaceStatus = { pid, st -> viewModel.adminTogglePlaceStatus(pid, st) },
                                    onTogglePlaceVerified = { pid, v -> viewModel.adminToggleVerifiedBadge(pid, v) },
                                    onResolveReport = { rid, st -> viewModel.adminResolveReport(rid, st) },
                                    onModerateReview = { pid, rid, st -> viewModel.adminModerateReview(pid, rid, st) }
                                )
                                NearbestDestination.ASSISTANT -> AiAssistantScreen(
                                    messages = aiMessages,
                                    streamingText = aiStreamingText,
                                    aiError = aiError,
                                    languageCode = currentLanguage.code,
                                    tr = { viewModel.tr(it) },
                                    onSendMessage = { txt, cb -> viewModel.sendAiMessage(txt, cb) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopChipNav(selected: Boolean, label: String, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1) },
        modifier = Modifier.testTag("top_nav_$label")
    )
}
