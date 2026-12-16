package com.example.data.content

import com.example.data.model.ExpertAnswer
import com.example.data.model.FaqItem
import com.example.data.model.PolicySection
import com.example.data.model.PromotionSlide

object PatientContent {
    const val SUPPORT_EMAIL = ""
    val REFUND_TERMS: List<String> = emptyList()

    val PROMOTIONS = listOf(
        PromotionSlide(
            title = "Find an OPD near you",
            description = "Browse nearby clinics and hospitals.",
            sponsored = false
        ),
        PromotionSlide(
            title = "Keep track of your token",
            description = "Check your turn and estimated wait in My Token.",
            sponsored = false
        )
    )

    val EXPERT_ANSWERS: List<ExpertAnswer> = emptyList()

    val HELP_FAQS = listOf(
        FaqItem(
            question = "How do I book an appointment?",
            answer = "Open Home, choose a clinic or hospital and a doctor, then select an available OPD session. Sign in if prompted and complete the booking. Find your confirmed visit under Appointments."
        ),
        FaqItem(
            question = "How do I sign in?",
            answer = "Open Account and choose Email Login. Use your registered email and password, or create an account and follow the email confirmation instructions before signing in."
        ),
        FaqItem(
            question = "How do I track my token?",
            answer = "Open My Token, or select Track Token on your appointment. You can see your token, the current token when the OPD is serving patients, and an estimated wait when available."
        ),
        FaqItem(
            question = "What if the OPD is delayed?",
            answer = "Check My Token for the latest OPD status and any revised start time. Ask the clinic or hospital reception if you need an update before travelling."
        ),
        FaqItem(
            question = "What if I miss my turn?",
            answer = "Ask the clinic or hospital reception whether your token can still be served or whether you need a new booking."
        )
    )

    val PRIVACY_SECTIONS = listOf(
        PolicySection(
            heading = "What BANR uses",
            copy = "BANR uses your email for account sign-in. Your patient profile includes your name, age and sex. Booking records link your account to an OPD session, appointment status and token."
        ),
        PolicySection(
            heading = "How it is used",
            copy = "BANR uses this information to manage your profile, create and display your bookings, and show OPD queue and token updates. The location you choose helps filter clinics and hospitals."
        ),
        PolicySection(
            heading = "Where information is handled",
            copy = "Supabase provides authentication and database services. Your device stores the selected area locally. When using device location, coordinates are sent only to OpenStreetMap Photon without account or patient identifiers."
        ),
        PolicySection(
            heading = "Access to bookings",
            copy = "BANR's patient booking view uses your signed-in account. Clinic, hospital, doctor and OPD listings can be browsed without signing in."
        )
    )

    val SPECIALTIES = listOf("General", "Physician", "Dentist", "Gynae", "Surgery")

    fun resolveBanners(remote: List<com.example.data.model.HomeBanner>, nowMs: Long = System.currentTimeMillis()): List<PromotionSlide> {
        val active = remote
            .filter { it.isActiveWindow(nowMs) && it.title.isNotBlank() }
            .sortedBy { it.sortOrder }
            .map { it.toPromotionSlide() }
        return if (active.isNotEmpty()) active else PROMOTIONS
    }

    fun resolveSupportEmail(remote: com.example.data.model.RemoteAppContent): String =
        remote.supportEmail?.trim()?.takeIf { it.isNotBlank() } ?: SUPPORT_EMAIL

    fun resolveRefundTerms(remote: com.example.data.model.RemoteAppContent): List<String> =
        remote.refundTerms?.filter { it.isNotBlank() } ?: REFUND_TERMS

    fun resolveHelpFaqs(remote: com.example.data.model.RemoteAppContent): List<FaqItem> =
        remote.helpFaqs?.takeIf { it.isNotEmpty() } ?: HELP_FAQS

    fun resolvePrivacySections(remote: com.example.data.model.RemoteAppContent): List<PolicySection> =
        remote.privacySections?.takeIf { it.isNotEmpty() } ?: PRIVACY_SECTIONS

    fun resolveExpertAnswers(remote: com.example.data.model.RemoteAppContent): List<ExpertAnswer> =
        remote.expertAnswers ?: EXPERT_ANSWERS
}
