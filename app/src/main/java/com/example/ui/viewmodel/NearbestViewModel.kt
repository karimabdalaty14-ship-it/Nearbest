package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.config.NearbestConfig
import com.example.data.ai.NearbestAiRepository
import com.example.data.i18n.TranslationManager
import com.example.data.location.LocationResult
import com.example.data.location.LocationService
import com.example.data.model.AbuseReport
import com.example.data.model.DetectedLocation
import com.example.data.model.LiveAppConfig
import com.example.data.model.Place
import com.example.data.model.Review
import com.example.data.model.ReviewToken
import com.example.data.model.SubscriptionRecord
import com.example.data.payment.CheckoutRequest
import com.example.data.payment.CheckoutValidationResult
import com.example.data.payment.NearbestPaymentGateway
import com.example.data.payment.PaymentGateway
import com.example.data.payment.PaymentProviderType
import com.example.data.repository.NearbestRepository
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class SortOrder {
    BAYESIAN,
    MOST_REVIEWED,
    NEWEST
}

sealed interface GpsUiState {
    data object Idle : GpsUiState
    data object Waiting : GpsUiState
    data object PermissionDenied : GpsUiState
    data object Unavailable : GpsUiState
    data class Ready(val location: DetectedLocation) : GpsUiState
}

data class AiChatMessage(
    val isUser: Boolean,
    val text: String
)

class NearbestViewModel(
    private val repository: NearbestRepository,
    private val locationService: LocationService,
    private val translationManager: TranslationManager,
    private val aiRepository: NearbestAiRepository,
    private val paymentGateway: PaymentGateway,
    val currentUserId: String
) : ViewModel() {

    val isAdmin: Boolean = repository.isCurrentUserAdmin()

    val languages = translationManager.languages
    val currentLanguage = translationManager.currentLanguage

    private val _isDarkTheme = MutableStateFlow(true)
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<String?>(null)
    val selectedCategory: StateFlow<String?> = _selectedCategory.asStateFlow()

    private val _sortOrder = MutableStateFlow(SortOrder.BAYESIAN)
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    private val _gpsState = MutableStateFlow<GpsUiState>(GpsUiState.Idle)
    val gpsState: StateFlow<GpsUiState> = _gpsState.asStateFlow()

    private val _activeLocation = MutableStateFlow<DetectedLocation?>(null)
    val activeLocation: StateFlow<DetectedLocation?> = _activeLocation.asStateFlow()

    // Search level index within NearbestConfig.searchLevelsForCountry(countryCode)
    // Default to last index (WORLD) until user detects GPS or selects a region
    private val _searchLevelIndex = MutableStateFlow(5)
    val searchLevelIndex: StateFlow<Int> = _searchLevelIndex.asStateFlow()

    private val _selectedPlaceId = MutableStateFlow<String?>(null)
    val selectedPlaceId: StateFlow<String?> = _selectedPlaceId.asStateFlow()

    private val _comparePlaceIds = MutableStateFlow<List<String>>(emptyList())
    val comparePlaceIds: StateFlow<List<String>> = _comparePlaceIds.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    // AI Chat State
    private val _aiMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val aiMessages: StateFlow<List<AiChatMessage>> = _aiMessages.asStateFlow()

    private val _aiStreamingText = MutableStateFlow<String?>(null)
    val aiStreamingText: StateFlow<String?> = _aiStreamingText.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    val liveConfig: StateFlow<LiveAppConfig> = repository.observeLiveConfig()
        .map { cfg ->
            translationManager.applyAdminOverrides(cfg.translationOverrides)
            cfg
        }
        .catch { error ->
            unwrapFirestoreOrRethrow(error, "observeLiveConfig")
            emit(LiveAppConfig())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = LiveAppConfig()
        )

    val activePlacesState: StateFlow<UiState<List<Place>>> = repository.observeActivePlaces()
        .map<List<Place>, UiState<List<Place>>> { UiState.Success(it) }
        .catch { error ->
            val msg = unwrapFirestoreOrRethrow(error, "observeActivePlaces")
            emit(UiState.Error(msg))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val ownerPlacesState: StateFlow<UiState<List<Place>>> = repository.observeOwnerPlaces(currentUserId)
        .map<List<Place>, UiState<List<Place>>> { UiState.Success(it) }
        .catch { error ->
            val msg = unwrapFirestoreOrRethrow(error, "observeOwnerPlaces")
            emit(UiState.Error(msg))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val mySubscriptionsState: StateFlow<UiState<List<SubscriptionRecord>>> =
        repository.observeMySubscriptions(currentUserId)
            .map<List<SubscriptionRecord>, UiState<List<SubscriptionRecord>>> { UiState.Success(it) }
            .catch { error ->
                val msg = unwrapFirestoreOrRethrow(error, "observeMySubscriptions")
                emit(UiState.Error(msg))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedPlaceReviewsState: StateFlow<UiState<List<Review>>> = _selectedPlaceId
        .flatMapLatest { pid ->
            if (pid.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observePlaceReviews(pid)
                    .map<List<Review>, UiState<List<Review>>> { UiState.Success(it) }
                    .catch { error ->
                        val msg = unwrapFirestoreOrRethrow(error, "observePlaceReviews")
                        emit(UiState.Error(msg))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedOwnerTokens: StateFlow<List<ReviewToken>> = _selectedPlaceId
        .flatMapLatest { pid ->
            if (pid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeOwnerReviewTokens(pid, currentUserId)
                .catch { error ->
                    unwrapFirestoreOrRethrow(error, "observeOwnerTokens")
                    emit(emptyList())
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val adminPlacesState: StateFlow<UiState<List<Place>>> = if (isAdmin) {
        repository.observeAllPlacesAdmin()
            .map<List<Place>, UiState<List<Place>>> { UiState.Success(it) }
            .catch { error ->
                val msg = unwrapFirestoreOrRethrow(error, "observeAllPlacesAdmin")
                emit(UiState.Error(msg))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )
    } else {
        MutableStateFlow(UiState.Success(emptyList()))
    }

    val adminReportsState: StateFlow<UiState<List<AbuseReport>>> = if (isAdmin) {
        repository.observeAdminReports()
            .map<List<AbuseReport>, UiState<List<AbuseReport>>> { UiState.Success(it) }
            .catch { error ->
                val msg = unwrapFirestoreOrRethrow(error, "observeAdminReports")
                emit(UiState.Error(msg))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )
    } else {
        MutableStateFlow(UiState.Success(emptyList()))
    }

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(translationManager.currentLanguage.value.code)
            // Only restore location if the user previously opted to save it
            val saved = locationService.loadSavedLocation()
            if (saved != null) {
                _activeLocation.value = saved
                _gpsState.value = GpsUiState.Ready(saved)
                _searchLevelIndex.value = 0
            }
        }
    }

    fun tr(key: String): String = translationManager.tr(key)

    fun toggleTheme() {
        _isDarkTheme.value = !_isDarkTheme.value
    }

    fun selectLanguage(code: String) {
        translationManager.setLanguage(code)
        viewModelScope.launch {
            repository.ensureUserProfile(code)
        }
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun setSelectedCategory(cat: String?) {
        _selectedCategory.value = cat
    }

    fun setSortOrder(order: SortOrder) {
        _sortOrder.value = order
    }

    fun selectSearchLevelIndex(index: Int) {
        val loc = _activeLocation.value
        val levels = NearbestConfig.searchLevelsForCountry(loc?.countryCode ?: "EG")
        _searchLevelIndex.value = index.coerceIn(0, levels.lastIndex)
    }

    fun selectPlace(placeId: String) {
        _selectedPlaceId.value = placeId
    }

    fun toggleComparePlace(placeId: String) {
        val current = _comparePlaceIds.value
        _comparePlaceIds.value = when {
            placeId in current -> current.filterNot { it == placeId }
            current.size >= 2 -> listOf(current[1], placeId)
            else -> current + placeId
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    // --- GPS & Manual Location ---

    fun onLocationPermissionDenied() {
        _gpsState.value = GpsUiState.PermissionDenied
    }

    fun detectGpsLocation(onDetected: ((DetectedLocation) -> Unit)? = null) {
        viewModelScope.launch {
            _gpsState.value = GpsUiState.Waiting
            when (val res = locationService.detectAndReverseGeocode(currentLanguage.value.code)) {
                is LocationResult.Success -> {
                    _activeLocation.value = res.location
                    _gpsState.value = GpsUiState.Ready(res.location)
                    // Auto-adjust to nearest available search level
                    val levels = NearbestConfig.searchLevelsForCountry(res.location.countryCode)
                    val nearestIdx = when {
                        res.location.village.isNotBlank() -> 0
                        res.location.city.isNotBlank() -> levels.indexOf(NearbestConfig.SearchLevel.CITY).coerceAtLeast(0)
                        else -> 0
                    }
                    _searchLevelIndex.value = nearestIdx
                    onDetected?.invoke(res.location)
                }
                is LocationResult.Error -> {
                    _gpsState.value = GpsUiState.Unavailable
                }
            }
        }
    }

    fun setManualLocation(location: DetectedLocation, rememberForFuture: Boolean) {
        val updated = location.copy(savedForFutureSessions = rememberForFuture)
        _activeLocation.value = updated
        _gpsState.value = GpsUiState.Ready(updated)
        val levels = NearbestConfig.searchLevelsForCountry(updated.countryCode)
        _searchLevelIndex.value = when {
            updated.city.isNotBlank() -> levels.indexOf(NearbestConfig.SearchLevel.CITY).coerceAtLeast(0)
            updated.district.isNotBlank() -> levels.indexOf(NearbestConfig.SearchLevel.DISTRICT).coerceAtLeast(0)
            updated.governorate.isNotBlank() -> levels.indexOf(NearbestConfig.SearchLevel.GOVERNORATE).coerceAtLeast(0)
            else -> levels.lastIndex
        }
        viewModelScope.launch {
            if (rememberForFuture) {
                locationService.saveLocationForFutureSessions(updated)
            } else {
                locationService.clearSavedLocation()
            }
        }
    }

    fun clearLocation() {
        _activeLocation.value = null
        _gpsState.value = GpsUiState.Idle
        _searchLevelIndex.value = NearbestConfig.searchLevelsForCountry("EG").lastIndex
        viewModelScope.launch { locationService.clearSavedLocation() }
    }

    // --- Filtering & Bayesian Ranking ---

    fun filterAndRankPlaces(places: List<Place>): List<Place> {
        val q = _searchQuery.value.trim().lowercase()
        val cat = _selectedCategory.value
        val loc = _activeLocation.value
        val cfg = liveConfig.value
        val levels = NearbestConfig.searchLevelsForCountry(loc?.countryCode ?: "EG")
        val currentLevel = levels.getOrElse(_searchLevelIndex.value) { NearbestConfig.SearchLevel.WORLD }

        val filtered = places.filter { place ->
            val matchesQuery = q.isEmpty() ||
                place.name.lowercase().contains(q) ||
                place.category.lowercase().contains(q) ||
                place.city.lowercase().contains(q)
            val matchesCategory = cat.isNullOrBlank() || place.category == cat
            val matchesLocation = if (loc == null || currentLevel == NearbestConfig.SearchLevel.WORLD) {
                true
            } else {
                when (currentLevel) {
                    NearbestConfig.SearchLevel.VILLAGE ->
                        loc.village.isBlank() || place.village.equals(loc.village, true) || place.city.equals(loc.city, true)
                    NearbestConfig.SearchLevel.CITY ->
                        loc.city.isBlank() || place.city.equals(loc.city, true)
                    NearbestConfig.SearchLevel.DISTRICT ->
                        loc.district.isBlank() || place.district.equals(loc.district, true)
                    NearbestConfig.SearchLevel.GOVERNORATE,
                    NearbestConfig.SearchLevel.STATE,
                    NearbestConfig.SearchLevel.REGION ->
                        loc.governorate.isBlank() || place.governorate.equals(loc.governorate, true)
                    NearbestConfig.SearchLevel.COUNTRY ->
                        loc.countryCode.isBlank() || place.countryCode.equals(loc.countryCode, true)
                    NearbestConfig.SearchLevel.WORLD -> true
                }
            }
            matchesQuery && matchesCategory && matchesLocation
        }

        val comparator: Comparator<Place> = when (_sortOrder.value) {
            SortOrder.BAYESIAN -> compareByDescending<Place> { it.sponsored }
                .thenByDescending { it.bayesianScore(cfg.bayesianM, cfg.bayesianC) }
                .thenByDescending { it.verifiedCount }
            SortOrder.MOST_REVIEWED -> compareByDescending<Place> { it.sponsored }
                .thenByDescending { it.verifiedCount }
                .thenByDescending { it.bayesianScore(cfg.bayesianM, cfg.bayesianC) }
            SortOrder.NEWEST -> compareByDescending<Place> { it.sponsored }
                .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        return filtered.sortedWith(comparator)
    }

    // --- Place & Review Actions ---

    fun addPlace(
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
    ) {
        viewModelScope.launch {
            val res = repository.createPlace(
                name, category, description, countryCode, phoneCode, businessPhone,
                village, city, district, governorate, country, latitude, longitude, logoUri, photoUris
            )
            res.onSuccess { newId ->
                _selectedPlaceId.value = newId
                onSuccess(newId)
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Failed to create place")
            }
        }
    }

    fun submitVerifiedReview(
        placeId: String,
        rating: Int,
        recommends: Boolean,
        comment: String,
        invoiceOrToken: String,
        onDone: (Boolean) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.submitVerifiedReview(placeId, rating, recommends, comment, invoiceOrToken)
            res.onSuccess { suspicious ->
                _statusBanner.value = if (suspicious) {
                    tr("suspicious_warning")
                } else {
                    tr("verified_badge")
                }
                onDone(suspicious)
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Failed to submit review")
            }
        }
    }

    fun submitPublicOpinion(
        placeId: String,
        recommends: Boolean,
        comment: String,
        onDone: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            repository.submitPublicOpinion(placeId, recommends, comment)
                .onSuccess { onDone() }
                .onFailure { err -> onError(err.localizedMessage ?: "Failed to post opinion") }
        }
    }

    fun postOwnerReply(placeId: String, reviewId: String, reply: String) {
        viewModelScope.launch {
            repository.postOwnerReply(placeId, reviewId, reply)
                .onSuccess { _statusBanner.value = "Reply published" }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun generateOwnerToken(placeId: String) {
        viewModelScope.launch {
            repository.generateReviewToken(placeId)
                .onSuccess { code -> _statusBanner.value = "Token: $code" }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun reportReview(placeId: String, reviewId: String, reason: String) {
        viewModelScope.launch {
            repository.submitAbuseReport(placeId, reviewId, reason)
                .onSuccess { _statusBanner.value = "Report submitted for admin review" }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    // --- Subscriptions ---

    fun subscribeBusiness(
        place: Place,
        planTier: NearbestConfig.PlanTier,
        businessSize: NearbestConfig.BusinessSize,
        billingCountryCode: String,
        billingPhone: String,
        provider: PaymentProviderType,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val pricing = liveConfig.value.countryPricing.firstOrNull {
            it.countryCode.equals(place.countryCode, ignoreCase = true)
        } ?: NearbestConfig.DEFAULT_COUNTRY_PRICING.first()

        val firstMonthFree = liveConfig.value.firstMonthFree
        val check = paymentGateway.validateAndPrepareCheckout(
            CheckoutRequest(
                placeId = place.id,
                placeCountryCode = place.countryCode,
                placePhoneCode = place.phoneCode,
                billingCountryCode = billingCountryCode,
                billingPhone = billingPhone,
                businessSize = businessSize,
                planTier = planTier,
                pricing = pricing,
                firstMonthFree = firstMonthFree,
                provider = provider
            )
        )

        when (check) {
            is CheckoutValidationResult.AntiFraudRejected -> {
                onError(if (currentLanguage.value.isRtl) check.reasonAr else check.reasonEn)
            }
            is CheckoutValidationResult.Valid -> {
                viewModelScope.launch {
                    repository.createSubscription(
                        placeId = place.id,
                        planTier = planTier,
                        businessSize = businessSize,
                        countryCode = pricing.countryCode,
                        currency = pricing.currency,
                        amountLocal = check.finalAmountLocal.toDouble(),
                        billingPhone = billingPhone,
                        paymentProvider = provider.id,
                        firstMonthFreeApplied = firstMonthFree && !planTier.isAnnual
                    ).onSuccess {
                        onSuccess(check.invoicePreviewCode)
                    }.onFailure { err ->
                        onError(err.localizedMessage ?: "Subscription failed")
                    }
                }
            }
        }
    }

    fun cancelSubscription(subId: String, placeId: String) {
        viewModelScope.launch {
            repository.cancelSubscription(subId, placeId)
                .onSuccess { _statusBanner.value = "Subscription cancelled" }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    // --- Admin Actions ---

    fun saveAdminConfig(config: LiveAppConfig) {
        viewModelScope.launch {
            repository.saveAdminConfig(config)
                .onSuccess { _statusBanner.value = "Settings saved & published" }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun adminTogglePlaceStatus(placeId: String, status: String) {
        viewModelScope.launch {
            repository.adminTogglePlaceStatus(placeId, status)
        }
    }

    fun adminToggleVerifiedBadge(placeId: String, verified: Boolean) {
        viewModelScope.launch {
            repository.adminTogglePlaceVerifiedBadge(placeId, verified)
        }
    }

    fun adminModerateReview(placeId: String, reviewId: String, status: String) {
        viewModelScope.launch {
            repository.adminModerateReview(placeId, reviewId, status)
        }
    }

    fun adminResolveReport(reportId: String, status: String) {
        viewModelScope.launch {
            repository.resolveReport(reportId, status)
        }
    }

    // --- AI Assistant (Gemini 3.8 Flash) ---

    fun sendAiMessage(userText: String, onCompletedReply: ((String) -> Unit)? = null) {
        val trimmed = userText.trim()
        if (trimmed.isBlank()) return

        val priorHistory = _aiMessages.value.map { msg ->
            (if (msg.isUser) "user" else "model") to msg.text
        }
        _aiMessages.value = _aiMessages.value + AiChatMessage(isUser = true, text = trimmed)
        _aiError.value = null
        _aiStreamingText.value = ""

        val placesSummary = (activePlacesState.value as? UiState.Success)?.data
            ?.take(12)
            ?.joinToString("\n") { p ->
                val avg = p.averageOutOf10?.let { "%.1f/10".format(it) } ?: "No reviews yet"
                "- ${p.name} (${p.category}) in ${p.displayLocationLine()}: $avg, ${p.verifiedCount} verified reviews"
            }.orEmpty()

        viewModelScope.launch {
            val sb = StringBuilder()
            try {
                aiRepository.streamAssistantReply(priorHistory, trimmed, placesSummary).collect { chunk ->
                    sb.append(chunk)
                    _aiStreamingText.value = sb.toString()
                }
                val finalReply = sb.toString().ifBlank { "No response received." }
                _aiMessages.value = _aiMessages.value + AiChatMessage(isUser = false, text = finalReply)
                _aiStreamingText.value = null
                onCompletedReply?.invoke(finalReply)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out", e)
                _aiStreamingText.value = null
                _aiError.value = "Request timed out after 60 seconds."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                _aiStreamingText.value = null
                _aiError.value = e.localizedMessage ?: "AI Assistant error"
            }
        }
    }

    private fun unwrapFirestoreOrRethrow(error: Throwable, opName: String): String {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, "Error in $opName", root)
        return root.message ?: "Operation failed"
    }

    companion object {
        private const val TAG = "NearbestVM"

        fun create(context: Context, userId: String): NearbestViewModel {
            return NearbestViewModel(
                repository = NearbestRepository(context),
                locationService = LocationService(context.applicationContext),
                translationManager = TranslationManager(context.applicationContext),
                aiRepository = NearbestAiRepository(),
                paymentGateway = NearbestPaymentGateway(),
                currentUserId = userId
            )
        }
    }
}
