package com.example.data.repository

import com.example.data.local.BanrPreferences
import com.example.data.model.Appointment
import com.example.data.model.AuthSession
import com.example.data.model.AuthUser
import com.example.data.model.BanrCatalogFilter
import com.example.data.model.BanrTime
import com.example.data.model.Doctor
import com.example.data.model.Facility
import com.example.data.model.HomeBanner
import com.example.data.model.LocationSuggestion
import com.example.data.model.OpdSession
import com.example.data.model.PatientProfile
import com.example.data.model.ProviderOnboardingRequest
import com.example.data.model.ProviderQueueState
import com.example.data.model.ProviderSessionAppointment
import com.example.data.model.RemoteAppContent
import com.example.data.model.SupportTicket
import com.example.data.remote.PhotonLocationService
import com.example.data.remote.SupabaseClient
import org.json.JSONObject
import java.io.IOException

class BanrRepository(
    private val preferences: BanrPreferences,
    private val supabase: SupabaseClient = SupabaseClient(),
    private val photon: PhotonLocationService = PhotonLocationService()
) {
    val isLive: Boolean get() = supabase.isLive

    suspend fun loadLocation(): String = preferences.getLocationName()
    suspend fun saveLocation(name: String) = preferences.saveLocationName(name)

    suspend fun searchLocations(query: String): List<LocationSuggestion> =
        photon.searchLocations(query)

    suspend fun reverseGeocode(lat: Double, lon: Double): String =
        photon.reverseLookup(lat, lon)

    suspend fun getFacilities(): List<Facility> {
        return if (isLive) BanrCatalogFilter.publicFacilities(supabase.facilities()) else emptyList()
    }

    suspend fun getHomeBanners(): List<HomeBanner> {
        if (!isLive) return emptyList()
        return try {
            supabase.homeBanners()
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun getAppContent(): RemoteAppContent {
        if (!isLive) return RemoteAppContent()
        return try {
            supabase.appContent()
        } catch (_: Exception) {
            RemoteAppContent()
        }
    }

    suspend fun loadBannerImageBytes(url: String): ByteArray? {
        return supabase.fetchBannerImageBytes(url)
    }

    suspend fun getFacilitySessionsToday(doctorIds: List<String>, dayKey: String): List<OpdSession> {
        return if (isLive) supabase.facilitySessions(doctorIds, dayKey) else emptyList()
    }

    suspend fun getSessionsForDoctor(doctorId: String): List<OpdSession> {
        return if (isLive) supabase.sessionsForDoctor(doctorId) else emptyList()
    }

    // Patient Auth & Profile
    suspend fun restorePatientSession(): AuthUser? {
        if (!isLive) return null
        val token = preferences.getLiveAccessToken()
        return supabase.currentUser(token)
    }

    suspend fun signInLive(email: String, password: String): AuthSession {
        if (!isLive) throw IOException("Sign-in is currently unavailable. Please try again later.")
        val session = supabase.signIn(email, password)
        preferences.saveLiveAccessToken(session.accessToken)
        return session
    }

    suspend fun signUpLive(email: String, password: String): AuthSession? {
        if (!isLive) throw IOException("Sign-in is currently unavailable. Please try again later.")
        val session = supabase.signUp(email, password)
        if (session != null) {
            preferences.saveLiveAccessToken(session.accessToken)
        }
        return session
    }

    suspend fun signOutPatient() {
        if (isLive) {
            val token = preferences.getLiveAccessToken()
            try {
                supabase.signOut(token)
            } finally {
                preferences.saveLiveAccessToken("")
            }
        } else {
            preferences.saveLiveAccessToken("")
        }
    }

    suspend fun getProfile(): PatientProfile? {
        if (!isLive) return null
        val token = preferences.getLiveAccessToken()
        return if (token.isBlank()) null else supabase.profile(token)
    }

    suspend fun saveProfile(userId: String, profile: PatientProfile) {
        if (!isLive) throw IOException("Profile updates are currently unavailable.")
        val token = preferences.getLiveAccessToken()
        if (token.isBlank()) throw IOException("Please sign in first.")
        supabase.saveProfile(token, userId, profile)
    }

    suspend fun getSupportRequests(): List<SupportTicket> {
        if (!isLive) return emptyList()
        val token = preferences.getLiveAccessToken()
        if (token.isBlank()) return emptyList()
        return try {
            supabase.supportRequests(token)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun submitSupportRequest(category: String, subject: String, message: String): SupportTicket? {
        if (!isLive) throw IOException("Support is currently unavailable.")
        val token = preferences.getLiveAccessToken()
        if (token.isBlank()) throw IOException("Please sign in first.")
        return supabase.createSupportRequest(token, category, subject, message)
    }

    suspend fun getAppointments(): List<Appointment> {
        if (!isLive) return emptyList()
        val token = preferences.getLiveAccessToken()
        if (token.isBlank()) return emptyList()
        return supabase.appointments(token).map { appt ->
            appt.copy(date = BanrTime.dateKeyFromIso(appt.startsAt))
        }
    }

    suspend fun bookLiveSession(sessionId: String, profile: PatientProfile): String {
        if (!isLive) throw IOException("Booking is currently unavailable. Please try again later.")
        val token = preferences.getLiveAccessToken()
        if (token.isBlank()) throw IOException("Please sign in before booking.")
        return supabase.bookSession(token, sessionId, profile)
    }

    suspend fun cancelPatientAppointment(appointmentId: String) {
        if (!isLive) throw IOException("Cancellation is currently unavailable.")
        val token = preferences.getLiveAccessToken()
        if (token.isBlank()) throw IOException("Please sign in first.")
        supabase.cancelAppointment(token, appointmentId)
    }

    // Provider Portal operations
    suspend fun restoreProviderSession(): Boolean {
        if (!isLive) return false
        val token = preferences.getProviderAccessToken()
        return token.isNotBlank() && supabase.currentUser(token) != null
    }

    suspend fun signInProvider(email: String, password: String): AuthSession {
        if (!isLive) throw IOException("Staff sign-in is currently unavailable. Please try again later.")
        val session = supabase.signIn(email, password)
        preferences.saveProviderAccessToken(session.accessToken)
        return session
    }

    suspend fun signOutProvider() {
        if (isLive) {
            val token = preferences.getProviderAccessToken()
            try {
                supabase.signOut(token)
            } finally {
                preferences.saveProviderAccessToken("")
            }
        } else {
            preferences.saveProviderAccessToken("")
        }
    }

    suspend fun getProviderFacilities(): List<Facility> {
        if (!isLive) return emptyList()
        return supabase.providerFacilities(preferences.getProviderAccessToken())
    }

    suspend fun getProviderOnboardingRequests(): List<ProviderOnboardingRequest> {
        if (!isLive) return emptyList()
        val token = preferences.getProviderAccessToken()
        if (token.isBlank()) return emptyList()
        return try {
            supabase.providerOnboardingRequests(token)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun submitProviderOnboarding(data: JSONObject): ProviderOnboardingRequest {
        if (!isLive) throw IOException("Facility onboarding is currently unavailable.")
        val token = preferences.getProviderAccessToken()
        if (token.isBlank()) throw IOException("Please sign in to staff portal first.")
        return supabase.submitProviderOnboarding(token, data)
    }

    suspend fun getProviderDoctors(facilityId: String): List<Doctor> {
        if (!isLive) return emptyList()
        return supabase.providerDoctors(preferences.getProviderAccessToken(), facilityId)
    }

    suspend fun getProviderSessions(doctorId: String): List<OpdSession> {
        if (!isLive) return emptyList()
        return supabase.providerSessions(preferences.getProviderAccessToken(), doctorId)
    }

    suspend fun getProviderQueue(sessionId: String): ProviderQueueState {
        if (!isLive) throw IOException("Queue updates are currently unavailable.")
        return supabase.providerQueue(preferences.getProviderAccessToken(), sessionId)
    }

    suspend fun getProviderSessionAppointments(sessionId: String): List<ProviderSessionAppointment> {
        if (!isLive) return emptyList()
        val token = preferences.getProviderAccessToken()
        if (token.isBlank()) return emptyList()
        return try {
            supabase.providerSessionAppointments(token, sessionId)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun performProviderQueueAction(
        sessionId: String,
        action: String,
        expectedToken: Int,
        data: JSONObject = JSONObject()
    ): ProviderQueueState {
        if (!isLive) throw IOException("Queue actions are currently unavailable.")
        return supabase.providerAction(
            preferences.getProviderAccessToken(),
            sessionId,
            action,
            expectedToken,
            data
        )
    }

    suspend fun manageProviderEntity(facilityId: String, action: String, data: JSONObject) {
        if (!isLive) throw IOException("Facility settings updates are currently unavailable.")
        supabase.providerManage(preferences.getProviderAccessToken(), facilityId, action, data)
    }

    suspend fun deleteProviderDoctor(facilityId: String, doctorId: String) {
        if (!isLive) throw IOException("Doctor removal is currently unavailable.")
        supabase.providerDeleteDoctor(preferences.getProviderAccessToken(), facilityId, doctorId)
    }
}
