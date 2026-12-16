package com.example.data.remote

import com.example.BuildConfig
import com.example.data.model.Appointment
import com.example.data.model.AuthSession
import com.example.data.model.AuthUser
import com.example.data.model.BanrTime
import com.example.data.model.Doctor
import com.example.data.model.ExpertAnswer
import com.example.data.model.ExpertReview
import com.example.data.model.Facility
import com.example.data.model.FaqItem
import com.example.data.model.HomeBanner
import com.example.data.model.OpdSession
import com.example.data.model.PatientProfile
import com.example.data.model.PolicySection
import com.example.data.model.ProviderOnboardingRequest
import com.example.data.model.ProviderQueueState
import com.example.data.model.ProviderSessionAppointment
import com.example.data.model.RemoteAppContent
import com.example.data.model.SupportTicket
import com.example.data.model.safeHttpsImageUrlOrNull
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class SupabaseClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
    rawBaseUrl: String = BuildConfig.SUPABASE_URL,
    rawPublishableKey: String = BuildConfig.SUPABASE_PUBLISHABLE_KEY
) {
    private val baseUrl: String = rawBaseUrl.trim().trimEnd('/')
    private val publishableKey: String = rawPublishableKey.trim()

    val isLive: Boolean = baseUrl.startsWith("https://") && publishableKey.startsWith("sb_publishable_")

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun signIn(email: String, password: String): AuthSession = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("email", email)
            .put("password", password)
            .toString()
        val body = executeJson(
            method = "POST",
            url = "$baseUrl/auth/v1/token?grant_type=password",
            bodyJson = payload
        )
        val adapter = moshi.adapter(AuthSession::class.java)
        adapter.fromJson(body) ?: throw IOException("Invalid sign-in response.")
    }

    suspend fun signUp(email: String, password: String): AuthSession? = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("email", email)
            .put("password", password)
            .toString()
        val body = executeJson(
            method = "POST",
            url = "$baseUrl/auth/v1/signup",
            bodyJson = payload
        )
        val json = JSONObject(body)
        if (!json.has("access_token") || json.isNull("access_token")) {
            null
        } else {
            moshi.adapter(AuthSession::class.java).fromJson(body)
        }
    }

    suspend fun currentUser(accessToken: String): AuthUser? = withContext(Dispatchers.IO) {
        if (accessToken.isBlank()) return@withContext null
        try {
            val body = executeJson(
                method = "GET",
                url = "$baseUrl/auth/v1/user",
                accessToken = accessToken
            )
            moshi.adapter(AuthUser::class.java).fromJson(body)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun signOut(accessToken: String) = withContext(Dispatchers.IO) {
        if (accessToken.isBlank()) return@withContext
        executeJson(
            method = "POST",
            url = "$baseUrl/auth/v1/logout",
            bodyJson = "{}",
            accessToken = accessToken
        )
    }

    suspend fun facilities(): List<Facility> = withContext(Dispatchers.IO) {
        val url = "$baseUrl/rest/v1/facilities".toHttpUrl().newBuilder()
            .addQueryParameter("select", "*,doctors(*)")
            .addQueryParameter("order", "name")
            .build()
        val body = executeJson(method = "GET", url = url.toString())
        val type = Types.newParameterizedType(List::class.java, Facility::class.java)
        moshi.adapter<List<Facility>>(type).fromJson(body) ?: emptyList()
    }

    suspend fun homeBanners(): List<HomeBanner> = withContext(Dispatchers.IO) {
        val url = "$baseUrl/rest/v1/home_banners".toHttpUrl().newBuilder()
            .addQueryParameter("select", "id,title,description,image_url,sponsored,sort_order,is_published,starts_at,ends_at")
            .addQueryParameter("is_published", "eq.true")
            .addQueryParameter("order", "sort_order.asc")
            .build()
        val body = executeJson(method = "GET", url = url.toString())
        val type = Types.newParameterizedType(List::class.java, HomeBanner::class.java)
        moshi.adapter<List<HomeBanner>>(type).fromJson(body) ?: emptyList()
    }

    suspend fun appContent(): RemoteAppContent = withContext(Dispatchers.IO) {
        val url = "$baseUrl/rest/v1/app_content".toHttpUrl().newBuilder()
            .addQueryParameter("select", "key,payload,is_published")
            .addQueryParameter("is_published", "eq.true")
            .build()
        val body = executeJson(method = "GET", url = url.toString())
        parseRemoteAppContent(body)
    }

    suspend fun fetchBannerImageBytes(rawUrl: String): ByteArray? = withContext(Dispatchers.IO) {
        val safeUrl = safeHttpsImageUrlOrNull(rawUrl) ?: return@withContext null
        try {
            val request = Request.Builder().url(safeUrl).get().build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val bytes = response.body?.bytes() ?: return@withContext null
                if (bytes.size > 4 * 1024 * 1024) null else bytes
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun facilitySessions(doctorIds: List<String>, dayKey: String): List<OpdSession> =
        withContext(Dispatchers.IO) {
            if (doctorIds.isEmpty()) return@withContext emptyList()
            val startIso = "${dayKey}T00:00:00+05:30"
            val startMs = BanrTime.parseIsoMillis(startIso) ?: System.currentTimeMillis()
            val endIso = BanrTime.formatIsoUtc(startMs + 86_400_000L)
            val url = "$baseUrl/rest/v1/opd_sessions".toHttpUrl().newBuilder()
                .addQueryParameter("select", "id,doctor_id,name,starts_at,ends_at,status,booked_count,capacity")
                .addQueryParameter("doctor_id", "in.(${doctorIds.joinToString(",")})")
                .addQueryParameter("starts_at", "gte.$startIso")
                .addQueryParameter("starts_at", "lt.$endIso")
                .addQueryParameter("order", "starts_at")
                .build()
            val body = executeJson(method = "GET", url = url.toString())
            val type = Types.newParameterizedType(List::class.java, OpdSession::class.java)
            moshi.adapter<List<OpdSession>>(type).fromJson(body) ?: emptyList()
        }

    suspend fun sessionsForDoctor(doctorId: String): List<OpdSession> = withContext(Dispatchers.IO) {
        val nowIso = BanrTime.formatIsoUtc(System.currentTimeMillis())
        val url = "$baseUrl/rest/v1/opd_sessions".toHttpUrl().newBuilder()
            .addQueryParameter("select", "*")
            .addQueryParameter("doctor_id", "eq.$doctorId")
            .addQueryParameter("ends_at", "gt.$nowIso")
            .addQueryParameter("status", "neq.closed")
            .addQueryParameter("order", "starts_at")
            .build()
        val body = executeJson(method = "GET", url = url.toString())
        val type = Types.newParameterizedType(List::class.java, OpdSession::class.java)
        moshi.adapter<List<OpdSession>>(type).fromJson(body) ?: emptyList()
    }

    suspend fun profile(accessToken: String): PatientProfile? = withContext(Dispatchers.IO) {
        val type = Types.newParameterizedType(List::class.java, PatientProfile::class.java)
        try {
            val url = "$baseUrl/rest/v1/patient_profiles".toHttpUrl().newBuilder()
                .addQueryParameter("select", "name,age,sex,account_status,status_reason")
                .addQueryParameter("limit", "1")
                .build()
            val body = executeJson(method = "GET", url = url.toString(), accessToken = accessToken)
            (moshi.adapter<List<PatientProfile>>(type).fromJson(body) ?: emptyList()).firstOrNull()
        } catch (e: IOException) {
            val msg = e.message.orEmpty()
            if (msg.contains("account_status", ignoreCase = true) || msg.contains("does not exist", ignoreCase = true)) {
                val fallbackUrl = "$baseUrl/rest/v1/patient_profiles".toHttpUrl().newBuilder()
                    .addQueryParameter("select", "name,age,sex")
                    .addQueryParameter("limit", "1")
                    .build()
                val body = executeJson(method = "GET", url = fallbackUrl.toString(), accessToken = accessToken)
                (moshi.adapter<List<PatientProfile>>(type).fromJson(body) ?: emptyList()).firstOrNull()
            } else {
                throw e
            }
        }
    }

    suspend fun saveProfile(accessToken: String, userId: String, profile: PatientProfile) =
        withContext(Dispatchers.IO) {
            val payload = JSONObject()
                .put("user_id", userId)
                .put("name", profile.name)
                .put("age", profile.age)
                .put("sex", profile.sex)
                .toString()
            executeJson(
                method = "POST",
                url = "$baseUrl/rest/v1/patient_profiles",
                bodyJson = payload,
                accessToken = accessToken,
                preferHeader = "resolution=merge-duplicates"
            )
        }

    suspend fun supportRequests(accessToken: String): List<SupportTicket> = withContext(Dispatchers.IO) {
        val url = "$baseUrl/rest/v1/support_requests".toHttpUrl().newBuilder()
            .addQueryParameter("select", "id,category,subject,message,status,admin_response,created_at")
            .addQueryParameter("order", "created_at.desc")
            .build()
        val body = executeJson(method = "GET", url = url.toString(), accessToken = accessToken)
        val type = Types.newParameterizedType(List::class.java, SupportTicket::class.java)
        moshi.adapter<List<SupportTicket>>(type).fromJson(body) ?: emptyList()
    }

    suspend fun createSupportRequest(
        accessToken: String,
        category: String,
        subject: String,
        message: String
    ): SupportTicket? = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("category", category)
            .put("subject", subject)
            .put("message", message)
            .toString()
        val body = executeJson(
            method = "POST",
            url = "$baseUrl/rest/v1/support_requests",
            bodyJson = payload,
            accessToken = accessToken,
            preferHeader = "return=representation"
        )
        val type = Types.newParameterizedType(List::class.java, SupportTicket::class.java)
        (moshi.adapter<List<SupportTicket>>(type).fromJson(body) ?: emptyList()).firstOrNull()
    }

    suspend fun appointments(accessToken: String): List<Appointment> = withContext(Dispatchers.IO) {
        val body = executeJson(
            method = "POST",
            url = "$baseUrl/rest/v1/rpc/banr_my_appointments",
            bodyJson = "{}",
            accessToken = accessToken
        )
        val type = Types.newParameterizedType(List::class.java, Appointment::class.java)
        moshi.adapter<List<Appointment>>(type).fromJson(body) ?: emptyList()
    }

    suspend fun bookSession(
        accessToken: String,
        sessionId: String,
        profile: PatientProfile
    ): String = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("p_session", sessionId)
            .put("p_name", profile.name)
            .put("p_age", profile.age)
            .put("p_sex", profile.sex)
            .toString()
        val body = executeJson(
            method = "POST",
            url = "$baseUrl/rest/v1/rpc/banr_book_session",
            bodyJson = payload,
            accessToken = accessToken
        )
        body.trim().trim('"')
    }

    suspend fun cancelAppointment(accessToken: String, appointmentId: String) =
        withContext(Dispatchers.IO) {
            val payload = JSONObject()
                .put("p_appointment", appointmentId)
                .toString()
            executeJson(
                method = "POST",
                url = "$baseUrl/rest/v1/rpc/banr_patient_cancel_appointment",
                bodyJson = payload,
                accessToken = accessToken
            )
        }

    // Provider Portal endpoints
    suspend fun providerFacilities(accessToken: String): List<Facility> = withContext(Dispatchers.IO) {
        val body = executeJson(
            method = "POST",
            url = "$baseUrl/rest/v1/rpc/banr_provider_facilities",
            bodyJson = "{}",
            accessToken = accessToken
        )
        val type = Types.newParameterizedType(List::class.java, Facility::class.java)
        moshi.adapter<List<Facility>>(type).fromJson(body) ?: emptyList()
    }

    suspend fun providerOnboardingRequests(accessToken: String): List<ProviderOnboardingRequest> =
        withContext(Dispatchers.IO) {
            val body = executeJson(
                method = "POST",
                url = "$baseUrl/rest/v1/rpc/banr_provider_my_onboarding",
                bodyJson = "{}",
                accessToken = accessToken
            )
            val type = Types.newParameterizedType(List::class.java, ProviderOnboardingRequest::class.java)
            moshi.adapter<List<ProviderOnboardingRequest>>(type).fromJson(body) ?: emptyList()
        }

    suspend fun submitProviderOnboarding(
        accessToken: String,
        data: JSONObject
    ): ProviderOnboardingRequest = withContext(Dispatchers.IO) {
        val payload = JSONObject().put("p_data", data).toString()
        val body = executeJson(
            method = "POST",
            url = "$baseUrl/rest/v1/rpc/banr_provider_submit_onboarding",
            bodyJson = payload,
            accessToken = accessToken
        )
        moshi.adapter(ProviderOnboardingRequest::class.java).fromJson(body)
            ?: throw IOException("Invalid onboarding response.")
    }

    suspend fun providerDoctors(accessToken: String, facilityId: String): List<Doctor> =
        withContext(Dispatchers.IO) {
            val url = "$baseUrl/rest/v1/doctors".toHttpUrl().newBuilder()
                .addQueryParameter("select", "id,facility_id,name,specialty,fee,consultation_minutes")
                .addQueryParameter("facility_id", "eq.$facilityId")
                .addQueryParameter("order", "name")
                .build()
            val body = executeJson(method = "GET", url = url.toString(), accessToken = accessToken)
            val type = Types.newParameterizedType(List::class.java, Doctor::class.java)
            moshi.adapter<List<Doctor>>(type).fromJson(body) ?: emptyList()
        }

    suspend fun providerSessions(accessToken: String, doctorId: String): List<OpdSession> =
        withContext(Dispatchers.IO) {
            val sinceIso = BanrTime.formatIsoUtc(System.currentTimeMillis() - 86_400_000L)
            val url = "$baseUrl/rest/v1/opd_sessions".toHttpUrl().newBuilder()
                .addQueryParameter("select", "*")
                .addQueryParameter("doctor_id", "eq.$doctorId")
                .addQueryParameter("ends_at", "gt.$sinceIso")
                .addQueryParameter("order", "starts_at")
                .build()
            val body = executeJson(method = "GET", url = url.toString(), accessToken = accessToken)
            val type = Types.newParameterizedType(List::class.java, OpdSession::class.java)
            moshi.adapter<List<OpdSession>>(type).fromJson(body) ?: emptyList()
        }

    suspend fun providerSessionAppointments(
        accessToken: String,
        sessionId: String
    ): List<ProviderSessionAppointment> = withContext(Dispatchers.IO) {
        val payload = JSONObject().put("p_session", sessionId).toString()
        val body = executeJson(
            method = "POST",
            url = "$baseUrl/rest/v1/rpc/banr_provider_session_appointments",
            bodyJson = payload,
            accessToken = accessToken
        )
        val type = Types.newParameterizedType(List::class.java, ProviderSessionAppointment::class.java)
        moshi.adapter<List<ProviderSessionAppointment>>(type).fromJson(body) ?: emptyList()
    }

    suspend fun providerManage(
        accessToken: String,
        facilityId: String,
        action: String,
        data: JSONObject
    ) = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("p_facility", facilityId)
            .put("p_action", action)
            .put("p_data", data)
            .toString()
        executeJson(
            method = "POST",
            url = "$baseUrl/rest/v1/rpc/banr_provider_manage",
            bodyJson = payload,
            accessToken = accessToken
        )
    }

    suspend fun providerDeleteDoctor(accessToken: String, facilityId: String, doctorId: String) =
        withContext(Dispatchers.IO) {
            val payload = JSONObject()
                .put("p_facility", facilityId)
                .put("p_doctor", doctorId)
                .toString()
            executeJson(
                method = "POST",
                url = "$baseUrl/rest/v1/rpc/banr_provider_delete_doctor",
                bodyJson = payload,
                accessToken = accessToken
            )
        }

    suspend fun providerQueue(accessToken: String, sessionId: String): ProviderQueueState =
        withContext(Dispatchers.IO) {
            val payload = JSONObject()
                .put("p_session", sessionId)
                .toString()
            val body = executeJson(
                method = "POST",
                url = "$baseUrl/rest/v1/rpc/banr_provider_queue",
                bodyJson = payload,
                accessToken = accessToken
            )
            moshi.adapter(ProviderQueueState::class.java).fromJson(body)
                ?: throw IOException("Invalid queue response.")
        }

    suspend fun providerAction(
        accessToken: String,
        sessionId: String,
        action: String,
        expectedToken: Int,
        data: JSONObject = JSONObject()
    ): ProviderQueueState = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("p_session", sessionId)
            .put("p_action", action)
            .put("p_expected_token", expectedToken)
            .put("p_data", data)
            .toString()
        val body = executeJson(
            method = "POST",
            url = "$baseUrl/rest/v1/rpc/banr_provider_action",
            bodyJson = payload,
            accessToken = accessToken
        )
        moshi.adapter(ProviderQueueState::class.java).fromJson(body)
            ?: throw IOException("Invalid queue action response.")
    }

    private fun parseRemoteAppContent(body: String): RemoteAppContent {
        val rows = JSONArray(body.ifBlank { "[]" })
        var supportEmail: String? = null
        var refundTerms: List<String>? = null
        var helpFaqs: List<FaqItem>? = null
        var privacySections: List<PolicySection>? = null
        var expertAnswers: List<ExpertAnswer>? = null

        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            if (!row.optBoolean("is_published", false)) continue
            val key = row.optString("key")
            val payloadObj = row.optJSONObject("payload")
            when (key) {
                "support_email" -> {
                    supportEmail = payloadObj?.optString("email")?.trim()
                        ?: row.optString("payload").trim().takeIf { it.contains("@") }
                }
                "refund_terms" -> {
                    val arr = payloadObj?.optJSONArray("items") ?: row.optJSONArray("payload")
                    if (arr != null) {
                        refundTerms = (0 until arr.length()).mapNotNull { idx ->
                            arr.optString(idx).trim().takeIf { it.isNotEmpty() }
                        }
                    }
                }
                "help_faqs" -> {
                    val arr = payloadObj?.optJSONArray("items") ?: row.optJSONArray("payload")
                    if (arr != null) {
                        helpFaqs = (0 until arr.length()).mapNotNull { idx ->
                            val item = arr.optJSONObject(idx) ?: return@mapNotNull null
                            val q = item.optString("question").trim()
                            val a = item.optString("answer").trim()
                            if (q.isNotEmpty() && a.isNotEmpty()) FaqItem(q, a) else null
                        }
                    }
                }
                "privacy_sections" -> {
                    val arr = payloadObj?.optJSONArray("items") ?: row.optJSONArray("payload")
                    if (arr != null) {
                        privacySections = (0 until arr.length()).mapNotNull { idx ->
                            val item = arr.optJSONObject(idx) ?: return@mapNotNull null
                            val h = item.optString("heading").trim()
                            val c = item.optString("copy").trim()
                            if (h.isNotEmpty() && c.isNotEmpty()) PolicySection(h, c) else null
                        }
                    }
                }
                "expert_answers" -> {
                    val arr = payloadObj?.optJSONArray("items") ?: row.optJSONArray("payload")
                    if (arr != null) {
                        expertAnswers = (0 until arr.length()).mapNotNull { idx ->
                            val item = arr.optJSONObject(idx) ?: return@mapNotNull null
                            val topic = item.optString("topic").trim()
                            val q = item.optString("question").trim()
                            val a = item.optString("answer").trim()
                            val revObj = item.optJSONObject("review")
                            val review = revObj?.let { r ->
                                ExpertReview(
                                    status = r.optString("status"),
                                    verified = r.optBoolean("verified", false),
                                    name = r.optString("name"),
                                    credential = r.optString("credential"),
                                    date = r.optString("date")
                                )
                            }
                            if (q.isNotEmpty() && a.isNotEmpty() && review?.verified == true) {
                                ExpertAnswer(topic = topic, question = q, answer = a, review = review)
                            } else {
                                null
                            }
                        }
                    }
                }
            }
        }

        return RemoteAppContent(
            supportEmail = supportEmail,
            refundTerms = refundTerms,
            helpFaqs = helpFaqs,
            privacySections = privacySections,
            expertAnswers = expertAnswers
        )
    }

    private fun executeJson(
        method: String,
        url: String,
        bodyJson: String? = null,
        accessToken: String? = null,
        preferHeader: String? = null
    ): String {
        val builder = Request.Builder()
            .url(url)
            .header("apikey", publishableKey)
            .header("Accept", "application/json")
        if (!accessToken.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $accessToken")
        }
        if (!preferHeader.isNullOrBlank()) {
            builder.header("Prefer", preferHeader)
        }
        if (method == "POST") {
            builder.post((bodyJson ?: "{}").toRequestBody(jsonMediaType))
        } else {
            builder.get()
        }
        httpClient.newCall(builder.build()).execute().use { response ->
            val responseText = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = try {
                    val obj = JSONObject(responseText)
                    obj.optString("message").ifBlank {
                        obj.optString("error_description").ifBlank {
                            obj.optString("msg").ifBlank { "Request failed (${response.code})." }
                        }
                    }
                } catch (_: Exception) {
                    "Request failed (${response.code})."
                }
                throw IOException(message)
            }
            return responseText
        }
    }
}
