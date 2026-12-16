package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil
import kotlin.math.max

@JsonClass(generateAdapter = true)
data class Doctor(
    val id: String,
    @Json(name = "facility_id") val facilityId: String = "",
    val name: String,
    val specialty: String,
    val fee: Int,
    @Json(name = "consultation_minutes") val consultationMinutes: Int = 10
)

@JsonClass(generateAdapter = true)
data class Facility(
    val id: String,
    val name: String,
    val type: String, // "Clinic" or "Hospital"
    val area: String,
    val address: String = "",
    val hours: String,
    val distance: String = "",
    val contact: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    @Json(name = "onboarding_status") val onboardingStatus: String? = null,
    val doctors: List<Doctor> = emptyList()
)

@JsonClass(generateAdapter = true)
data class OpdSession(
    val id: String,
    @Json(name = "doctor_id") val doctorId: String = "",
    val name: String, // "Morning" or "Evening"
    @Json(name = "starts_at") val startsAt: String = "",
    @Json(name = "ends_at") val endsAt: String = "",
    val hoursLabel: String = "",
    val capacity: Int = 18,
    @Json(name = "booked_count") val bookedCount: Int = 0,
    @Json(name = "last_token") val lastToken: Int = 0,
    @Json(name = "current_token") val currentToken: Int = 0,
    @Json(name = "current_started_at") val currentStartedAt: String? = null,
    @Json(name = "consultation_minutes") val consultationMinutes: Int = 10,
    val status: String = "scheduled", // scheduled, late, open, paused, closed
    @Json(name = "revised_start_at") val revisedStartAt: String? = null
)

@JsonClass(generateAdapter = true)
data class PatientProfile(
    val name: String = "",
    val age: Int = 0,
    val sex: String = "",
    val phone: String = "",
    @Json(name = "account_status") val accountStatus: String = "active",
    @Json(name = "status_reason") val statusReason: String? = null
)

@JsonClass(generateAdapter = true)
data class Appointment(
    val id: String,
    val facility: String,
    @Json(name = "facility_name") val facilityName: String,
    val doctor: String,
    @Json(name = "session_name") val sessionName: String,
    @Json(name = "starts_at") val startsAt: String = "",
    @Json(name = "ends_at") val endsAt: String = "",
    @Json(name = "revised_start_at") val revisedStartAt: String? = null,
    val date: String = "",
    val token: Int,
    @Json(name = "current_token") val currentToken: Int = 0,
    @Json(name = "patients_ahead") val patientsAhead: Int = 0,
    @Json(name = "consultation_minutes") val consultationMinutes: Int = 3,
    @Json(name = "current_started_at") val currentStartedAt: String? = null,
    val source: String = "online", // online, walkin
    val status: String = "waiting", // waiting, serving, completed, no_show, cancelled
    @Json(name = "opd_status") val opdStatus: String = "open",
    val phone: String = ""
)

@JsonClass(generateAdapter = true)
data class AuthUser(
    val id: String,
    val email: String? = null,
    val phone: String? = null
)

@JsonClass(generateAdapter = true)
data class AuthSession(
    @Json(name = "access_token") val accessToken: String,
    val user: AuthUser? = null
)

@JsonClass(generateAdapter = true)
data class ProviderQueueState(
    val status: String,
    @Json(name = "current_token") val currentToken: Int,
    @Json(name = "booked_count") val bookedCount: Int,
    val capacity: Int,
    @Json(name = "revised_start_at") val revisedStartAt: String? = null,
    @Json(name = "advance_after") val advanceAfter: String? = null,
    val serving: Boolean = false,
    val waiting: Int = 0,
    val walkin: WalkinResult? = null
)

@JsonClass(generateAdapter = true)
data class WalkinResult(
    val token: Int,
    @Json(name = "waiting_ahead") val waitingAhead: Int,
    @Json(name = "wait_minutes") val waitMinutes: Int? = null
)

@JsonClass(generateAdapter = true)
data class HomeBanner(
    val id: String = "",
    val title: String,
    val description: String = "",
    @Json(name = "image_url") val imageUrl: String? = null,
    val sponsored: Boolean = false,
    @Json(name = "sort_order") val sortOrder: Int = 0,
    @Json(name = "is_published") val isPublished: Boolean = true,
    @Json(name = "starts_at") val startsAt: String? = null,
    @Json(name = "ends_at") val endsAt: String? = null
) {
    fun isActiveWindow(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!isPublished) return false
        val startMs = BanrTime.parseIsoMillis(startsAt)
        val endMs = BanrTime.parseIsoMillis(endsAt)
        if (startMs != null && startMs > nowMs) return false
        if (endMs != null && endMs <= nowMs) return false
        return true
    }

    fun toPromotionSlide(): PromotionSlide = PromotionSlide(
        id = id,
        title = title,
        description = description,
        sponsored = sponsored,
        imageUrl = safeHttpsImageUrlOrNull(imageUrl),
        sortOrder = sortOrder
    )
}

@JsonClass(generateAdapter = true)
data class SupportTicket(
    val id: String,
    val category: String = "general",
    val subject: String,
    val message: String,
    val status: String = "open",
    @Json(name = "admin_response") val adminResponse: String? = null,
    @Json(name = "created_at") val createdAt: String = ""
)

@JsonClass(generateAdapter = true)
data class ProviderOnboardingRequest(
    val id: String,
    @Json(name = "facility_id") val facilityId: String,
    @Json(name = "facility_name") val facilityName: String,
    @Json(name = "facility_type") val facilityType: String,
    val area: String,
    val address: String,
    val hours: String,
    val contact: String? = null,
    @Json(name = "initial_doctor_name") val initialDoctorName: String = "",
    @Json(name = "initial_doctor_specialty") val initialDoctorSpecialty: String = "",
    @Json(name = "initial_doctor_fee") val initialDoctorFee: Int = 500,
    val status: String = "pending", // pending, approved, rejected
    @Json(name = "review_note") val reviewNote: String? = null,
    @Json(name = "created_at") val createdAt: String = ""
)

@JsonClass(generateAdapter = true)
data class ProviderSessionAppointment(
    val id: String,
    val token: Int,
    val source: String = "online",
    val status: String = "waiting",
    @Json(name = "patient_name") val patientName: String = "Patient",
    @Json(name = "patient_age") val patientAge: Int? = null,
    @Json(name = "patient_sex") val patientSex: String = ""
)

data class PromotionSlide(
    val id: String = "",
    val title: String,
    val description: String,
    val sponsored: Boolean = false,
    val imageUrl: String? = null,
    val sortOrder: Int = 0
)

data class ExpertReview(
    val status: String,
    val verified: Boolean,
    val name: String,
    val credential: String,
    val date: String
)

data class ExpertAnswer(
    val topic: String,
    val question: String,
    val answer: String,
    val review: ExpertReview?
)

data class FaqItem(val question: String, val answer: String)
data class PolicySection(val heading: String, val copy: String)
data class LocationSuggestion(val name: String, val context: String)

data class RemoteAppContent(
    val supportEmail: String? = null,
    val refundTerms: List<String>? = null,
    val helpFaqs: List<FaqItem>? = null,
    val privacySections: List<PolicySection>? = null,
    val expertAnswers: List<ExpertAnswer>? = null
)

data class WaitEstimate(val ahead: Int, val minutes: Int?)

fun safeHttpsImageUrlOrNull(raw: String?): String? {
    val trimmed = raw?.trim().orEmpty()
    if (!trimmed.startsWith("https://", ignoreCase = true)) return null
    val host = trimmed.substringAfter("://").substringBefore('/').substringBefore(':').lowercase(Locale.US)
    if (host.isBlank() || host == "localhost" || host == "127.0.0.1" || host == "::1" || host.startsWith("10.") || host.startsWith("192.168.")) {
        return null
    }
    return trimmed
}

object BanrTime {
    private val istZone: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")
    private val indiaLocale = Locale("en", "IN")

    fun parseIsoMillis(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mmXXX"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                if (pattern.endsWith("'Z'")) {
                    sdf.timeZone = TimeZone.getTimeZone("UTC")
                }
                sdf.parse(iso)?.time?.let { return it }
            } catch (_: Exception) {
            }
        }
        return null
    }

    fun formatIsoUtc(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }

    fun formatTime(millis: Long): String {
        val sdf = SimpleDateFormat("h:mm a", indiaLocale)
        sdf.timeZone = istZone
        return sdf.format(Date(millis))
    }

    fun formatTimeFromIso(iso: String): String {
        val ms = parseIsoMillis(iso) ?: return ""
        return formatTime(ms)
    }

    fun formatDateTimeMedium(iso: String): String {
        val ms = parseIsoMillis(iso) ?: return iso
        val sdf = SimpleDateFormat("d MMM, h:mm a", indiaLocale)
        sdf.timeZone = istZone
        return sdf.format(Date(ms))
    }

    fun dayKey(offsetDays: Int = 0): String {
        val cal = Calendar.getInstance(istZone)
        cal.add(Calendar.DAY_OF_YEAR, offsetDays)
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = istZone
        return sdf.format(cal.time)
    }

    fun dateKeyFromIso(iso: String): String {
        val ms = parseIsoMillis(iso) ?: return ""
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = istZone
        return sdf.format(Date(ms))
    }

    fun prettyDay(dateKey: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = istZone }
            val date = parser.parse(dateKey) ?: return dateKey
            val out = SimpleDateFormat("EEE, d MMM", indiaLocale).apply { timeZone = istZone }
            out.format(date)
        } catch (_: Exception) {
            dateKey
        }
    }

    fun istInputString(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        sdf.timeZone = istZone
        return sdf.format(Date(millis))
    }

    fun parseIstInputToIso(input: String): String? {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = istZone }
            val date = parser.parse(input.trim()) ?: return null
            val out = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'+05:30'", Locale.US).apply { timeZone = istZone }
            out.format(date)
        } catch (_: Exception) {
            null
        }
    }
}

object BanrFormat {
    fun tokenLabel(token: Int): String = "#" + token.toString().padStart(2, '0')

    fun isActive(b: Appointment, isLive: Boolean, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!isLive) {
            return b.status !in listOf("completed", "no_show", "cancelled") && b.opdStatus != "closed"
        }
        val ends = BanrTime.parseIsoMillis(b.endsAt) ?: 0L
        return b.status !in listOf("completed", "no_show", "cancelled") &&
            b.opdStatus != "closed" &&
            ends > nowMs
    }

    fun sessionHours(session: OpdSession, isLive: Boolean): String {
        return if (isLive || session.hoursLabel.isBlank()) {
            val s = BanrTime.formatTimeFromIso(session.startsAt)
            val e = BanrTime.formatTimeFromIso(session.endsAt)
            if (s.isNotBlank() && e.isNotBlank()) "$s – $e" else session.hoursLabel
        } else {
            session.hoursLabel
        }
    }

    fun sessionUnavailable(session: OpdSession?, isLive: Boolean, nowMs: Long = System.currentTimeMillis()): String {
        if (session == null) return "Choose a session"
        if (!isLive) {
            if (session.status == "closed") return "Session ended"
            if (session.bookedCount >= session.capacity) return "Fully booked"
            return ""
        }
        val ends = BanrTime.parseIsoMillis(session.endsAt) ?: 0L
        if (session.status == "closed" || ends <= nowMs) return "Session ended"
        if (session.bookedCount >= session.capacity) return "Fully booked"
        return ""
    }

    fun isSessionAvailable(session: OpdSession?, isLive: Boolean): Boolean =
        sessionUnavailable(session, isLive).isEmpty()

    fun sessionStatusLabel(status: String): String = when (status) {
        "open" -> "OPD Live"
        "paused" -> "OPD Paused"
        "late" -> "OPD Delayed"
        "scheduled" -> "OPD Scheduled"
        "closed" -> "OPD Closed"
        else -> ""
    }

    fun providerStatusLabel(status: String): String = when (status) {
        "scheduled" -> "Offline"
        "late" -> "Doctor delayed"
        "open" -> "Online"
        "paused" -> "Paused"
        "closed" -> "Closed"
        else -> status
    }

    fun waitEstimate(b: Appointment, isLive: Boolean, nowMs: Long = System.currentTimeMillis()): WaitEstimate {
        if (!isLive) {
            val ahead = max(0, b.token - b.currentToken - 1)
            val mins = if (b.currentToken >= b.token) 0 else ahead * 3 + 2
            return WaitEstimate(ahead = ahead, minutes = mins)
        }
        if (b.status == "serving") return WaitEstimate(ahead = 0, minutes = 0)
        val startIso = if (b.opdStatus == "late") b.revisedStartAt else b.startsAt
        val remaining: Double? = when (b.opdStatus) {
            "scheduled", "late" -> {
                val startMs = BanrTime.parseIsoMillis(startIso)
                if (startMs == null) null else max(0.0, (startMs - nowMs) / 60000.0)
            }
            else -> {
                val curStartMs = BanrTime.parseIsoMillis(b.currentStartedAt)
                if (curStartMs == null) 0.0
                else max(0.0, b.consultationMinutes - (nowMs - curStartMs) / 60000.0)
            }
        }
        val mins = if (b.opdStatus == "paused" || remaining == null) {
            null
        } else {
            ceil(remaining + b.patientsAhead * b.consultationMinutes).toInt()
        }
        return WaitEstimate(ahead = b.patientsAhead, minutes = mins)
    }
}

object BanrCatalogFilter {
    private val DEMO_NAME_PATTERN = Regex(
        "^\\s*(banr\\s+demo\\b|demo\\s+(clinic|hospital|facility)\\b)",
        RegexOption.IGNORE_CASE
    )
    private val DEMO_ID_PREFIXES = listOf("banr-demo-", "demo-", "sample-demo-")

    fun isConfirmedDemoOrTestFacility(facility: Facility): Boolean {
        val id = facility.id.trim().lowercase(Locale.US)
        val name = facility.name.trim()
        val address = facility.address.trim()
        if (DEMO_ID_PREFIXES.any { id.startsWith(it) }) return true
        if (DEMO_NAME_PATTERN.containsMatchIn(name)) return true
        if (address.startsWith("Demo location,", ignoreCase = true)) return true
        return false
    }

    fun isApprovedForPublicCatalog(facility: Facility): Boolean {
        val status = facility.onboardingStatus?.trim()?.lowercase(Locale.US)
        return status == null || status == "approved" || status == "active"
    }

    fun publicFacilities(raw: List<Facility>): List<Facility> =
        raw.filter { !isConfirmedDemoOrTestFacility(it) && isApprovedForPublicCatalog(it) }
}
