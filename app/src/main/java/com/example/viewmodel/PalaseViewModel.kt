package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DEFAULT_CITY_COORDS
import com.example.core.UserCoords
import com.example.core.fetchCurrentLocation
import com.example.data.PalaseAiService
import com.example.data.PalaseRepository
import com.example.model.AiSearchRecommendation
import com.example.model.AssistantMessage
import com.example.model.AvailabilityAlert
import com.example.model.EnquiryMessage
import com.example.model.EnquiryStatus
import com.example.model.ListingStatus
import com.example.model.PropertyEnquiry
import com.example.model.RentalProperty
import com.example.model.RoleMode
import com.example.model.SavedProperty
import com.example.model.SupportedLanguage
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.VoiceChatTurn
import com.example.model.buildShowcaseProperties
import com.example.model.haversineKm
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DiscoveryFilters(
    val query: String = "",
    val radiusKm: Long = 5L,
    val maxRent: Long = 60000L,
    val selectedBhk: Long = 0L, // 0 = Any
    val maxAdvance: Long = 500000L,
    val requiredFacilities: Set<String> = emptySet()
)

data class PropertyWithDistance(
    val property: RentalProperty,
    val distanceKm: Double
)

class PalaseViewModel(
    private val currentUserId: String,
    private val userDisplayName: String,
    private val repository: PalaseRepository,
    private val aiService: PalaseAiService = PalaseAiService()
) : ViewModel() {

    private fun <T> Flow<T>.toUiState(fallbackMessage: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.message ?: fallbackMessage))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile().toUiState("Unable to load user preferences")

    val livePropertiesState: StateFlow<UiState<List<RentalProperty>>> =
        repository.observeAvailableProperties().toUiState("Unable to load nearby properties")

    val ownerPropertiesState: StateFlow<UiState<List<RentalProperty>>> =
        repository.observeOwnerProperties().toUiState("Unable to load your listings")

    val savedPropertiesState: StateFlow<UiState<List<SavedProperty>>> =
        repository.observeSavedProperties().toUiState("Unable to load saved homes")

    val alertsState: StateFlow<UiState<List<AvailabilityAlert>>> =
        repository.observeAlerts().toUiState("Unable to load alerts")

    val enquiriesState: StateFlow<UiState<List<PropertyEnquiry>>> =
        repository.observeEnquiries().toUiState("Unable to load enquiries")

    private val _userCoords = MutableStateFlow(DEFAULT_CITY_COORDS)
    val userCoords: StateFlow<UserCoords> = _userCoords.asStateFlow()

    private val _locationLoading = MutableStateFlow(false)
    val locationLoading: StateFlow<Boolean> = _locationLoading.asStateFlow()

    private val _filters = MutableStateFlow(DiscoveryFilters())
    val filters: StateFlow<DiscoveryFilters> = _filters.asStateFlow()

    private val _aiRecommendation = MutableStateFlow<UiState<AiSearchRecommendation>?>(null)
    val aiRecommendation: StateFlow<UiState<AiSearchRecommendation>?> = _aiRecommendation.asStateFlow()

    private val _sourceLang = MutableStateFlow(SupportedLanguage.ENGLISH)
    val sourceLang: StateFlow<SupportedLanguage> = _sourceLang.asStateFlow()

    private val _targetLang = MutableStateFlow(SupportedLanguage.TAMIL)
    val targetLang: StateFlow<SupportedLanguage> = _targetLang.asStateFlow()

    private val _voiceTurns = MutableStateFlow<List<VoiceChatTurn>>(emptyList())
    val voiceTurns: StateFlow<List<VoiceChatTurn>> = _voiceTurns.asStateFlow()

    private val _translating = MutableStateFlow(false)
    val translating: StateFlow<Boolean> = _translating.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _assistantMessages = MutableStateFlow(
        listOf(
            AssistantMessage(
                id = "welcome",
                fromUser = false,
                text = "Hi! Ask me about monthly rent, advance, parking, 24x7 water, or move-in cost for any PALASE home."
            )
        )
    )
    val assistantMessages: StateFlow<List<AssistantMessage>> = _assistantMessages.asStateFlow()

    private val _assistantHistory = mutableListOf<Content>()
    private val _assistantBusy = MutableStateFlow(false)
    val assistantBusy: StateFlow<Boolean> = _assistantBusy.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _selectedProperty = MutableStateFlow<RentalProperty?>(null)
    val selectedProperty: StateFlow<RentalProperty?> = _selectedProperty.asStateFlow()

    private val _voiceContextProperty = MutableStateFlow<RentalProperty?>(null)
    val voiceContextProperty: StateFlow<RentalProperty?> = _voiceContextProperty.asStateFlow()

    private val _activeEnquiry = MutableStateFlow<PropertyEnquiry?>(null)
    val activeEnquiry: StateFlow<PropertyEnquiry?> = _activeEnquiry.asStateFlow()

    private val _activeEnquiryMessages = MutableStateFlow<List<EnquiryMessage>>(emptyList())
    val activeEnquiryMessages: StateFlow<List<EnquiryMessage>> = _activeEnquiryMessages.asStateFlow()

    private var profileAppliedOnce = false

    init {
        viewModelScope.launch {
            userProfileState.collect { state ->
                if (state is UiState.Success && !profileAppliedOnce) {
                    profileAppliedOnce = true
                    val profile = state.data
                    if (profile != null && profile.memoryConsent) {
                        _sourceLang.value = SupportedLanguage.fromCode(profile.preferredLanguage)
                        _filters.value = _filters.value.copy(
                            radiusKm = profile.preferredRadiusKm,
                            maxRent = profile.maxBudget.coerceAtLeast(15000L),
                            selectedBhk = profile.preferredBhk
                        )
                    }
                }
            }
        }
    }

    val allCatalogProperties: StateFlow<List<PropertyWithDistance>> =
        combine(livePropertiesState, _userCoords) { liveState, coords ->
            val liveList = if (liveState is UiState.Success) liveState.data else emptyList()
            val showcase = buildShowcaseProperties(coords.latitude, coords.longitude)
            val combined = if (liveList.isNotEmpty()) {
                // Show live Firestore listings first, plus showcase preview cards if fewer than 3 live listings
                if (liveList.size < 3) liveList + showcase else liveList
            } else {
                showcase
            }
            combined.map { prop ->
                val dist = haversineKm(coords.latitude, coords.longitude, prop.latitude, prop.longitude)
                PropertyWithDistance(prop, dist)
            }.sortedBy { it.distanceKm }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = buildShowcaseProperties(DEFAULT_CITY_COORDS.latitude, DEFAULT_CITY_COORDS.longitude)
                .map { PropertyWithDistance(it, haversineKm(DEFAULT_CITY_COORDS.latitude, DEFAULT_CITY_COORDS.longitude, it.latitude, it.longitude)) }
                .sortedBy { it.distanceKm }
        )

    val filteredProperties: StateFlow<List<PropertyWithDistance>> =
        combine(allCatalogProperties, _filters, _aiRecommendation) { all, f, aiState ->
            val q = f.query.trim().lowercase()
            val baseFiltered = all.filter { item ->
                val p = item.property
                val matchesRadius = item.distanceKm <= f.radiusKm + 0.05
                val matchesRent = p.monthlyRent <= f.maxRent
                val matchesBhk = f.selectedBhk == 0L || p.bhk == f.selectedBhk
                val matchesAdvance = p.advanceAmount <= f.maxAdvance
                val matchesFacilities = f.requiredFacilities.all { req ->
                    p.facilities.any { it.equals(req, ignoreCase = true) }
                }
                val matchesQuery = q.isEmpty() ||
                    p.title.lowercase().contains(q) ||
                    p.locality.lowercase().contains(q) ||
                    p.city.lowercase().contains(q) ||
                    p.propertyType.lowercase().contains(q) ||
                    "${p.bhk}bhk".contains(q.replace(" ", "")) ||
                    p.facilities.any { it.lowercase().contains(q) }
                matchesRadius && matchesRent && matchesBhk && matchesAdvance && matchesFacilities && matchesQuery
            }

            // Reorder if AI returned ranked IDs
            val rankedIds = (aiState as? UiState.Success)?.data?.recommendedIds.orEmpty()
            if (rankedIds.isNotEmpty()) {
                baseFiltered.sortedBy { item ->
                    val idx = rankedIds.indexOf(item.property.id)
                    if (idx == -1) Int.MAX_VALUE else idx
                }
            } else {
                baseFiltered
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val suggestedExpandedRadiusKm: StateFlow<Long?> =
        combine(allCatalogProperties, filteredProperties, _filters) { all, filtered, f ->
            if (filtered.isNotEmpty() || f.radiusKm >= 10L) return@combine null
            val steps = listOf(1L, 3L, 5L, 10L).filter { it > f.radiusKm }
            steps.firstOrNull { radius ->
                all.any { it.distanceKm <= radius + 0.05 && it.property.monthlyRent <= f.maxRent }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    fun refreshLocation(context: Context) {
        viewModelScope.launch {
            _locationLoading.value = true
            val found = fetchCurrentLocation(context)
            if (found != null) {
                _userCoords.value = found
                _snackbarMessage.value = "Updated to your live GPS location."
            } else {
                _snackbarMessage.value = "Using Anna Nagar, Chennai preview area (GPS unavailable)."
            }
            _locationLoading.value = false
        }
    }

    fun updateFilters(transform: (DiscoveryFilters) -> DiscoveryFilters) {
        _filters.value = transform(_filters.value)
        if (_filters.value.query.isBlank()) {
            _aiRecommendation.value = null
        }
    }

    fun selectRadius(km: Long) {
        _filters.value = _filters.value.copy(radiusKm = km)
        persistPreferencesIfConsented()
    }

    fun selectProperty(property: RentalProperty?) {
        _selectedProperty.value = property
    }

    fun openVoiceForProperty(property: RentalProperty) {
        _voiceContextProperty.value = property
        val ownerLang = property.ownerLanguages.firstOrNull()?.let { SupportedLanguage.fromCode(it) }
        if (ownerLang != null) {
            _targetLang.value = ownerLang
        }
    }

    fun setLanguages(source: SupportedLanguage, target: SupportedLanguage) {
        _sourceLang.value = source
        _targetLang.value = target
        persistPreferencesIfConsented()
    }

    fun swapLanguages() {
        val oldSource = _sourceLang.value
        _sourceLang.value = _targetLang.value
        _targetLang.value = oldSource
    }

    fun runAiSearch(queryText: String) {
        val trimmed = queryText.trim()
        if (trimmed.isEmpty()) return
        _filters.value = _filters.value.copy(query = "")
        viewModelScope.launch {
            _aiRecommendation.value = UiState.Loading
            val catalog = allCatalogProperties.value.map { it.property }
            val result = aiService.recommendProperties(
                userQuery = trimmed,
                properties = catalog,
                radiusKm = _filters.value.radiusKm,
                preferredLanguage = _sourceLang.value
            )
            result.onSuccess { rec ->
                _aiRecommendation.value = UiState.Success(rec)
                if (rec.suggestedMaxBudget != null && rec.suggestedMaxBudget in 1000L..500000L) {
                    _filters.value = _filters.value.copy(maxRent = rec.suggestedMaxBudget)
                }
                if (rec.suggestedBhk != null && rec.suggestedBhk in 1L..5L) {
                    _filters.value = _filters.value.copy(selectedBhk = rec.suggestedBhk)
                }
            }.onFailure { err ->
                _aiRecommendation.value = UiState.Error(
                    err.localizedMessage ?: "AI recommendations failed. Please check connection and retry."
                )
            }
        }
    }

    fun clearAiRecommendation() {
        _aiRecommendation.value = null
        _filters.value = _filters.value.copy(query = "")
    }

    fun translateVoiceMessage(
        text: String,
        onTranslatedSpeak: ((String, SupportedLanguage) -> Unit)? = null
    ) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val from = _sourceLang.value
        val to = _targetLang.value
        val property = _voiceContextProperty.value
        val propCtx = property?.let {
            "${it.title}, ${it.locality}, ${it.bhk}BHK, rent ₹${it.monthlyRent}/mo, advance ₹${it.advanceAmount}"
        }.orEmpty()

        viewModelScope.launch {
            _translating.value = true
            _voiceError.value = null
            val res = aiService.translateMessage(trimmed, from, to, propCtx)
            res.onSuccess { tr ->
                val turn = VoiceChatTurn(
                    id = "turn_${System.currentTimeMillis()}",
                    speakerLabel = "You (${from.displayName} → ${to.displayName})",
                    originalText = trimmed,
                    originalLang = from,
                    translatedText = tr.translatedText,
                    targetLang = to,
                    pronunciationHint = tr.pronunciationHint,
                    outgoing = true
                )
                _voiceTurns.value = _voiceTurns.value + turn
                onTranslatedSpeak?.invoke(tr.translatedText, to)
            }.onFailure { err ->
                _voiceError.value = err.localizedMessage ?: "Translation failed. Please retry."
            }
            _translating.value = false
        }
    }

    fun clearVoiceError() {
        _voiceError.value = null
    }

    fun askRentalAssistant(question: String, contextProperty: RentalProperty? = null) {
        val trimmed = question.trim()
        if (trimmed.isEmpty() || _assistantBusy.value) return
        val userMsg = AssistantMessage(
            id = "u_${System.currentTimeMillis()}",
            fromUser = true,
            text = trimmed
        )
        val botId = "a_${System.currentTimeMillis() + 1}"
        _assistantMessages.value = _assistantMessages.value + userMsg + AssistantMessage(
            id = botId,
            fromUser = false,
            text = "",
            streaming = true
        )

        val propContext = contextProperty?.let { p ->
            """
            Title: ${p.title}
            Locality: ${p.locality}, ${p.city}
            Type: ${p.bhk} BHK ${p.propertyType}, ${p.areaSqFt} sq.ft, ${p.furnishing}
            Monthly Rent: ₹${p.monthlyRent}
            Maintenance: ₹${p.maintenanceMonthly}/month
            Advance Deposit: ₹${p.advanceAmount}
            Other Disclosed Charges: ₹${p.otherCharges}
            Known Initial Move-In Cost: ₹${p.initialMoveInCost}
            Facilities: ${p.facilities.joinToString(", ")}
            Owner Languages: ${p.ownerLanguages.joinToString(", ")}
            Availability Status: ${p.listingStatus}
            Verification: ${p.verifiedStatus}
            Description: ${p.description}
            """.trimIndent()
        } ?: allCatalogProperties.value.take(6).joinToString("\n") { item ->
            val p = item.property
            "${p.title} (${p.locality}, ${String.format("%.1f", item.distanceKm)} km): ${p.bhk}BHK, ₹${p.monthlyRent}/mo, adv ₹${p.advanceAmount}, facilities: ${p.facilities.joinToString(", ")}"
        }

        viewModelScope.launch {
            _assistantBusy.value = true
            var finalReply = ""
            try {
                aiService.streamRentalAssistant(
                    question = trimmed,
                    propertyContext = propContext,
                    preferredLanguage = _sourceLang.value,
                    history = _assistantHistory.toList()
                ).collect { accumulated ->
                    finalReply = accumulated
                    _assistantMessages.value = _assistantMessages.value.map { msg ->
                        if (msg.id == botId) msg.copy(text = accumulated, streaming = true) else msg
                    }
                }
                _assistantMessages.value = _assistantMessages.value.map { msg ->
                    if (msg.id == botId) msg.copy(text = finalReply, streaming = false) else msg
                }
                if (finalReply.isNotBlank()) {
                    _assistantHistory.add(content("user") { text(trimmed) })
                    _assistantHistory.add(content("model") { text(finalReply) })
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PalaseViewModel", "Assistant failed", e)
                _assistantMessages.value = _assistantMessages.value.map { msg ->
                    if (msg.id == botId) {
                        msg.copy(
                            text = e.localizedMessage ?: "AI Assistant couldn't reply right now. Please try again.",
                            streaming = false
                        )
                    } else msg
                }
            } finally {
                _assistantBusy.value = false
            }
        }
    }

    fun toggleSaveProperty(property: RentalProperty, currentlySaved: Boolean) {
        viewModelScope.launch {
            repository.toggleSaveProperty(property, currentlySaved)
                .onSuccess {
                    _snackbarMessage.value = if (currentlySaved) "Removed from saved homes." else "Saved for cost comparison!"
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Couldn't update bookmark."
                }
        }
    }

    fun createAlert(locality: String, maxRent: Long, minBhk: Long, radiusKm: Long) {
        viewModelScope.launch {
            repository.createAlert(locality, maxRent, minBhk, radiusKm)
                .onSuccess { _snackbarMessage.value = "Availability alert created!" }
                .onFailure { err -> _snackbarMessage.value = err.localizedMessage ?: "Failed to create alert." }
        }
    }

    fun deleteAlert(alertId: String) {
        viewModelScope.launch {
            repository.deleteAlert(alertId)
                .onFailure { err -> _snackbarMessage.value = err.localizedMessage ?: "Failed to delete alert." }
        }
    }

    fun updateMemoryConsent(enabled: Boolean) {
        viewModelScope.launch {
            val current = (userProfileState.value as? UiState.Success)?.data
            repository.saveOrUpdateProfile(
                displayName = current?.displayName ?: userDisplayName.ifEmpty { "Member" },
                roleMode = current?.roleMode ?: RoleMode.TENANT.name,
                preferredLanguage = _sourceLang.value.code,
                maxBudget = _filters.value.maxRent,
                preferredBhk = _filters.value.selectedBhk,
                preferredRadiusKm = _filters.value.radiusKm,
                preferredLocality = current?.preferredLocality,
                memoryConsent = enabled
            ).onSuccess {
                _snackbarMessage.value = if (enabled) "Preference memory enabled." else "Preference memory paused."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not update preference settings."
            }
        }
    }

    private fun persistPreferencesIfConsented() {
        val current = (userProfileState.value as? UiState.Success)?.data
        if (current != null && !current.memoryConsent) return
        viewModelScope.launch {
            repository.saveOrUpdateProfile(
                displayName = current?.displayName ?: userDisplayName.ifEmpty { "Member" },
                roleMode = current?.roleMode ?: RoleMode.TENANT.name,
                preferredLanguage = _sourceLang.value.code,
                maxBudget = _filters.value.maxRent,
                preferredBhk = _filters.value.selectedBhk,
                preferredRadiusKm = _filters.value.radiusKm,
                preferredLocality = current?.preferredLocality,
                memoryConsent = current?.memoryConsent ?: true
            )
        }
    }

    fun publishProperty(property: RentalProperty, onDone: () -> Unit) {
        viewModelScope.launch {
            val coords = _userCoords.value
            val withCoords = property.copy(
                ownerId = currentUserId,
                ownerDisplayName = userDisplayName.ifEmpty { "Owner" },
                latitude = if (property.latitude == 0.0) coords.latitude + 0.004 else property.latitude,
                longitude = if (property.longitude == 0.0) coords.longitude + 0.004 else property.longitude
            )
            repository.createProperty(withCoords)
                .onSuccess {
                    _snackbarMessage.value = "Property published live to PALASE!"
                    onDone()
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Could not publish listing."
                }
        }
    }

    fun updateListingStatus(propertyId: String, status: ListingStatus) {
        viewModelScope.launch {
            repository.updatePropertyStatus(propertyId, status)
                .onSuccess { _snackbarMessage.value = "Marked as ${status.label}." }
                .onFailure { err -> _snackbarMessage.value = err.localizedMessage ?: "Failed to update status." }
        }
    }

    fun reconfirmListing(propertyId: String) {
        viewModelScope.launch {
            repository.reconfirmAvailability(propertyId)
                .onSuccess { _snackbarMessage.value = "Availability reconfirmed today!" }
                .onFailure { err -> _snackbarMessage.value = err.localizedMessage ?: "Failed to reconfirm listing." }
        }
    }

    fun deleteListing(propertyId: String) {
        viewModelScope.launch {
            repository.deleteProperty(propertyId)
                .onSuccess { _snackbarMessage.value = "Listing removed." }
                .onFailure { err -> _snackbarMessage.value = err.localizedMessage ?: "Failed to remove listing." }
        }
    }

    fun scheduleVisit(property: RentalProperty, visitDateMillis: Long?, note: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.createEnquiryOrVisit(property, visitDateMillis, note)
                .onSuccess {
                    _snackbarMessage.value = "Visit request sent to ${property.ownerDisplayName}!"
                    onDone()
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Failed to schedule visit."
                }
        }
    }

    fun updateEnquiryStatus(enquiryId: String, status: EnquiryStatus, note: String) {
        viewModelScope.launch {
            repository.updateEnquiryStatus(enquiryId, status, note)
                .onSuccess { _snackbarMessage.value = "Enquiry updated to ${status.label}." }
                .onFailure { err -> _snackbarMessage.value = err.localizedMessage ?: "Failed to update enquiry." }
        }
    }

    fun openEnquiryThread(enquiry: PropertyEnquiry) {
        _activeEnquiry.value = enquiry
        viewModelScope.launch {
            repository.observeMessages(enquiry.id)
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    _snackbarMessage.value = fe?.message ?: "Couldn't load chat history."
                }
                .collect { msgs ->
                    _activeEnquiryMessages.value = msgs
                }
        }
    }

    fun closeEnquiryThread() {
        _activeEnquiry.value = null
        _activeEnquiryMessages.value = emptyList()
    }

    fun sendEnquiryTranslatedMessage(text: String) {
        val enquiry = _activeEnquiry.value ?: return
        val from = _sourceLang.value
        val to = _targetLang.value
        viewModelScope.launch {
            val translation = aiService.translateMessage(text, from, to, enquiry.propertyTitle)
            val translatedText = translation.getOrNull()?.translatedText ?: text
            repository.sendTranslatedMessage(enquiry, text, from.code, translatedText, to.code)
                .onFailure { err -> _snackbarMessage.value = err.localizedMessage ?: "Failed to send message." }
        }
    }

    fun submitListingReport(propertyId: String, reason: String, details: String, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.submitReport(propertyId, reason, details)
                .onSuccess {
                    _snackbarMessage.value = "Report submitted for review. Thank you!"
                    onDone()
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Failed to submit report."
                }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }
}
