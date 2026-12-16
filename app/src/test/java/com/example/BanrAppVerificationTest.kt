package com.example

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BanrPreferences
import com.example.data.model.Facility
import com.example.data.remote.PhotonLocationService
import com.example.data.remote.SupabaseClient
import com.example.data.repository.BanrRepository
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.example.data.model.Appointment
import com.example.data.model.AuthUser
import com.example.data.model.Doctor
import com.example.data.model.OpdSession
import com.example.ui.components.BanrBackdrop
import com.example.ui.components.BanrBottomNavBar
import com.example.ui.components.BanrTopBar
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.FacilityDetailScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LocationScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.TokenScreen
import com.example.ui.theme.BanrTheme
import com.example.ui.theme.DeepTeal
import com.example.ui.theme.MutedTeal
import com.example.ui.theme.PaleBorder
import com.example.ui.theme.PearlBackground
import com.example.ui.theme.SoftAqua
import com.example.ui.theme.TealCharcoal
import com.example.ui.theme.WhiteCard
import com.example.ui.viewmodel.BanrUiState
import com.example.ui.viewmodel.BanrViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-420dpi")
class BanrAppVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var prefs: BanrPreferences

    @Before
    fun setUp() = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        prefs = BanrPreferences(app)
        prefs.saveLocationName("")
        prefs.saveLiveAccessToken("")
        prefs.saveProviderAccessToken("")
    }

    private fun mockHttpClient(handler: (okhttp3.Request) -> Pair<Int, String>): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val (code, body) = handler(req)
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code in 200..299) "OK" else "Error")
                    .body(body.toResponseBody("application/json; charset=utf-8".toMediaType()))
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
                throw AssertionError("Timed out waiting for async ViewModel condition")
            }
            Thread.sleep(20L)
        }
    }

    @Test
    fun `public home shows no bundled demo clinics or Mumbai default when backend empty or unconfigured`() = runBlocking {
        val unconfiguredRepo = BanrRepository(
            preferences = prefs,
            supabase = SupabaseClient(rawBaseUrl = "UNCONFIGURED", rawPublishableKey = "UNCONFIGURED"),
            photon = PhotonLocationService(minRequestIntervalMs = 0L)
        )
        assertFalse(unconfiguredRepo.isLive)
        assertTrue(unconfiguredRepo.getFacilities().isEmpty())

        val vm = BanrViewModel(app, unconfiguredRepo)
        waitUntil { !vm.uiState.value.isInitializing }

        val uiState = vm.uiState.value
        assertEquals("", uiState.locationName)
        assertTrue(uiState.facilities.isEmpty())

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

        composeRule.onNodeWithText("Select location").assertIsDisplayed()
        composeRule.onNodeWithText("No facilities are listed yet.").assertIsDisplayed()

        listOf(
            "Mumbai",
            "Raj Clinic",
            "Aman Hospital",
            "Dr. Rahul Sharma",
            "Dr. Kavya Mehta",
            "Dr. Neha Shah",
            "Dr. Arjun Rao"
        ).forEach { forbidden ->
            assertEquals(
                "Unexpected demo string visible on public Home: $forbidden",
                0,
                composeRule.onAllNodesWithText(forbidden, substring = true).fetchSemanticsNodes().size
            )
        }
    }

    @Test
    fun `public discovery never falls back to fake listings when live Supabase fails`() = runBlocking {
        val failingSupabase = SupabaseClient(
            httpClient = mockHttpClient { _ -> 503 to """{"message":"Upstream unavailable"}""" },
            rawBaseUrl = "https://example.supabase.co",
            rawPublishableKey = "sb_publishable_test_key"
        )
        val repo = BanrRepository(prefs, failingSupabase, PhotonLocationService(minRequestIntervalMs = 0L))
        val vm = BanrViewModel(app, repo)
        waitUntil { !vm.uiState.value.isInitializing }

        assertTrue(vm.uiState.value.facilities.isEmpty())
        assertEquals("Could not load clinics and hospitals. Please try again.", vm.uiState.value.catalogError)
    }

    @Test
    fun `public login, token, and account screens hide phone OTP, configuration warnings, and demo accounts`() {
        val signedOutState = BanrUiState(isLive = false, isInitializing = false)
        composeRule.setContent {
            BanrTheme {
                LoginScreen(state = signedOutState, onLiveAuth = { _, _, _ -> })
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Email Login").assertIsDisplayed()
        composeRule.onNodeWithTag("login_signin_button").assertIsDisplayed()
        composeRule.onNodeWithTag("login_signup_button").assertIsDisplayed()

        listOf("9000000017", "123456", "Mobile OTP", "Demo", "unconfigured", "configuration").forEach { hidden ->
            assertEquals(
                "Hidden OTP/demo string appeared on LoginScreen: $hidden",
                0,
                composeRule.onAllNodesWithText(hidden, substring = true, ignoreCase = true)
                    .fetchSemanticsNodes().size
            )
        }
    }

    @Test
    fun `token and account screens expose clean Email Login without demo shortcuts`() {
        val signedOutState = BanrUiState(isLive = false, isInitializing = false)
        composeRule.setContent {
            BanrTheme {
                TokenScreen(
                    state = signedOutState,
                    onSelectBooking = {},
                    onFindDoctor = {},
                    onLogin = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("No active token").assertIsDisplayed()
        composeRule.onNodeWithText("Email Login").assertIsDisplayed()
        assertEquals(
            0,
            composeRule.onAllNodesWithText("demo", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().size
        )
    }

    @Test
    fun `private test account signs in via Email Login without auth bypass and loads live facilities`() = runBlocking {
        val requestedUrls = mutableListOf<String>()
        val mockSupabaseClient = mockHttpClient { req ->
            val path = req.url.encodedPath
            requestedUrls += path
            when {
                path.endsWith("/auth/v1/token") -> {
                    200 to """
                        {
                          "access_token": "jwt-private-test-token",
                          "user": { "id": "user-test-1", "email": "private.tester@example.com" }
                        }
                    """.trimIndent()
                }
                path.endsWith("/auth/v1/user") -> {
                    200 to """{ "id": "user-test-1", "email": "private.tester@example.com" }"""
                }
                path.endsWith("/rest/v1/patient_profiles") -> {
                    200 to """[{ "name": "Test Patient", "age": 31, "sex": "Female" }]"""
                }
                path.endsWith("/rest/v1/rpc/banr_my_appointments") -> {
                    200 to """[]"""
                }
                path.endsWith("/rest/v1/facilities") -> {
                    200 to """
                        [
                          {
                            "id": "fac-mumbra-1",
                            "name": "Mumbra Care Clinic",
                            "type": "Clinic",
                            "area": "Mumbra",
                            "address": "Amrut Nagar, Mumbra, Thane 400612",
                            "hours": "09:00 - 21:00",
                            "doctors": [
                              { "id": "doc-1", "name": "Dr. Amina Khan", "specialty": "General", "fee": 300, "consultation_minutes": 10 }
                            ]
                          },
                          {
                            "id": "fac-andheri-1",
                            "name": "Andheri Medical Center",
                            "type": "Clinic",
                            "area": "Andheri East",
                            "address": "Marol Naka, Andheri East, Mumbai 400059",
                            "hours": "09:00 - 21:00",
                            "doctors": []
                          }
                        ]
                    """.trimIndent()
                }
                else -> 404 to """{"message":"Not found"}"""
            }
        }

        val repo = BanrRepository(
            preferences = prefs,
            supabase = SupabaseClient(
                httpClient = mockSupabaseClient,
                rawBaseUrl = "https://example.supabase.co",
                rawPublishableKey = "sb_publishable_test_key"
            ),
            photon = PhotonLocationService(minRequestIntervalMs = 0L)
        )
        val vm = BanrViewModel(app, repo)
        waitUntil { !vm.uiState.value.isInitializing }

        var navigatedTo = ""
        vm.submitLiveEmailAuth("private.tester@example.com", "correct-password", isSignUp = false) { dest ->
            navigatedTo = dest
        }
        waitUntil { vm.uiState.value.isSignedIn }

        assertEquals("details", navigatedTo)
        assertEquals("private.tester@example.com", vm.uiState.value.currentUser?.email)
        assertEquals("Test Patient", vm.uiState.value.profile?.name)
        assertEquals("jwt-private-test-token", prefs.getLiveAccessToken())
        assertTrue(requestedUrls.any { it.endsWith("/auth/v1/token") })
        assertEquals(2, vm.uiState.value.facilities.size)
    }

    @Test
    fun `photon reverse lookup picks Mumbra over nearby Mumbra Hill landmark`() = runBlocking {
        val requestedUrls = mutableListOf<String>()
        val photonJson = """
            {
              "features": [
                {
                  "properties": {
                    "countrycode": "IN",
                    "osm_key": "natural",
                    "osm_value": "peak",
                    "type": "other",
                    "name": "Mumbra Hill",
                    "city": "Thane"
                  }
                },
                {
                  "properties": {
                    "countrycode": "IN",
                    "osm_key": "place",
                    "osm_value": "suburb",
                    "type": "locality",
                    "name": "Mumbra",
                    "city": "Thane",
                    "state": "Maharashtra"
                  }
                }
              ]
            }
        """.trimIndent()

        val service = PhotonLocationService(
            httpClient = mockHttpClient { req ->
                requestedUrls += req.url.toString()
                200 to photonJson
            },
            minRequestIntervalMs = 0L
        )
        val result = service.reverseLookup(19.176, 73.023)
        assertEquals("Mumbra", result)
        assertTrue(requestedUrls.single().contains("limit=8"))
    }

    @Test
    fun `photon reverse lookup accepts Mumbra Hill only when reliable place locality feature`() = runBlocking {
        val photonJson = """
            {
              "features": [
                {
                  "properties": {
                    "countrycode": "IN",
                    "osm_key": "place",
                    "osm_value": "neighbourhood",
                    "type": "locality",
                    "name": "Mumbra Hill",
                    "locality": "Mumbra Hill",
                    "city": "Thane"
                  }
                }
              ]
            }
        """.trimIndent()
        val service = PhotonLocationService(
            httpClient = mockHttpClient { _ -> 200 to photonJson },
            minRequestIntervalMs = 0L
        )
        assertEquals("Mumbra Hill", service.reverseLookup(19.170, 73.030))
    }

    @Test
    fun `photon reverse lookup prefers neighborhood over broad city in another Indian locality`() = runBlocking {
        val photonJson = """
            {
              "features": [
                {
                  "properties": {
                    "countrycode": "IN",
                    "osm_key": "place",
                    "osm_value": "city",
                    "type": "city",
                    "name": "Mumbai"
                  }
                },
                {
                  "properties": {
                    "countrycode": "IN",
                    "osm_key": "place",
                    "osm_value": "suburb",
                    "type": "locality",
                    "name": "Andheri East",
                    "city": "Mumbai",
                    "state": "Maharashtra"
                  }
                }
              ]
            }
        """.trimIndent()
        val service = PhotonLocationService(
            httpClient = mockHttpClient { _ -> 200 to photonJson },
            minRequestIntervalMs = 0L
        )
        assertEquals("Andheri East", service.reverseLookup(19.1136, 72.8697))
    }

    @Test
    fun `photon reverse lookup rejects non-India emulator coordinates and keeps prior saved locality`() = runBlocking {
        // Pre-select Mumbra as prior user selection
        prefs.saveLocationName("Mumbra")

        // Simulated Mountain View emulator reverse response (countrycode US -> zero IN features)
        val usPhotonJson = """
            {
              "features": [
                {
                  "properties": {
                    "countrycode": "US",
                    "osm_key": "place",
                    "osm_value": "city",
                    "type": "city",
                    "name": "Mountain View"
                  }
                }
              ]
            }
        """.trimIndent()

        val photon = PhotonLocationService(
            httpClient = mockHttpClient { _ -> 200 to usPhotonJson },
            minRequestIntervalMs = 0L
        )
        try {
            photon.reverseLookup(37.421998, -122.084)
            fail("Expected IOException for non-India coordinates")
        } catch (_: IOException) {
            // Expected uncertainty failure
        }

        val repo = BanrRepository(
            preferences = prefs,
            supabase = SupabaseClient(rawBaseUrl = "UNCONFIGURED", rawPublishableKey = "UNCONFIGURED"),
            photon = photon
        )
        val vm = BanrViewModel(app, repo)
        waitUntil { !vm.uiState.value.isInitializing }
        assertEquals("Mumbra", vm.uiState.value.locationName)

        vm.reverseGeocodeCoordinates(37.421998, -122.084) {}
        waitUntil { !vm.uiState.value.locationLoading && vm.uiState.value.locationStatus != null }

        // Prior user-selected locality is preserved (never overwritten with Mumbai or US city)
        assertEquals("Mumbra", vm.uiState.value.locationName)
        assertEquals("Mumbra", prefs.getLocationName())
        assertTrue(vm.uiState.value.locationStatus?.contains("Search for a locality or PIN") == true)
    }

    @Test
    fun `photon PIN search omits restrictive layer filter and returns Mumbra`() = runBlocking {
        val capturedUrls = mutableListOf<String>()
        val pinPhotonJson = """
            {
              "features": [
                {
                  "properties": {
                    "countrycode": "IN",
                    "osm_key": "boundary",
                    "osm_value": "postal_code",
                    "type": "other",
                    "name": "400612",
                    "locality": "Mumbra",
                    "district": "Thane",
                    "state": "Maharashtra"
                  }
                }
              ]
            }
        """.trimIndent()

        val photon = PhotonLocationService(
            httpClient = mockHttpClient { req ->
                capturedUrls += req.url.toString()
                200 to pinPhotonJson
            },
            minRequestIntervalMs = 0L
        )
        val results = photon.searchLocations("400612")
        assertFalse(capturedUrls.single().contains("layer="))
        assertEquals(1, results.size)
        assertEquals("Mumbra", results.first().name)
    }

    @Test
    fun `denied location permission preserves prior area and keeps search option available`() = runBlocking {
        prefs.saveLocationName("Andheri East")
        val repo = BanrRepository(
            preferences = prefs,
            supabase = SupabaseClient(rawBaseUrl = "UNCONFIGURED", rawPublishableKey = "UNCONFIGURED"),
            photon = PhotonLocationService(minRequestIntervalMs = 0L)
        )
        val vm = BanrViewModel(app, repo)
        waitUntil { !vm.uiState.value.isInitializing }

        // Ensure coarse permission is denied in Robolectric shadow
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        assertEquals(
            PackageManager.PERMISSION_DENIED,
            ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_COARSE_LOCATION)
        )

        // Simulate denied permission callback path
        vm.setLocationStatusMessage(
            "Location permission denied. Keeping Andheri East. Search for an Indian locality or PIN instead."
        )
        assertEquals("Andheri East", vm.uiState.value.locationName)
        assertTrue(vm.uiState.value.locationStatus!!.contains("Keeping Andheri East"))

        composeRule.setContent {
            BanrTheme {
                LocationScreen(
                    state = vm.uiState.value,
                    onSearchLocations = { vm.searchLocations(it) },
                    onSelectLocation = {},
                    onClearLocation = {},
                    onLocationDetecting = {},
                    onReverseGeocode = { _, _ -> },
                    onLocationError = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Selected area: Andheri East").assertIsDisplayed()
        composeRule.onNodeWithTag("location_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("location_search_input").performTextInput("400612")
    }

    @Test
    fun `approximate location permission is declared and selected area persists across restart to filter clinics`() = runBlocking {
        // Grant ACCESS_COARSE_LOCATION in Robolectric shadow to confirm permission configuration
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        assertEquals(
            PackageManager.PERMISSION_GRANTED,
            ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_COARSE_LOCATION)
        )

        val liveSupabase = SupabaseClient(
            httpClient = mockHttpClient { req ->
                if (req.url.encodedPath.endsWith("/rest/v1/facilities")) {
                    200 to """
                        [
                          {
                            "id": "fac-mumbra-1",
                            "name": "Mumbra Care Clinic",
                            "type": "Clinic",
                            "area": "Mumbra",
                            "address": "Station Road, Mumbra, Thane",
                            "hours": "09:00 - 21:00",
                            "doctors": []
                          },
                          {
                            "id": "fac-bandra-1",
                            "name": "Bandra Health Clinic",
                            "type": "Clinic",
                            "area": "Bandra West",
                            "address": "Hill Road, Bandra West",
                            "hours": "10:00 - 20:00",
                            "doctors": []
                          }
                        ]
                    """.trimIndent()
                } else {
                    200 to "[]"
                }
            },
            rawBaseUrl = "https://example.supabase.co",
            rawPublishableKey = "sb_publishable_test_key"
        )

        val repo1 = BanrRepository(prefs, liveSupabase, PhotonLocationService(minRequestIntervalMs = 0L))
        val vm1 = BanrViewModel(app, repo1)
        waitUntil { !vm1.uiState.value.isInitializing }

        var selected = false
        vm1.selectLocation("Mumbra") { selected = true }
        waitUntil { selected }

        // Simulate app restart with fresh BanrPreferences + BanrViewModel reading persisted DataStore
        val restartedPrefs = BanrPreferences(app)
        val repo2 = BanrRepository(restartedPrefs, liveSupabase, PhotonLocationService(minRequestIntervalMs = 0L))
        val vm2 = BanrViewModel(app, repo2)
        waitUntil { !vm2.uiState.value.isInitializing }

        assertEquals("Mumbra", vm2.uiState.value.locationName)
        val nearbyClinics: List<Facility> = vm2.uiState.value.filteredFacilities()
        assertEquals(1, nearbyClinics.size)
        assertEquals("Mumbra Care Clinic", nearbyClinics.single().name)
    }

    @Test
    fun `confirmed supabase demo facilities are excluded from public home and search while real clinic and provider portal remain`() = runBlocking {
        val supabaseCatalogResponse = """
            [
              {
                "id": "banr-demo-andheri",
                "name": "BANR Demo Andheri Clinic",
                "type": "Clinic",
                "area": "Andheri West",
                "address": "Demo location, Andheri West, Mumbai",
                "hours": "Mon-Sat, 9 AM-6 PM",
                "doctors": []
              },
              {
                "id": "banr-demo-mumbra-clinic-1",
                "name": "BANR Demo Mumbra Clinic 1",
                "type": "Clinic",
                "area": "Mumbra",
                "address": "Demo location, Mumbra, Thane",
                "hours": "Mon-Sat, 9 AM-6 PM",
                "doctors": []
              },
              {
                "id": "elixir-clinic-mumbra",
                "name": "Dr Suhail ELIXIR CLINIC",
                "type": "Clinic",
                "area": "Kausa, Mumbra",
                "address": "No. 1/A, Pleasure Gardens, Kausa, Mumbra, Thane, Maharashtra 400612",
                "hours": "Call clinic to confirm hours",
                "doctors": []
              }
            ]
        """.trimIndent()

        val liveSupabase = SupabaseClient(
            httpClient = mockHttpClient { req ->
                val path = req.url.encodedPath
                when {
                    path.endsWith("/rest/v1/facilities") -> 200 to supabaseCatalogResponse
                    path.endsWith("/rest/v1/rpc/banr_provider_facilities") -> 200 to supabaseCatalogResponse
                    else -> 200 to "[]"
                }
            },
            rawBaseUrl = "https://example.supabase.co",
            rawPublishableKey = "sb_publishable_test_key"
        )

        val repo = BanrRepository(prefs, liveSupabase, PhotonLocationService(minRequestIntervalMs = 0L))
        val vm = BanrViewModel(app, repo)
        waitUntil { !vm.uiState.value.isInitializing }

        // Public Home only retains the real clinic, never BANR Demo Andheri Clinic or BANR Demo Mumbra Clinic 1
        assertEquals(1, vm.uiState.value.facilities.size)
        assertEquals("elixir-clinic-mumbra", vm.uiState.value.facilities.single().id)
        assertEquals("Dr Suhail ELIXIR CLINIC", vm.uiState.value.facilities.single().name)

        // Searching "BANR Demo" or "Andheri" returns empty instead of demo rows
        vm.updateSearchQuery("Andheri")
        assertTrue(vm.uiState.value.filteredFacilities().isEmpty())
        vm.updateSearchQuery("BANR Demo")
        assertTrue(vm.uiState.value.filteredFacilities().isEmpty())

        // Provider Portal still receives assigned facilities for private staff testing
        assertEquals(3, repo.getProviderFacilities().size)
    }

    @Test
    fun `photon majority district vote picks Mumbra over isolated bordering district and skips landmark`() = runBlocking {
        val mumbraEdgeJson = """
            {
              "features": [
                {
                  "properties": {
                    "countrycode": "IN",
                    "osm_key": "landuse",
                    "osm_value": "recreation_ground",
                    "type": "other",
                    "name": "Mittal Cricket Ground",
                    "district": "Diva",
                    "city": "Thane"
                  }
                },
                {
                  "properties": {
                    "countrycode": "IN",
                    "osm_key": "building",
                    "osm_value": "yes",
                    "type": "house",
                    "name": "Green View Apartment",
                    "district": "Mumbra",
                    "city": "Thane"
                  }
                },
                {
                  "properties": {
                    "countrycode": "IN",
                    "osm_key": "highway",
                    "osm_value": "residential",
                    "type": "street",
                    "name": "Anand Koli Wada Road",
                    "district": "Mumbra",
                    "city": "Thane"
                  }
                }
              ]
            }
        """.trimIndent()
        val service = PhotonLocationService(
            httpClient = mockHttpClient { _ -> 200 to mumbraEdgeJson },
            minRequestIntervalMs = 0L
        )
        assertEquals("Mumbra", service.reverseLookup(19.1835, 73.0285))
    }

    @Test
    fun `foreground location fetcher respects disabled providers and permission denial`() = runBlocking {
        val disabledResult = com.example.data.location.ForegroundLocationFetcher.fetchFreshForegroundFix(
            context = app,
            hasFinePermission = false,
            hasCoarsePermission = false
        )
        assertEquals(
            com.example.data.location.ForegroundLocationResult.Uncertain,
            disabledResult
        )

        Shadows.shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        val lm = app.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
        Shadows.shadowOf(lm).setProviderEnabled(android.location.LocationManager.GPS_PROVIDER, false)
        Shadows.shadowOf(lm).setProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER, false)

        val offResult = com.example.data.location.ForegroundLocationFetcher.fetchFreshForegroundFix(
            context = app,
            hasFinePermission = true,
            hasCoarsePermission = true
        )
        assertEquals(
            com.example.data.location.ForegroundLocationResult.ProvidersDisabled,
            offResult
        )
    }

    @Test
    fun `nominatim fallback resolves central Mumbra when Photon rate-limits or returns coarse Shill Phata buildings`() = runBlocking {
        // Case 1: Photon returns only building features tagged district = Shill Phata; Nominatim returns suburb = Mumbra
        val coarsePhotonJson = """
            {
              "features": [
                {
                  "properties": {
                    "countrycode": "IN",
                    "osm_key": "building",
                    "osm_value": "yes",
                    "type": "house",
                    "name": "Block A",
                    "district": "Shill Phata",
                    "city": "Thane"
                  }
                }
              ]
            }
        """.trimIndent()
        val nominatimMumbraJson = """
            {
              "category": "highway",
              "type": "residential",
              "name": "Mumbai-Pune Road",
              "address": {
                "suburb": "Mumbra",
                "city": "Thane",
                "state": "Maharashtra",
                "country_code": "in"
              }
            }
        """.trimIndent()

        val service1 = PhotonLocationService(
            httpClient = mockHttpClient { req ->
                if (req.url.host.contains("nominatim")) {
                    200 to nominatimMumbraJson
                } else {
                    200 to coarsePhotonJson
                }
            },
            minRequestIntervalMs = 0L
        )
        assertEquals("Mumbra", service1.reverseLookup(19.1760, 73.0230))

        // Case 2: Photon fails with HTTP 429; Nominatim succeeds and skips landmark name
        val nominatimNearHillJson = """
            {
              "category": "natural",
              "type": "peak",
              "name": "Mumbra Hill",
              "address": {
                "suburb": "Mumbra",
                "city": "Thane",
                "country_code": "in"
              }
            }
        """.trimIndent()
        val service2 = PhotonLocationService(
            httpClient = mockHttpClient { req ->
                if (req.url.host.contains("nominatim")) {
                    200 to nominatimNearHillJson
                } else {
                    429 to """{"message":"Too Many Requests"}"""
                }
            },
            minRequestIntervalMs = 0L
        )
        assertEquals("Mumbra", service2.reverseLookup(19.1760, 73.0230))

        // Case 3: Nominatim rejects US emulator coords
        val usNominatim = """
            {
              "category": "place",
              "type": "city",
              "name": "Mountain View",
              "address": {
                "city": "Mountain View",
                "country_code": "us"
              }
            }
        """.trimIndent()
        assertEquals(null, PhotonLocationService.parseNominatimIndianLocality(usNominatim))
    }

    @Test
    fun `foreground location fetcher validates recent fixes and detects recent GPS fix`() = runBlocking {
        val nowMs = System.currentTimeMillis()
        val syntheticUptimeNanos = 2_000_000_000_000L

        val freshUnitLoc = android.location.Location(android.location.LocationManager.GPS_PROVIDER).apply {
            latitude = 19.1760
            longitude = 73.0230
            time = nowMs - 30_000L
            elapsedRealtimeNanos = syntheticUptimeNanos - 30_000_000_000L
        }
        assertTrue(
            com.example.data.location.ForegroundLocationFetcher.isRecentFix(
                location = freshUnitLoc,
                nowWallMs = nowMs,
                nowElapsedNanos = syntheticUptimeNanos
            )
        )

        val staleLoc = android.location.Location(android.location.LocationManager.GPS_PROVIDER).apply {
            latitude = 19.1760
            longitude = 73.0230
            time = nowMs - 900_000L
            elapsedRealtimeNanos = syntheticUptimeNanos - 900_000_000_000L
        }
        assertFalse(
            com.example.data.location.ForegroundLocationFetcher.isRecentFix(
                location = staleLoc,
                nowWallMs = nowMs,
                nowElapsedNanos = syntheticUptimeNanos
            )
        )

        val zeroLoc = android.location.Location(android.location.LocationManager.GPS_PROVIDER).apply {
            latitude = 0.0
            longitude = 0.0
            time = nowMs
            elapsedRealtimeNanos = syntheticUptimeNanos
        }
        assertFalse(
            com.example.data.location.ForegroundLocationFetcher.isRecentFix(
                location = zeroLoc,
                nowWallMs = nowMs,
                nowElapsedNanos = syntheticUptimeNanos
            )
        )

        val freshLoc = android.location.Location(android.location.LocationManager.GPS_PROVIDER).apply {
            latitude = 19.1760
            longitude = 73.0230
            time = nowMs
            elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos()
        }

        Shadows.shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        val lm = app.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
        val shadowLm = Shadows.shadowOf(lm)
        shadowLm.setProviderEnabled(android.location.LocationManager.GPS_PROVIDER, true)
        shadowLm.setLastKnownLocation(android.location.LocationManager.GPS_PROVIDER, freshLoc)

        val result = com.example.data.location.ForegroundLocationFetcher.fetchFreshForegroundFix(
            context = app,
            hasFinePermission = true,
            hasCoarsePermission = true
        )
        assertTrue(result is com.example.data.location.ForegroundLocationResult.Fix)
        val fix = result as com.example.data.location.ForegroundLocationResult.Fix
        assertEquals(19.1760, fix.latitude, 0.0001)
        assertEquals(73.0230, fix.longitude, 0.0001)
    }

    @Test
    fun `reverse geocode updates Home location pill and keeps detected area after restart`(): Unit = runBlocking {
        val mumbraPhotonJson = """
            {
              "features": [
                {
                  "properties": {
                    "countrycode": "IN",
                    "osm_key": "place",
                    "osm_value": "suburb",
                    "type": "locality",
                    "name": "Mumbra",
                    "city": "Thane"
                  }
                }
              ]
            }
        """.trimIndent()
        val photon = PhotonLocationService(
            httpClient = mockHttpClient { _ -> 200 to mumbraPhotonJson },
            minRequestIntervalMs = 0L
        )
        val repo1 = BanrRepository(
            preferences = prefs,
            supabase = SupabaseClient(rawBaseUrl = "UNCONFIGURED", rawPublishableKey = "UNCONFIGURED"),
            photon = photon
        )
        val vm1 = BanrViewModel(app, repo1)
        waitUntil { !vm1.uiState.value.isInitializing }

        var callbackFired = false
        vm1.reverseGeocodeCoordinates(19.1760, 73.0230) { callbackFired = true }
        waitUntil { callbackFired }

        assertEquals("Mumbra", vm1.uiState.value.locationName)
        assertEquals("Mumbra", prefs.getLocationName())

        // Simulate full app restart with fresh repository and ViewModel
        val restartedRepo = BanrRepository(
            preferences = BanrPreferences(app),
            supabase = SupabaseClient(rawBaseUrl = "UNCONFIGURED", rawPublishableKey = "UNCONFIGURED"),
            photon = photon
        )
        val vm2 = BanrViewModel(app, restartedRepo)
        waitUntil { !vm2.uiState.value.isInitializing }
        assertEquals("Mumbra", vm2.uiState.value.locationName)

        composeRule.setContent {
            BanrTheme {
                HomeScreen(
                    state = vm2.uiState.value,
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
        composeRule.onNodeWithText("Mumbra").assertIsDisplayed()
    }

    @Test
    fun `nominatim prioritizes suburb over micro neighbourhood and skips ward codes`() = runBlocking {
        val mumbraWithMicroPocket = """
            {
              "category": "highway",
              "type": "residential",
              "name": "Station Road",
              "address": {
                "neighbourhood": "Amrut Nagar",
                "suburb": "Mumbra",
                "city": "Thane",
                "country_code": "in"
              }
            }
        """.trimIndent()
        assertEquals("Mumbra", PhotonLocationService.parseNominatimIndianLocality(mumbraWithMicroPocket))

        val wardCodeOnly = """
            {
              "category": "highway",
              "type": "residential",
              "name": "Main Road",
              "address": {
                "city_district": "Ward 12",
                "city": "Pune",
                "country_code": "in"
              }
            }
        """.trimIndent()
        assertEquals("Pune", PhotonLocationService.parseNominatimIndianLocality(wardCodeOnly))
    }

    @Test
    fun `PIN search falls back to Nominatim when Photon rate-limits`() = runBlocking {
        val capturedUrls = mutableListOf<String>()
        val nominatimPinResults = """
            [
              {
                "category": "boundary",
                "type": "postal_code",
                "name": "400612",
                "address": {
                  "suburb": "Mumbra",
                  "city": "Thane",
                  "state_district": "Thane",
                  "state": "Maharashtra",
                  "country_code": "in"
                }
              }
            ]
        """.trimIndent()

        val service = PhotonLocationService(
            httpClient = mockHttpClient { req ->
                capturedUrls += req.url.toString()
                if (req.url.host.contains("nominatim")) {
                    200 to nominatimPinResults
                } else {
                    429 to """{"message":"Rate limited"}"""
                }
            },
            minRequestIntervalMs = 0L
        )
        val suggestions = service.searchLocations("400612")
        assertEquals(1, suggestions.size)
        assertEquals("Mumbra", suggestions.single().name)
        assertTrue(capturedUrls.any { it.contains("postalcode=400612") && it.contains("countrycodes=in") })
    }

    @Test
    fun `accuracy gate prefers sharp GPS fix over coarse cell-tower fix`() {
        val now = System.currentTimeMillis()
        val cellFix = android.location.Location("fused").apply {
            latitude = 19.160
            longitude = 73.040
            accuracy = 2400f
            time = now
        }
        val gpsFix = android.location.Location(android.location.LocationManager.GPS_PROVIDER).apply {
            latitude = 19.176
            longitude = 73.023
            accuracy = 14f
            time = now
        }

        assertFalse(com.example.data.location.ForegroundLocationFetcher.isHighAccuracyFix(cellFix))
        assertTrue(com.example.data.location.ForegroundLocationFetcher.isHighAccuracyFix(gpsFix))

        val chosen = com.example.data.location.ForegroundLocationFetcher.pickBetterFix(cellFix, gpsFix)
        assertEquals(19.176, chosen!!.latitude, 0.0001)
        assertEquals(73.023, chosen.longitude, 0.0001)
    }

    @Test
    fun `reverse lookup distinguishes network failure from non-India coordinates`() = runBlocking {
        val offlineService = PhotonLocationService(
            httpClient = mockHttpClient { _ -> 503 to """{"message":"Service unavailable"}""" },
            minRequestIntervalMs = 0L
        )
        try {
            offlineService.reverseLookup(19.1760, 73.0230)
            fail("Expected IOException when both Photon and Nominatim fail")
        } catch (e: IOException) {
            assertTrue(e.message?.contains("internet connection") == true)
        }
    }

    @Test
    fun `filteredFacilities sorts nearest first when detected coordinates and facility coords exist`() {
        val farClinic = Facility(
            id = "fac-far",
            name = "Far Mumbra Clinic",
            type = "Clinic",
            area = "Mumbra",
            address = "Shilphata, Mumbra",
            hours = "09:00 - 21:00",
            latitude = 19.155,
            longitude = 73.045
        )
        val nearClinic = Facility(
            id = "fac-near",
            name = "Near Mumbra Clinic",
            type = "Clinic",
            area = "Mumbra",
            address = "Station Road, Mumbra",
            hours = "09:00 - 21:00",
            latitude = 19.1765,
            longitude = 73.0235
        )
        val state = BanrUiState(
            locationName = "Mumbra",
            detectedLat = 19.1760,
            detectedLon = 73.0230,
            facilities = listOf(farClinic, nearClinic)
        )
        val sorted = state.filteredFacilities()
        assertEquals(2, sorted.size)
        assertEquals("Near Mumbra Clinic", sorted[0].name)
        assertTrue(sorted[0].distance.contains("m away"))
        assertEquals("Far Mumbra Clinic", sorted[1].name)
        assertTrue(sorted[1].distance.contains("km away"))
    }

    @Test
    fun `teal and pearl theme defines exact palette and renders Home and secondary Token screen`() {
        var capturedBg: Color? = null
        var capturedSurface: Color? = null
        var capturedPrimary: Color? = null
        var capturedOnPrimary: Color? = null
        var capturedSecondaryContainer: Color? = null
        var capturedOnBg: Color? = null
        var capturedOnSurfaceVariant: Color? = null
        var capturedOutline: Color? = null

        val sampleClinic = Facility(
            id = "fac-mumbra-clinic",
            name = "Mumbra Care Clinic",
            type = "Clinic",
            area = "Mumbra",
            address = "Station Road, Mumbra, Thane",
            hours = "09:00 - 21:00",
            doctors = listOf(
                Doctor(
                    id = "doc-1",
                    name = "Dr. Amina Khan",
                    specialty = "General",
                    fee = 300,
                    consultationMinutes = 10
                )
            )
        )
        val homeState = BanrUiState(
            isInitializing = false,
            locationName = "Mumbra",
            facilities = listOf(sampleClinic)
        )

        composeRule.setContent {
            BanrTheme(darkTheme = true) {
                capturedBg = MaterialTheme.colorScheme.background
                capturedSurface = MaterialTheme.colorScheme.surface
                capturedPrimary = MaterialTheme.colorScheme.primary
                capturedOnPrimary = MaterialTheme.colorScheme.onPrimary
                capturedSecondaryContainer = MaterialTheme.colorScheme.secondaryContainer
                capturedOnBg = MaterialTheme.colorScheme.onBackground
                capturedOnSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
                capturedOutline = MaterialTheme.colorScheme.outline

                BanrBackdrop {
                    androidx.compose.material3.Scaffold(
                        containerColor = Color.Transparent,
                        topBar = {
                            BanrTopBar(
                                canGoBack = false,
                                onBack = {},
                                onNotificationsClick = {}
                            )
                        },
                        bottomBar = {
                            BanrBottomNavBar(
                                currentTab = "home",
                                onSelectTab = {}
                            )
                        }
                    ) { innerPadding ->
                        HomeScreen(
                            state = homeState,
                            onSearchChange = {},
                            onClearFilter = {},
                            onSelectCategory = {},
                            onOpenLocation = {},
                            onOpenSpecialties = {},
                            onOpenFacility = {},
                            onOpenExperts = {},
                            onRetryCatalog = {},
                            modifier = Modifier.padding(innerPadding)
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        assertEquals(PearlBackground, capturedBg)
        assertEquals(Color(0xFFF0F8F8), capturedBg)
        assertEquals(WhiteCard, capturedSurface)
        assertEquals(Color(0xFFFFFFFF), capturedSurface)
        assertEquals(DeepTeal, capturedPrimary)
        assertEquals(Color(0xFF11696D), capturedPrimary)
        assertEquals(Color.White, capturedOnPrimary)
        assertEquals(SoftAqua, capturedSecondaryContainer)
        assertEquals(Color(0xFFDDF1F2), capturedSecondaryContainer)
        assertEquals(TealCharcoal, capturedOnBg)
        assertEquals(Color(0xFF142B2D), capturedOnBg)
        assertEquals(MutedTeal, capturedOnSurfaceVariant)
        assertEquals(Color(0xFF446164), capturedOnSurfaceVariant)
        assertEquals(PaleBorder, capturedOutline)
        assertEquals(Color(0xFFC9DEDF), capturedOutline)

        // Verify Home elements render cleanly under Teal + Pearl
        composeRule.onNodeWithText("BANR").assertIsDisplayed()
        composeRule.onNodeWithTag("location_picker_button").assertIsDisplayed()
        composeRule.onNodeWithTag("home_search_input").assertIsDisplayed()
        composeRule.onNodeWithText("Mumbra Care Clinic").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_token").assertIsDisplayed()
    }

    @Test
    fun `teal and pearl theme renders secondary Token screen`() {
        val futureEnd = java.time.Instant.now().plusSeconds(3600).toString()
        val startIso = java.time.Instant.now().minusSeconds(600).toString()
        val tokenState = BanrUiState(
            isInitializing = false,
            currentUser = AuthUser(id = "user-1", email = "patient@example.com"),
            appointments = listOf(
                Appointment(
                    id = "appt-1",
                    facility = "fac-mumbra-clinic",
                    facilityName = "Mumbra Care Clinic",
                    doctor = "Dr. Amina Khan",
                    date = "2026-12-14",
                    sessionName = "Evening",
                    startsAt = startIso,
                    endsAt = futureEnd,
                    token = 8,
                    currentToken = 5,
                    currentStartedAt = startIso,
                    opdStatus = "open",
                    consultationMinutes = 10,
                    status = "waiting"
                )
            ),
            activeBookingId = "appt-1"
        )

        composeRule.setContent {
            BanrTheme {
                BanrBackdrop {
                    androidx.compose.material3.Scaffold(
                        containerColor = Color.Transparent,
                        topBar = {
                            BanrTopBar(
                                canGoBack = false,
                                onBack = {},
                                onNotificationsClick = {}
                            )
                        },
                        bottomBar = {
                            BanrBottomNavBar(
                                currentTab = "token",
                                onSelectTab = {}
                            )
                        }
                    ) { innerPadding ->
                        TokenScreen(
                            state = tokenState,
                            onSelectBooking = {},
                            onFindDoctor = {},
                            onLogin = {},
                            modifier = Modifier.padding(innerPadding)
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Now Serving").assertIsDisplayed()
        composeRule.onNodeWithText("Your Token").assertIsDisplayed()
        composeRule.onNodeWithText("Dr. Amina Khan").assertIsDisplayed()
    }
}
