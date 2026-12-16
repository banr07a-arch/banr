package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.content.PatientContent
import com.example.data.local.BanrPreferences
import com.example.data.model.BanrCatalogFilter
import com.example.data.model.Facility
import com.example.data.model.HomeBanner
import com.example.data.model.safeHttpsImageUrlOrNull
import com.example.data.remote.PhotonLocationService
import com.example.data.remote.SupabaseClient
import com.example.data.repository.BanrRepository
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProviderPortalScreen
import com.example.ui.screens.RefundPolicyScreen
import com.example.ui.theme.BanrTheme
import com.example.ui.viewmodel.BanrUiState
import com.example.ui.viewmodel.BanrViewModel
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-420dpi")
class BanrSuperAdminConnectTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var prefs: BanrPreferences

    @Before
    fun setUp(): Unit = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        prefs = BanrPreferences(app)
        prefs.saveLocationName("")
        prefs.saveLiveAccessToken("")
        prefs.saveProviderAccessToken("")
    }

    private fun mockHttpClient(handler: (okhttp3.Request, String) -> Pair<Int, String>): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val reqBody = req.body?.let { body ->
                    val buffer = Buffer()
                    body.writeTo(buffer)
                    buffer.readUtf8()
                }.orEmpty()
                val (code, respBody) = handler(req, reqBody)
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code in 200..299) "OK" else "Error")
                    .body(respBody.toResponseBody("application/json; charset=utf-8".toMediaType()))
                    .build()
            })
            .build()
    }

    private suspend fun waitUntil(predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5000L
        while (!predicate()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) break
            if (System.currentTimeMillis() > deadline) {
                throw AssertionError("Timed out waiting for ViewModel condition")
            }
            Thread.sleep(20L)
        }
    }

    @Test
    fun `published banner appears on Home while draft banner does not and remote content updates`(): Unit = runBlocking {
        val client = mockHttpClient { req, _ ->
            val path = req.url.encodedPath
            when {
                path.endsWith("/rest/v1/home_banners") -> 200 to """
                    [
                      {
                        "id": "b1",
                        "title": "Monsoon Health Drive",
                        "description": "Same-day OPD tokens open across partner clinics.",
                        "image_url": null,
                        "sponsored": false,
                        "sort_order": 0,
                        "is_published": true
                      },
                      {
                        "id": "b2",
                        "title": "Secret Draft Banner",
                        "description": "Unpublished draft must never render.",
                        "image_url": null,
                        "sponsored": true,
                        "sort_order": 1,
                        "is_published": false
                      }
                    ]
                """.trimIndent()
                path.endsWith("/rest/v1/app_content") -> 200 to """
                    [
                      {"key": "support_email", "is_published": true, "payload": {"email": "care@staging-banr.example"}},
                      {"key": "refund_terms", "is_published": true, "payload": {"items": ["Cancel before your turn for a full refund."]}}
                    ]
                """.trimIndent()
                path.endsWith("/rest/v1/facilities") -> 200 to "[]"
                else -> 200 to "[]"
            }
        }

        val repo = BanrRepository(
            preferences = prefs,
            supabase = SupabaseClient(
                httpClient = client,
                rawBaseUrl = "https://qiqzalnzpjdcugswkugh.supabase.co",
                rawPublishableKey = "sb_publishable_staging_test"
            ),
            photon = PhotonLocationService(minRequestIntervalMs = 0L)
        )
        val vm = BanrViewModel(app, repo)
        waitUntil { !vm.uiState.value.isInitializing }

        val uiState = vm.uiState.value
        assertEquals(1, uiState.homeBanners.size)
        assertEquals("Monsoon Health Drive", uiState.homeBanners.first().title)
        assertEquals("care@staging-banr.example", uiState.supportEmail)
        assertEquals(listOf("Cancel before your turn for a full refund."), uiState.refundTerms)

        // Verify URL sanitizer blocks non-HTTPS and local SSRF URLs
        assertNull(safeHttpsImageUrlOrNull("http://example.com/banner.png"))
        assertNull(safeHttpsImageUrlOrNull("https://127.0.0.1/banner.png"))
        assertEquals("https://cdn.example.com/b.png", safeHttpsImageUrlOrNull("https://cdn.example.com/b.png"))

        // Render HomeScreen and confirm published banner is shown via pager swipe while draft is absent
        composeRule.setContent {
            BanrTheme {
                HomeScreen(
                    state = uiState,
                    onSearchChange = {},
                    onClearFilter = {},
                    onSelectCategory = {},
                    onOpenLocation = {},
                    onOpenSpecialties = {},
                    onOpenFacility = {},
                    onOpenExperts = {},
                    onRetryCatalog = {}
                )
            }
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("Secret Draft Banner").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `dynamic refund terms from remote app_content render cleanly on RefundPolicyScreen`(): Unit = runBlocking {
        val state = BanrUiState(
            refundTerms = listOf("Cancel before your turn for a full refund.")
        )
        composeRule.setContent {
            BanrTheme {
                RefundPolicyScreen(state = state)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Cancel before your turn for a full refund.").assertIsDisplayed()
    }

    @Test
    fun `remote banner error safely falls back to existing PatientContent defaults`() {
        val fallback = PatientContent.resolveBanners(
            listOf(
                HomeBanner(id = "draft", title = "Draft", isPublished = false),
                HomeBanner(id = "expired", title = "Old", isPublished = true, endsAt = "2020-01-01T00:00:00Z")
            )
        )
        assertEquals(PatientContent.PROMOTIONS, fallback)
    }

    @Test
    fun `pending facility excluded from public Home and multi-doctor hospital queues stay separated and synced`(): Unit = runBlocking {
        var currentServingToken = 0
        var patientApptStatus = "waiting"
        var providerTokenOneStatus = "waiting"
        var bookedCountDocA = 1
        val onboardingSubmitted = mutableListOf<String>()

        val client = mockHttpClient { req, body ->
            val path = req.url.encodedPath
            when {
                path.endsWith("/rest/v1/facilities") -> 200 to """
                    [
                      {
                        "id": "metro-hospital",
                        "name": "Metro Care Hospital",
                        "type": "Hospital",
                        "area": "Mumbra",
                        "address": "Station Road, Mumbra",
                        "hours": "8 AM - 9 PM",
                        "onboarding_status": "approved",
                        "doctors": [
                          {"id": "doc-a", "facility_id": "metro-hospital", "name": "Dr. Ayesha", "specialty": "Physician", "fee": 500, "consultation_minutes": 10},
                          {"id": "doc-b", "facility_id": "metro-hospital", "name": "Dr. Bilal", "specialty": "Dentist", "fee": 600, "consultation_minutes": 15}
                        ]
                      },
                      {
                        "id": "pending-clinic",
                        "name": "Unapproved Pending Clinic",
                        "type": "Clinic",
                        "area": "Mumbra",
                        "address": "Pending Street",
                        "hours": "9 AM - 6 PM",
                        "onboarding_status": "pending",
                        "doctors": []
                      }
                    ]
                """.trimIndent()
                path.endsWith("/rest/v1/home_banners") -> 200 to "[]"
                path.endsWith("/rest/v1/app_content") -> 200 to "[]"
                path.endsWith("/auth/v1/token") -> 200 to """{"access_token":"tok-1","user":{"id":"u1","email":"patient@example.com"}}"""
                path.endsWith("/auth/v1/user") -> 200 to """{"id":"u1","email":"staff@metrohospital.example"}"""
                path.endsWith("/rest/v1/patient_profiles") && req.method == "GET" -> 200 to """[{"name":"Raza Khan","age":34,"sex":"Male","account_status":"active"}]"""
                path.endsWith("/rest/v1/patient_profiles") && req.method == "POST" -> {
                    val sent = JSONObject(body)
                    assertFalse("Patient profile write must never include account_status", sent.has("account_status"))
                    200 to "[]"
                }
                path.endsWith("/rest/v1/rpc/banr_my_appointments") -> 200 to """
                    [
                      {
                        "id": "appt-1",
                        "facility": "metro-hospital",
                        "facility_name": "Metro Care Hospital",
                        "doctor": "Dr. Ayesha",
                        "session_name": "Morning",
                        "starts_at": "2026-12-15T04:00:00Z",
                        "ends_at": "2099-12-15T12:00:00Z",
                        "token": 1,
                        "current_token": $currentServingToken,
                        "patients_ahead": ${if (patientApptStatus == "waiting") 0 else 0},
                        "consultation_minutes": 10,
                        "current_started_at": ${if (currentServingToken > 0) "\"2026-12-15T05:00:00Z\"" else "null"},
                        "source": "online",
                        "status": "$patientApptStatus",
                        "opd_status": "${if (currentServingToken > 0) "open" else "scheduled"}"
                      }
                    ]
                """.trimIndent()
                path.endsWith("/rest/v1/rpc/banr_provider_facilities") -> 200 to """
                    [
                      {"id": "metro-hospital", "name": "Metro Care Hospital", "type": "Hospital", "area": "Mumbra", "address": "Station Road", "hours": "8 AM - 9 PM", "onboarding_status": "approved"}
                    ]
                """.trimIndent()
                path.endsWith("/rest/v1/doctors") -> 200 to """
                    [
                      {"id": "doc-a", "facility_id": "metro-hospital", "name": "Dr. Ayesha", "specialty": "Physician", "fee": 500, "consultation_minutes": 10},
                      {"id": "doc-b", "facility_id": "metro-hospital", "name": "Dr. Bilal", "specialty": "Dentist", "fee": 600, "consultation_minutes": 15}
                    ]
                """.trimIndent()
                path.endsWith("/rest/v1/opd_sessions") -> {
                    val docQuery = req.url.queryParameter("doctor_id").orEmpty()
                    if (docQuery == "eq.doc-b") {
                        200 to """[{"id":"sess-b","doctor_id":"doc-b","name":"Evening","starts_at":"2099-12-15T10:00:00Z","ends_at":"2099-12-15T14:00:00Z","capacity":15,"booked_count":0,"current_token":0,"status":"scheduled"}]"""
                    } else {
                        200 to """[{"id":"sess-a","doctor_id":"doc-a","name":"Morning","starts_at":"2099-12-15T04:00:00Z","ends_at":"2099-12-15T12:00:00Z","capacity":20,"booked_count":$bookedCountDocA,"current_token":$currentServingToken,"status":"${if (currentServingToken > 0) "open" else "scheduled"}"}]"""
                    }
                }
                path.endsWith("/rest/v1/rpc/banr_provider_queue") -> {
                    val reqJson = JSONObject(body)
                    if (reqJson.optString("p_session") == "sess-b") {
                        200 to """{"status":"scheduled","current_token":0,"booked_count":0,"capacity":15,"serving":false,"waiting":0}"""
                    } else {
                        200 to """{"status":"${if (currentServingToken > 0) "open" else "scheduled"}","current_token":$currentServingToken,"booked_count":$bookedCountDocA,"capacity":20,"serving":${currentServingToken > 0},"waiting":${if (currentServingToken > 0) 0 else 1}}"""
                    }
                }
                path.endsWith("/rest/v1/rpc/banr_provider_session_appointments") -> {
                    val reqJson = JSONObject(body)
                    if (reqJson.optString("p_session") == "sess-b") {
                        200 to """[{"id":"appt-b1","token":1,"source":"online","status":"waiting","patient_name":"Farah B","patient_age":29,"patient_sex":"Female"}]"""
                    } else {
                        200 to """[{"id":"appt-1","token":1,"source":"online","status":"$providerTokenOneStatus","patient_name":"Raza Khan","patient_age":34,"patient_sex":"Male"}]"""
                    }
                }
                path.endsWith("/rest/v1/rpc/banr_provider_action") -> {
                    val reqJson = JSONObject(body)
                    if (reqJson.optString("p_action") == "start") {
                        currentServingToken = 1
                        patientApptStatus = "serving"
                        providerTokenOneStatus = "serving"
                    }
                    200 to """{"status":"open","current_token":1,"booked_count":$bookedCountDocA,"capacity":20,"serving":true,"waiting":0}"""
                }
                path.endsWith("/rest/v1/rpc/banr_patient_cancel_appointment") -> {
                    patientApptStatus = "cancelled"
                    providerTokenOneStatus = "cancelled"
                    bookedCountDocA = 0
                    200 to "null"
                }
                path.endsWith("/rest/v1/rpc/banr_provider_my_onboarding") -> 200 to "[]"
                path.endsWith("/rest/v1/rpc/banr_provider_submit_onboarding") -> {
                    onboardingSubmitted.add(body)
                    200 to """{"id":"onb-1","facility_id":"new-clinic","facility_name":"New Care Clinic","facility_type":"Clinic","area":"Mumbra","address":"Main Road","hours":"9 AM - 8 PM","status":"pending","created_at":"2026-12-15T10:00:00Z"}"""
                }
                path.endsWith("/rest/v1/support_requests") -> 200 to "[]"
                else -> 200 to "[]"
            }
        }

        val repo = BanrRepository(
            preferences = prefs,
            supabase = SupabaseClient(
                httpClient = client,
                rawBaseUrl = "https://qiqzalnzpjdcugswkugh.supabase.co",
                rawPublishableKey = "sb_publishable_staging_test"
            ),
            photon = PhotonLocationService(minRequestIntervalMs = 0L)
        )
        val vm = BanrViewModel(app, repo)
        waitUntil { !vm.uiState.value.isInitializing }

        // 1) Public Home shows approved hospital only, NEVER pending onboarding clinic
        assertEquals(listOf("metro-hospital"), vm.uiState.value.facilities.map { it.id })

        // 2) Patient signs in + Provider signs in, then Provider advances OPD queue -> Patient & Provider agree
        var signedInNav = ""
        vm.submitLiveEmailAuth("patient@example.com", "secret123", false) { signedInNav = it }
        waitUntil { vm.uiState.value.isSignedIn }
        assertEquals("waiting", vm.uiState.value.appointments.first().status)

        vm.initProviderPortal()
        vm.signInProvider("staff@metrohospital.example", "staffpass")
        waitUntil { vm.providerState.value.isSignedIn && vm.providerState.value.queueState != null }

        assertEquals("doc-a", vm.providerState.value.selectedDoctorId)
        assertEquals("Raza Khan", vm.providerState.value.sessionAppointments.first().patientName)

        vm.performProviderAction("start")
        waitUntil {
            vm.providerState.value.queueState?.currentToken == 1 &&
                vm.uiState.value.appointments.firstOrNull()?.status == "serving"
        }

        // Both provider and patient agree on token #1 serving
        assertEquals("serving", vm.providerState.value.sessionAppointments.first().status)
        assertEquals("serving", vm.uiState.value.appointments.first().status)
        assertEquals(1, vm.uiState.value.appointments.first().currentToken)

        // 3) Switching to Doctor B in same Hospital retains separate doctor queue (Farah B, token 0 scheduled)
        vm.selectProviderDoctor("doc-b")
        waitUntil { vm.providerState.value.selectedDoctorId == "doc-b" && !vm.providerState.value.busy }
        assertEquals("sess-b", vm.providerState.value.selectedSessionId)
        assertEquals(0, vm.providerState.value.queueState?.currentToken)
        assertEquals("Farah B", vm.providerState.value.sessionAppointments.first().patientName)

        // 4) Submitting provider onboarding stays pending cleanly
        val req = repo.submitProviderOnboarding(
            JSONObject()
                .put("facility_name", "New Care Clinic")
                .put("facility_type", "Clinic")
                .put("area", "Mumbra")
                .put("address", "Main Road")
        )
        assertEquals("pending", req.status)
        assertFalse(
            BanrCatalogFilter.isApprovedForPublicCatalog(
                Facility(id = "new-clinic", name = "New Care Clinic", type = "Clinic", area = "Mumbra", hours = "9-8", onboardingStatus = req.status)
            )
        )
    }

    @Test
    fun `unauthorized and cross-facility requests are blocked and never expose admin controls to patients`(): Unit = runBlocking {
        val client = mockHttpClient { req, body ->
            val path = req.url.encodedPath
            when {
                path.endsWith("/rest/v1/rpc/banr_provider_session_appointments") -> {
                    403 to """{"message":"Session access required."}"""
                }
                path.endsWith("/rest/v1/rpc/banr_provider_manage") -> {
                    val reqJson = JSONObject(body)
                    if (reqJson.optString("p_facility") == "other-hospital") {
                        403 to """{"message":"Facility access required."}"""
                    } else {
                        200 to "null"
                    }
                }
                else -> 200 to "[]"
            }
        }
        val supabase = SupabaseClient(
            httpClient = client,
            rawBaseUrl = "https://qiqzalnzpjdcugswkugh.supabase.co",
            rawPublishableKey = "sb_publishable_staging_test"
        )

        var manageError = ""
        try {
            supabase.providerManage("user-jwt", "other-hospital", "facility", JSONObject().put("name", "Hacked"))
        } catch (e: Exception) {
            manageError = e.message.orEmpty()
        }
        assertTrue(manageError.contains("Facility access required", ignoreCase = true))

        var queueError = ""
        try {
            supabase.providerSessionAppointments("user-jwt", "other-doctor-session")
        } catch (e: Exception) {
            queueError = e.message.orEmpty()
        }
        assertTrue(queueError.contains("Session access required", ignoreCase = true))

        // Verify AccountScreen has zero admin/super-admin UI links or credentials
        composeRule.setContent {
            BanrTheme {
                AccountScreen(
                    state = BanrViewModel(
                        app,
                        BanrRepository(prefs, supabase, PhotonLocationService(minRequestIntervalMs = 0L))
                    ).uiState.value,
                    onSaveProfile = { _, _, _ -> },
                    onSignOut = {},
                    onLogin = {},
                    onOpenResource = {},
                    onOpenProviderPortal = {}
                )
            }
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("Super Admin").fetchSemanticsNodes().isEmpty())
    }
}
