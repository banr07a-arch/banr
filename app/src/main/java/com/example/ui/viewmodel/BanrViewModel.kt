package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.content.PatientContent
import com.example.data.local.BanrPreferences
import com.example.data.model.Appointment
import com.example.data.model.AuthUser
import com.example.data.model.BanrFormat
import com.example.data.model.BanrTime
import com.example.data.model.Doctor
import com.example.data.model.ExpertAnswer
import com.example.data.model.Facility
import com.example.data.model.FaqItem
import com.example.data.model.LocationSuggestion
import com.example.data.model.OpdSession
import com.example.data.model.PatientProfile
import com.example.data.model.PolicySection
import com.example.data.model.PromotionSlide
import com.example.data.model.ProviderOnboardingRequest
import com.example.data.model.ProviderQueueState
import com.example.data.model.ProviderSessionAppointment
import com.example.data.model.SupportTicket
import com.example.data.repository.BanrRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

data class BanrUiState(
    val isLive: Boolean = false,
    val isInitializing: Boolean = true,
    val locationName: String = "",
    val detectedLat: Double? = null,
    val detectedLon: Double? = null,
    val facilities: List<Facility> = emptyList(),
    val catalogError: String? = null,
    val searchQuery: String = "",
    val selectedCategory: String = "",
    val selectedFacilityId: String? = null,
    val facilityTodaySessions: List<OpdSession>? = null,
    val facilityStatusError: Boolean = false,
    val selectedDoctorIndex: Int = 0,
    val selectedDate: String = BanrTime.dayKey(0),
    val availableSessions: List<OpdSession> = emptyList(),
    val selectedSessionIndex: Int? = null,
    val scheduleLoading: Boolean = false,
    val scheduleError: String? = null,
    val currentUser: AuthUser? = null,
    val profile: PatientProfile? = null,
    val appointments: List<Appointment> = emptyList(),
    val activeBookingId: String? = null,
    val walkInFacilityId: String? = null,
    val authReturnDestination: String = "details",
    val historyTab: String = "upcoming",
    val formError: String? = null,
    val formStatus: String? = null,
    val queueError: String? = null,
    val accountError: String? = null,
    val busy: Boolean = false,
    val locationStatus: String? = null,
    val locationResults: List<LocationSuggestion> = emptyList(),
    val locationLoading: Boolean = false,
    val homeBanners: List<PromotionSlide> = PatientContent.PROMOTIONS,
    val bannerImages: Map<String, ByteArray> = emptyMap(),
    val supportEmail: String = PatientContent.SUPPORT_EMAIL,
    val refundTerms: List<String> = PatientContent.REFUND_TERMS,
    val helpFaqs: List<FaqItem> = PatientContent.HELP_FAQS,
    val privacySections: List<PolicySection> = PatientContent.PRIVACY_SECTIONS,
    val expertAnswers: List<ExpertAnswer> = PatientContent.EXPERT_ANSWERS,
    val supportTickets: List<SupportTicket> = emptyList(),
    val supportSubmitting: Boolean = false,
    val supportStatusMessage: String? = null,
    val supportErrorMessage: String? = null
) {
    val isSignedIn: Boolean
        get() = currentUser != null

    val selectedFacility: Facility?
        get() = facilities.find { it.id == selectedFacilityId }

    val selectedDoctor: Doctor?
        get() = selectedFacility?.doctors?.getOrNull(selectedDoctorIndex)

    val activeBooking: Appointment?
        get() = appointments.find { it.id == activeBookingId }

    fun filteredFacilities(): List<Facility> {
        val q = searchQuery.trim().lowercase()
        val loc = locationName.trim()
        val matched = facilities.filter { f ->
            val haystack = buildString {
                append(f.name).append(' ')
                append(f.area).append(' ')
                append(f.type).append(' ')
                f.doctors.forEach { d ->
                    append(d.name).append(' ').append(d.specialty).append(' ')
                }
            }.lowercase()
            val matchesCat = selectedCategory.isBlank() || haystack.contains(selectedCategory.lowercase())
            val matchesQuery = q.isBlank() || haystack.contains(q)
            val matchesLocation = if (loc.isBlank()) {
                true
            } else if (f.area.contains(loc, ignoreCase = true) || f.address.contains(loc, ignoreCase = true)) {
                true
            } else if (loc.contains(",")) {
                loc.split(",")
                    .map { it.trim() }
                    .filter { it.length >= 2 }
                    .any { part -> f.area.contains(part, ignoreCase = true) || f.address.contains(part, ignoreCase = true) }
            } else {
                false
            }
            matchesCat && matchesQuery && matchesLocation
        }
        val uLat = detectedLat
        val uLon = detectedLon
        if (uLat == null || uLon == null) return matched

        return matched
            .map { facility ->
                val fLat = facility.latitude
                val fLon = facility.longitude
                val meters = if (fLat != null && fLon != null) {
                    haversineMeters(uLat, uLon, fLat, fLon)
                } else {
                    null
                }
                val formatted = meters?.let { formatDistanceLabel(it) } ?: facility.distance
                Pair(facility.copy(distance = formatted), meters ?: Double.MAX_VALUE)
            }
            .sortedBy { it.second }
            .map { it.first }
    }

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
            kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
            kotlin.math.sin(dLon / 2) * kotlin.math.sin(dLon / 2)
        val c = 2 * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
        return r * c
    }

    private fun formatDistanceLabel(meters: Double): String {
        return if (meters < 1000.0) {
            "${meters.toInt().coerceAtLeast(50)} m away"
        } else {
            val km = meters / 1000.0
            if (km < 10.0) String.format(java.util.Locale.US, "%.1f km away", km)
            else "${km.toInt()} km away"
        }
    }

    fun sessionOptions(): List<OpdSession> {
        return availableSessions.filter { BanrTime.dateKeyFromIso(it.startsAt) == selectedDate }
    }
}

data class ProviderUiState(
    val isLive: Boolean = false,
    val isSignedIn: Boolean = false,
    val facilities: List<Facility> = emptyList(),
    val doctors: List<Doctor> = emptyList(),
    val sessions: List<OpdSession> = emptyList(),
    val selectedFacilityId: String = "",
    val selectedDoctorId: String = "",
    val selectedSessionId: String = "",
    val activeTab: String = "opd",
    val queueState: ProviderQueueState? = null,
    val sessionAppointments: List<ProviderSessionAppointment> = emptyList(),
    val onboardingRequests: List<ProviderOnboardingRequest> = emptyList(),
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val busy: Boolean = false
)

class BanrViewModel(
    application: Application,
    private val repository: BanrRepository
) : AndroidViewModel(application) {

    constructor(application: Application) : this(
        application = application,
        repository = BanrRepository(BanrPreferences(application.applicationContext))
    )

    private val _uiState = MutableStateFlow(BanrUiState(isLive = repository.isLive))
    val uiState: StateFlow<BanrUiState> = _uiState.asStateFlow()

    private val _providerState = MutableStateFlow(ProviderUiState(isLive = repository.isLive))
    val providerState: StateFlow<ProviderUiState> = _providerState.asStateFlow()

    private var activeLocationJob: Job? = null

    init {
        initialize()
    }

    private fun initialize() {
        viewModelScope.launch {
            val savedLocation = repository.loadLocation()
            _uiState.update { it.copy(locationName = savedLocation) }
            loadRemoteContentInternal()
            loadCatalogInternal()
            restoreAccountInternal()
            _uiState.update { it.copy(isInitializing = false) }
        }
    }

    private suspend fun loadRemoteContentInternal() {
        val rawBanners = repository.getHomeBanners()
        val resolvedBanners = PatientContent.resolveBanners(rawBanners)
        val remoteContent = repository.getAppContent()

        val imageMap = linkedMapOf<String, ByteArray>()
        resolvedBanners.forEach { slide ->
            val url = slide.imageUrl
            if (!url.isNullOrBlank()) {
                val bytes = repository.loadBannerImageBytes(url)
                if (bytes != null) {
                    imageMap[url] = bytes
                }
            }
        }

        _uiState.update {
            it.copy(
                homeBanners = resolvedBanners,
                bannerImages = if (imageMap.isEmpty()) emptyMap() else imageMap,
                supportEmail = PatientContent.resolveSupportEmail(remoteContent),
                refundTerms = PatientContent.resolveRefundTerms(remoteContent),
                helpFaqs = PatientContent.resolveHelpFaqs(remoteContent),
                privacySections = PatientContent.resolvePrivacySections(remoteContent),
                expertAnswers = PatientContent.resolveExpertAnswers(remoteContent)
            )
        }
    }

    private suspend fun loadCatalogInternal() {
        try {
            val list = repository.getFacilities()
            _uiState.update { it.copy(facilities = list, catalogError = null) }
        } catch (_: Exception) {
            _uiState.update {
                it.copy(
                    facilities = emptyList(),
                    catalogError = "Could not load clinics and hospitals. Please try again."
                )
            }
        }
    }

    private suspend fun restoreAccountInternal() {
        try {
            val user = repository.restorePatientSession()
            if (user != null) {
                val profile = repository.getProfile()
                val appts = repository.getAppointments()
                val tickets = repository.getSupportRequests()
                _uiState.update {
                    it.copy(
                        currentUser = user,
                        profile = profile,
                        appointments = appts,
                        supportTickets = tickets,
                        accountError = null
                    )
                }
            }
        } catch (_: Exception) {
            _uiState.update {
                it.copy(accountError = "Could not load your account. Sign in again if needed.")
            }
        }
    }

    fun retryCatalog() {
        viewModelScope.launch {
            loadRemoteContentInternal()
            loadCatalogInternal()
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectCategory(category: String) {
        _uiState.update { it.copy(selectedCategory = category, searchQuery = "") }
    }

    fun clearFilters() {
        _uiState.update { it.copy(selectedCategory = "", searchQuery = "") }
    }

    fun openFacility(facilityId: String) {
        _uiState.update {
            it.copy(
                selectedFacilityId = facilityId,
                facilityTodaySessions = null,
                facilityStatusError = false
            )
        }
        refreshFacilitySessions(facilityId)
    }

    fun refreshFacilitySessions(facilityId: String) {
        val facility = _uiState.value.facilities.find { it.id == facilityId } ?: return
        viewModelScope.launch {
            try {
                val rows = repository.getFacilitySessionsToday(
                    facility.doctors.map { it.id },
                    BanrTime.dayKey(0)
                )
                if (_uiState.value.selectedFacilityId == facilityId) {
                    _uiState.update {
                        it.copy(facilityTodaySessions = rows, facilityStatusError = false)
                    }
                }
            } catch (_: Exception) {
                if (_uiState.value.selectedFacilityId == facilityId) {
                    _uiState.update { it.copy(facilityStatusError = true) }
                }
            }
        }
    }

    fun startBookingSchedule(facilityId: String, doctorIndex: Int) {
        _uiState.update {
            it.copy(
                selectedFacilityId = facilityId,
                selectedDoctorIndex = doctorIndex,
                selectedDate = BanrTime.dayKey(0),
                selectedSessionIndex = null,
                availableSessions = emptyList(),
                scheduleLoading = true,
                scheduleError = null
            )
        }
        loadScheduleSessions()
    }

    fun loadScheduleSessions() {
        val doc = _uiState.value.selectedDoctor ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(scheduleLoading = true, scheduleError = null) }
            try {
                val sessions = repository.getSessionsForDoctor(doc.id)
                val firstAvailable = sessions.firstOrNull {
                    BanrFormat.isSessionAvailable(it, true)
                } ?: sessions.firstOrNull()
                val nextDate = if (firstAvailable != null) {
                    BanrTime.dateKeyFromIso(firstAvailable.startsAt)
                } else {
                    _uiState.value.selectedDate
                }
                _uiState.update {
                    it.copy(
                        availableSessions = sessions,
                        selectedDate = nextDate,
                        scheduleLoading = false,
                        scheduleError = null
                    )
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        scheduleLoading = false,
                        scheduleError = "Could not load OPD sessions."
                    )
                }
            }
        }
    }

    fun selectScheduleDate(dateKey: String) {
        _uiState.update { it.copy(selectedDate = dateKey, selectedSessionIndex = null) }
    }

    fun selectScheduleSession(index: Int) {
        _uiState.update { it.copy(selectedSessionIndex = index) }
    }

    fun prepareLogin(returnDestination: String) {
        _uiState.update {
            it.copy(
                authReturnDestination = returnDestination,
                formError = null,
                formStatus = null
            )
        }
    }

    fun clearAuthMessages() {
        _uiState.update { it.copy(formError = null, formStatus = null) }
    }

    fun submitLiveEmailAuth(
        email: String,
        password: String,
        isSignUp: Boolean,
        onNavigate: (String) -> Unit
    ) {
        val trimmedEmail = email.trim()
        if (trimmedEmail.isBlank() || !trimmedEmail.contains("@")) {
            _uiState.update { it.copy(formError = "Enter a valid email address.") }
            return
        }
        if (isSignUp && password.length < 8) {
            _uiState.update { it.copy(formError = "Use at least 8 characters for your password.") }
            return
        }
        if (password.isBlank()) {
            _uiState.update { it.copy(formError = "Enter your password.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, formError = null, formStatus = null) }
            try {
                val session = if (isSignUp) {
                    repository.signUpLive(trimmedEmail, password)
                } else {
                    repository.signInLive(trimmedEmail, password)
                }
                if (session == null) {
                    _uiState.update {
                        it.copy(
                            busy = false,
                            formStatus = "Check your email to confirm your account, then return here to sign in."
                        )
                    }
                    return@launch
                }
                val profile = repository.getProfile()
                val appts = repository.getAppointments()
                val tickets = repository.getSupportRequests()
                val dest = _uiState.value.authReturnDestination
                _uiState.update {
                    it.copy(
                        currentUser = session.user,
                        profile = profile,
                        appointments = appts,
                        supportTickets = tickets,
                        busy = false,
                        formError = null,
                        accountError = null
                    )
                }
                onNavigate(dest)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        busy = false,
                        formError = e.message ?: "Authentication failed. Please try again."
                    )
                }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, formError = null) }
            try {
                repository.signOutPatient()
                _uiState.update {
                    it.copy(
                        currentUser = null,
                        profile = null,
                        appointments = emptyList(),
                        supportTickets = emptyList(),
                        supportStatusMessage = null,
                        supportErrorMessage = null,
                        activeBookingId = null,
                        busy = false,
                        accountError = null,
                        queueError = null
                    )
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(busy = false, formError = "Sign out failed. Try again.") }
            }
        }
    }

    fun submitSupportRequest(category: String, subject: String, message: String) {
        val cleanSubject = subject.trim()
        val cleanMessage = message.trim()
        if (cleanSubject.length < 2 || cleanMessage.length < 4) {
            _uiState.update {
                it.copy(
                    supportErrorMessage = "Enter a subject and details (at least 4 characters).",
                    supportStatusMessage = null
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(supportSubmitting = true, supportErrorMessage = null, supportStatusMessage = null)
            }
            try {
                repository.submitSupportRequest(category, cleanSubject, cleanMessage)
                val refreshed = repository.getSupportRequests()
                _uiState.update {
                    it.copy(
                        supportSubmitting = false,
                        supportTickets = refreshed,
                        supportStatusMessage = "Support request submitted."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        supportSubmitting = false,
                        supportErrorMessage = e.message ?: "Could not submit support request."
                    )
                }
            }
        }
    }

    fun cancelAppointment(appointmentId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, accountError = null) }
            try {
                repository.cancelPatientAppointment(appointmentId)
                val rows = repository.getAppointments()
                _uiState.update {
                    it.copy(
                        appointments = rows,
                        busy = false,
                        accountError = null
                    )
                }
                val pState = _providerState.value
                if (pState.isSignedIn && pState.selectedSessionId.isNotBlank()) {
                    val queue = repository.getProviderQueue(pState.selectedSessionId)
                    val list = repository.getProviderSessionAppointments(pState.selectedSessionId)
                    _providerState.update { it.copy(queueState = queue, sessionAppointments = list) }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        busy = false,
                        accountError = e.message ?: "Could not cancel appointment."
                    )
                }
            }
        }
    }

    fun saveProfile(name: String, ageText: String, sex: String) {
        val trimmedName = name.trim()
        val age = ageText.toIntOrNull()
        if (trimmedName.isBlank()) {
            _uiState.update { it.copy(formError = "Enter your name.") }
            return
        }
        if (age == null || age !in 0..120) {
            _uiState.update { it.copy(formError = "Enter a valid age between 0 and 120.") }
            return
        }
        if (sex.isBlank()) {
            _uiState.update { it.copy(formError = "Select sex.") }
            return
        }
        val state = _uiState.value
        val userId = state.currentUser?.id ?: return
        val newProfile = PatientProfile(name = trimmedName, age = age, sex = sex)
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, formError = null, formStatus = null) }
            try {
                repository.saveProfile(userId, newProfile)
                _uiState.update {
                    it.copy(
                        profile = newProfile,
                        busy = false,
                        formStatus = "Profile saved."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(busy = false, formError = e.message ?: "Could not save profile.")
                }
            }
        }
    }

    fun confirmBooking(
        name: String,
        ageText: String,
        sex: String,
        onBooked: (String) -> Unit
    ) {
        val trimmedName = name.trim()
        val age = ageText.toIntOrNull()
        if (trimmedName.isBlank()) {
            _uiState.update { it.copy(formError = "Enter your name.") }
            return
        }
        if (age == null || age !in 0..120) {
            _uiState.update { it.copy(formError = "Enter a valid age between 0 and 120.") }
            return
        }
        if (sex.isBlank()) {
            _uiState.update { it.copy(formError = "Select sex.") }
            return
        }

        val state = _uiState.value
        val sessionIdx = state.selectedSessionIndex ?: return
        val session = state.sessionOptions().getOrNull(sessionIdx)
        if (!BanrFormat.isSessionAvailable(session, true) || session == null) {
            _uiState.update {
                it.copy(formError = "That OPD session is no longer available. Go back and choose another session.")
            }
            return
        }

        val newProfile = PatientProfile(name = trimmedName, age = age, sex = sex)
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, formError = null) }
            try {
                val bookingId = repository.bookLiveSession(session.id, newProfile)
                try {
                    val appts = repository.getAppointments()
                    _uiState.update {
                        it.copy(
                            profile = newProfile,
                            appointments = appts,
                            activeBookingId = bookingId,
                            busy = false,
                            accountError = null
                        )
                    }
                    if (appts.any { a -> a.id == bookingId }) {
                        onBooked("confirm")
                    } else {
                        onBooked("appointments")
                    }
                } catch (_: Exception) {
                    _uiState.update {
                        it.copy(
                            profile = newProfile,
                            busy = false,
                            accountError = "Your booking was saved. Reopen Appointments to load your token."
                        )
                    }
                    onBooked("appointments")
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        busy = false,
                        formError = e.message ?: "Could not complete this request. Please try again."
                    )
                }
            }
        }
    }

    fun selectActiveBooking(bookingId: String) {
        _uiState.update { it.copy(activeBookingId = bookingId) }
    }

    fun setHistoryTab(tab: String) {
        _uiState.update { it.copy(historyTab = tab) }
    }

    fun refreshAppointments() {
        val state = _uiState.value
        if (!state.isLive || state.currentUser == null || state.busy) return
        viewModelScope.launch {
            try {
                val rows = repository.getAppointments()
                val tickets = repository.getSupportRequests()
                val profile = repository.getProfile() ?: state.profile
                _uiState.update {
                    it.copy(
                        appointments = rows,
                        supportTickets = tickets,
                        profile = profile,
                        queueError = null,
                        accountError = null
                    )
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(queueError = "Could not refresh the queue. Showing the last update.")
                }
            }
        }
    }

    fun openWalkIn(facilityId: String) {
        _uiState.update { it.copy(walkInFacilityId = facilityId) }
    }

    // Location search & reverse geocode
    fun resetLocationLookup() {
        activeLocationJob?.cancel()
        activeLocationJob = null
        _uiState.update {
            it.copy(locationStatus = null, locationResults = emptyList(), locationLoading = false)
        }
    }

    fun searchLocations(query: String) {
        val trimmed = query.trim()
        activeLocationJob?.cancel()
        if (trimmed.length < 2) {
            _uiState.update {
                it.copy(locationLoading = false, locationStatus = "Enter at least two characters.", locationResults = emptyList())
            }
            return
        }
        activeLocationJob = viewModelScope.launch {
            _uiState.update {
                it.copy(locationLoading = true, locationStatus = "Searching locations…", locationResults = emptyList())
            }
            try {
                val matches = repository.searchLocations(trimmed)
                _uiState.update {
                    it.copy(
                        locationLoading = false,
                        locationResults = matches,
                        locationStatus = if (matches.isEmpty()) "No Indian localities found." else "Choose a location."
                    )
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(locationLoading = false, locationStatus = "Location search failed. Try again.")
                }
            }
        }
    }

    fun startLocationDetection() {
        activeLocationJob?.cancel()
        _uiState.update {
            it.copy(locationLoading = true, locationStatus = "Getting GPS location…", locationResults = emptyList())
        }
    }

    fun reverseGeocodeCoordinates(lat: Double, lon: Double, onSelected: () -> Unit) {
        activeLocationJob?.cancel()
        activeLocationJob = viewModelScope.launch {
            _uiState.update {
                it.copy(locationLoading = true, locationStatus = "Detecting your locality…", locationResults = emptyList())
            }
            try {
                val name = repository.reverseGeocode(lat, lon).trim()
                if (name.isBlank()) {
                    throw IllegalStateException("Could not identify your locality in India. Search for a locality or PIN instead.")
                }
                repository.saveLocation(name)
                _uiState.update {
                    it.copy(
                        locationName = name,
                        detectedLat = lat,
                        detectedLon = lon,
                        locationLoading = false,
                        locationStatus = null
                    )
                }
                onSelected()
            } catch (e: Exception) {
                // Keep prior user-selected location intact when location is uncertain
                _uiState.update {
                    it.copy(
                        locationLoading = false,
                        locationStatus = e.message ?: "Could not identify your locality in India. Search for a locality or PIN instead."
                    )
                }
            }
        }
    }

    fun setLocationStatusMessage(message: String) {
        activeLocationJob?.cancel()
        // Keep prior user-selected location intact on permission denial or uncertain fix
        _uiState.update { it.copy(locationLoading = false, locationStatus = message) }
    }

    fun selectLocation(name: String, onSelected: () -> Unit) {
        val clean = name.trim()
        if (clean.isBlank()) return
        activeLocationJob?.cancel()
        activeLocationJob = viewModelScope.launch {
            repository.saveLocation(clean)
            _uiState.update {
                it.copy(
                    locationName = clean,
                    detectedLat = null,
                    detectedLon = null,
                    locationLoading = false,
                    locationResults = emptyList(),
                    locationStatus = null
                )
            }
            onSelected()
        }
    }

    fun clearLocation(onCleared: () -> Unit) {
        activeLocationJob?.cancel()
        activeLocationJob = viewModelScope.launch {
            repository.saveLocation("")
            _uiState.update {
                it.copy(
                    locationName = "",
                    detectedLat = null,
                    detectedLon = null,
                    locationLoading = false,
                    locationResults = emptyList(),
                    locationStatus = null
                )
            }
            onCleared()
        }
    }

    // ================= PROVIDER PORTAL =================

    fun initProviderPortal() {
        viewModelScope.launch {
            _providerState.update { it.copy(busy = true, errorMessage = null, statusMessage = null) }
            try {
                val signedIn = repository.restoreProviderSession()
                if (signedIn) {
                    loadProviderAccountInternal()
                } else {
                    _providerState.update { it.copy(isSignedIn = false, busy = false) }
                }
            } catch (e: Exception) {
                _providerState.update {
                    it.copy(isSignedIn = false, busy = false, errorMessage = e.message)
                }
            }
        }
    }

    fun signInProvider(email: String, password: String) {
        val trimmed = email.trim()
        if (trimmed.isBlank() || password.isBlank()) {
            _providerState.update { it.copy(errorMessage = "Enter staff email and password.") }
            return
        }
        viewModelScope.launch {
            _providerState.update { it.copy(busy = true, errorMessage = null, statusMessage = null) }
            try {
                repository.signInProvider(trimmed, password)
                loadProviderAccountInternal()
            } catch (e: Exception) {
                _providerState.update {
                    it.copy(busy = false, errorMessage = e.message ?: "Staff sign-in failed.")
                }
            }
        }
    }

    fun signOutProvider() {
        viewModelScope.launch {
            _providerState.update { it.copy(busy = true, errorMessage = null) }
            try {
                repository.signOutProvider()
                _providerState.update {
                    ProviderUiState(isLive = repository.isLive, isSignedIn = false)
                }
            } catch (e: Exception) {
                _providerState.update { it.copy(busy = false, errorMessage = e.message) }
            }
        }
    }

    private suspend fun loadProviderAccountInternal() {
        val onboarding = repository.getProviderOnboardingRequests()
        val facs = repository.getProviderFacilities()
        if (facs.isEmpty()) {
            _providerState.update {
                it.copy(
                    isSignedIn = true,
                    facilities = emptyList(),
                    doctors = emptyList(),
                    sessions = emptyList(),
                    sessionAppointments = emptyList(),
                    onboardingRequests = onboarding,
                    busy = false
                )
            }
            return
        }
        val currentFacId = _providerState.value.selectedFacilityId
        val facId = if (facs.any { it.id == currentFacId }) currentFacId else facs.first().id
        val docs = repository.getProviderDoctors(facId)
        val currentDocId = _providerState.value.selectedDoctorId
        val docId = if (docs.any { it.id == currentDocId }) currentDocId else docs.firstOrNull()?.id.orEmpty()
        val sessions = if (docId.isNotBlank()) repository.getProviderSessions(docId) else emptyList()
        val sessId = pickDefaultProviderSession(sessions, _providerState.value.selectedSessionId)
        val queue = if (sessId.isNotBlank()) repository.getProviderQueue(sessId) else null
        val sessionAppts = if (sessId.isNotBlank()) repository.getProviderSessionAppointments(sessId) else emptyList()

        _providerState.update {
            it.copy(
                isSignedIn = true,
                facilities = facs,
                doctors = docs,
                sessions = sessions,
                selectedFacilityId = facId,
                selectedDoctorId = docId,
                selectedSessionId = sessId,
                queueState = queue,
                sessionAppointments = sessionAppts,
                onboardingRequests = onboarding,
                busy = false
            )
        }
    }

    fun submitProviderOnboarding(
        facilityName: String,
        facilityType: String,
        area: String,
        address: String,
        hours: String,
        contact: String,
        doctorName: String,
        doctorSpecialty: String,
        doctorFeeText: String
    ) {
        val cleanName = facilityName.trim()
        val cleanArea = area.trim()
        val cleanAddress = address.trim()
        val cleanDocName = doctorName.trim()
        val cleanSpec = doctorSpecialty.trim().ifBlank { "General" }
        val fee = doctorFeeText.toIntOrNull()
        if (cleanName.length < 2 || cleanArea.length < 2 || cleanAddress.length < 4 || cleanDocName.length < 2 || fee == null || fee < 0) {
            _providerState.update {
                it.copy(errorMessage = "Enter facility name, area, address, doctor name, and consultation fee.")
            }
            return
        }
        viewModelScope.launch {
            _providerState.update { it.copy(busy = true, errorMessage = null, statusMessage = null) }
            try {
                val payload = JSONObject()
                    .put("facility_name", cleanName)
                    .put("facility_type", if (facilityType.equals("Hospital", ignoreCase = true)) "Hospital" else "Clinic")
                    .put("area", cleanArea)
                    .put("address", cleanAddress)
                    .put("hours", hours.trim().ifBlank { "9:00 AM - 8:00 PM" })
                    .put("contact", contact.trim())
                    .put("initial_doctor_name", cleanDocName)
                    .put("initial_doctor_specialty", cleanSpec)
                    .put("initial_doctor_fee", fee)
                repository.submitProviderOnboarding(payload)
                loadProviderAccountInternal()
                _providerState.update {
                    it.copy(statusMessage = "Onboarding request submitted for Super Admin approval.")
                }
            } catch (e: Exception) {
                _providerState.update {
                    it.copy(busy = false, errorMessage = e.message ?: "Could not submit onboarding request.")
                }
            }
        }
    }

    private fun pickDefaultProviderSession(sessions: List<OpdSession>, existingId: String): String {
        if (sessions.any { it.id == existingId }) return existingId
        val nowMs = System.currentTimeMillis()
        val todayKey = BanrTime.dayKey(0)
        val today = sessions.filter { BanrTime.dateKeyFromIso(it.startsAt) == todayKey }
        val active = today.firstOrNull { it.status == "open" || it.status == "paused" }
            ?: today.firstOrNull {
                it.status != "closed" && (BanrTime.parseIsoMillis(it.endsAt) ?: 0L) > nowMs
            }
            ?: today.lastOrNull()
            ?: sessions.firstOrNull { (BanrTime.parseIsoMillis(it.startsAt) ?: 0L) > nowMs }
        return active?.id ?: sessions.firstOrNull()?.id.orEmpty()
    }

    fun selectProviderFacility(facilityId: String) {
        viewModelScope.launch {
            _providerState.update {
                it.copy(
                    selectedFacilityId = facilityId,
                    selectedDoctorId = "",
                    selectedSessionId = "",
                    queueState = null,
                    sessionAppointments = emptyList(),
                    busy = true,
                    errorMessage = null
                )
            }
            try {
                val docs = repository.getProviderDoctors(facilityId)
                val docId = docs.firstOrNull()?.id.orEmpty()
                val sessions = if (docId.isNotBlank()) repository.getProviderSessions(docId) else emptyList()
                val sessId = pickDefaultProviderSession(sessions, "")
                val queue = if (sessId.isNotBlank()) repository.getProviderQueue(sessId) else null
                val sessionAppts = if (sessId.isNotBlank()) repository.getProviderSessionAppointments(sessId) else emptyList()
                _providerState.update {
                    it.copy(
                        doctors = docs,
                        sessions = sessions,
                        selectedDoctorId = docId,
                        selectedSessionId = sessId,
                        queueState = queue,
                        sessionAppointments = sessionAppts,
                        busy = false
                    )
                }
            } catch (e: Exception) {
                _providerState.update { it.copy(busy = false, errorMessage = e.message) }
            }
        }
    }

    fun selectProviderDoctor(doctorId: String) {
        viewModelScope.launch {
            _providerState.update {
                it.copy(
                    selectedDoctorId = doctorId,
                    selectedSessionId = "",
                    queueState = null,
                    sessionAppointments = emptyList(),
                    busy = true,
                    errorMessage = null
                )
            }
            try {
                val sessions = repository.getProviderSessions(doctorId)
                val sessId = pickDefaultProviderSession(sessions, "")
                val queue = if (sessId.isNotBlank()) repository.getProviderQueue(sessId) else null
                val sessionAppts = if (sessId.isNotBlank()) repository.getProviderSessionAppointments(sessId) else emptyList()
                _providerState.update {
                    it.copy(
                        sessions = sessions,
                        selectedSessionId = sessId,
                        queueState = queue,
                        sessionAppointments = sessionAppts,
                        busy = false
                    )
                }
            } catch (e: Exception) {
                _providerState.update { it.copy(busy = false, errorMessage = e.message) }
            }
        }
    }

    fun selectProviderSession(sessionId: String) {
        viewModelScope.launch {
            _providerState.update {
                it.copy(selectedSessionId = sessionId, queueState = null, sessionAppointments = emptyList(), busy = true, errorMessage = null)
            }
            try {
                val queue = repository.getProviderQueue(sessionId)
                val sessionAppts = repository.getProviderSessionAppointments(sessionId)
                _providerState.update {
                    it.copy(queueState = queue, sessionAppointments = sessionAppts, busy = false)
                }
            } catch (e: Exception) {
                _providerState.update { it.copy(busy = false, errorMessage = e.message) }
            }
        }
    }

    fun setProviderTab(tab: String) {
        _providerState.update { it.copy(activeTab = tab, errorMessage = null, statusMessage = null) }
    }

    fun refreshProviderQueue() {
        val state = _providerState.value
        if (!state.isSignedIn || state.activeTab != "opd" || state.selectedSessionId.isBlank() || state.busy) return
        viewModelScope.launch {
            try {
                val queue = repository.getProviderQueue(state.selectedSessionId)
                val sessionAppts = repository.getProviderSessionAppointments(state.selectedSessionId)
                _providerState.update { it.copy(queueState = queue, sessionAppointments = sessionAppts) }
            } catch (_: Exception) {
                _providerState.update {
                    it.copy(errorMessage = "Could not refresh the queue. Showing the last update.")
                }
            }
        }
    }

    fun performProviderAction(action: String, data: JSONObject = JSONObject()) {
        val state = _providerState.value
        val sessionId = state.selectedSessionId
        val queue = state.queueState ?: return
        if (sessionId.isBlank()) return

        viewModelScope.launch {
            _providerState.update { it.copy(busy = true, errorMessage = null, statusMessage = null) }
            try {
                val payload = if (action == "close") {
                    val pending = queue.waiting + if (queue.serving) 1 else 0
                    JSONObject().put("pending_count", pending)
                } else {
                    data
                }
                val next = repository.performProviderQueueAction(
                    sessionId = sessionId,
                    action = action,
                    expectedToken = queue.currentToken,
                    data = payload
                )
                val sessionAppts = repository.getProviderSessionAppointments(sessionId)
                val walkinNotice = next.walkin?.let { w ->
                    val waitPart = if (w.waitMinutes == null) "Wait estimate unavailable"
                    else "Estimated wait ${w.waitMinutes} min"
                    "Token #${w.token} · $waitPart"
                }
                _providerState.update {
                    it.copy(
                        queueState = next,
                        sessionAppointments = sessionAppts,
                        statusMessage = walkinNotice,
                        busy = false
                    )
                }
                val patientState = _uiState.value
                if (patientState.isLive && patientState.currentUser != null) {
                    try {
                        val updatedAppts = repository.getAppointments()
                        _uiState.update { it.copy(appointments = updatedAppts) }
                    } catch (_: Exception) {
                    }
                }
            } catch (e: Exception) {
                _providerState.update {
                    it.copy(busy = false, errorMessage = e.message ?: "Could not complete action.")
                }
            }
        }
    }

    fun saveProviderFacility(name: String, area: String, address: String, hours: String, contact: String) {
        val facilityId = _providerState.value.selectedFacilityId
        if (facilityId.isBlank()) return
        val data = JSONObject()
            .put("name", name.trim())
            .put("area", area.trim())
            .put("address", address.trim())
            .put("hours", hours.trim())
            .put("contact", contact.trim())
        runProviderManage(facilityId, "facility", data, "Profile saved.")
    }

    fun saveProviderDoctor(
        doctorId: String?,
        name: String,
        specialty: String,
        feeText: String,
        minutesText: String
    ) {
        val facilityId = _providerState.value.selectedFacilityId
        if (facilityId.isBlank()) return
        val fee = feeText.toIntOrNull()
        val mins = minutesText.toIntOrNull()
        if (name.isBlank() || specialty.isBlank() || fee == null || fee < 0 || mins == null || mins !in 1..180) {
            _providerState.update { it.copy(errorMessage = "Enter valid doctor details, fee, and minutes.") }
            return
        }
        val data = JSONObject()
            .put("name", name.trim())
            .put("specialty", specialty.trim())
            .put("fee", fee)
            .put("consultation_minutes", mins)
        if (!doctorId.isNullOrBlank()) {
            data.put("doctor_id", doctorId)
        }
        runProviderManage(
            facilityId,
            "doctor",
            data,
            if (doctorId.isNullOrBlank()) "Doctor added." else "Doctor saved."
        )
    }

    fun deleteSelectedProviderDoctor() {
        val state = _providerState.value
        val docId = state.selectedDoctorId
        val facId = state.selectedFacilityId
        if (docId.isBlank() || facId.isBlank()) return
        viewModelScope.launch {
            _providerState.update { it.copy(busy = true, errorMessage = null, statusMessage = null) }
            try {
                repository.deleteProviderDoctor(facId, docId)
                loadProviderAccountInternal()
                _providerState.update { it.copy(statusMessage = "Doctor deleted.") }
            } catch (e: Exception) {
                _providerState.update {
                    it.copy(busy = false, errorMessage = e.message ?: "Could not delete doctor.")
                }
            }
        }
    }

    fun saveProviderSession(
        sessionId: String?,
        name: String,
        startsAtInput: String,
        endsAtInput: String,
        capacityText: String
    ) {
        val state = _providerState.value
        val facId = state.selectedFacilityId
        val docId = state.selectedDoctorId
        val startsIso = BanrTime.parseIstInputToIso(startsAtInput)
        val endsIso = BanrTime.parseIstInputToIso(endsAtInput)
        val cap = capacityText.toIntOrNull()
        if (startsIso == null || endsIso == null || cap == null || cap < 1) {
            _providerState.update {
                it.copy(errorMessage = "Use YYYY-MM-DD HH:MM IST format and a valid capacity.")
            }
            return
        }
        val data = JSONObject()
            .put("doctor_id", docId)
            .put("name", name)
            .put("starts_at", startsIso)
            .put("ends_at", endsIso)
            .put("capacity", cap)
        if (!sessionId.isNullOrBlank()) {
            data.put("session_id", sessionId)
        }
        runProviderManage(facId, "session", data, "OPD session saved.")
    }

    private fun runProviderManage(facilityId: String, action: String, data: JSONObject, successMsg: String) {
        viewModelScope.launch {
            _providerState.update { it.copy(busy = true, errorMessage = null, statusMessage = null) }
            try {
                repository.manageProviderEntity(facilityId, action, data)
                loadProviderAccountInternal()
                loadCatalogInternal()
                _providerState.update { it.copy(statusMessage = successMsg) }
            } catch (e: Exception) {
                _providerState.update {
                    it.copy(busy = false, errorMessage = e.message ?: "Could not save changes.")
                }
            }
        }
    }
}
