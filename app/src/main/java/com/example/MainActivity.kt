package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.BanrBackdrop
import com.example.ui.components.BanrBottomNavBar
import com.example.ui.components.BanrSideNavRail
import com.example.ui.components.BanrTopBar
import com.example.ui.screens.AboutBanrScreen
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AppointmentsScreen
import com.example.ui.screens.BookingConfirmScreen
import com.example.ui.screens.ExpertQaScreen
import com.example.ui.screens.FacilityDetailScreen
import com.example.ui.screens.HelpCenterScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LocationScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.PatientDetailsScreen
import com.example.ui.screens.PrivacyPolicyScreen
import com.example.ui.screens.ProviderPortalScreen
import com.example.ui.screens.RefundPolicyScreen
import com.example.ui.screens.ScheduleScreen
import com.example.ui.screens.SpecialtiesScreen
import com.example.ui.screens.TokenScreen
import com.example.ui.screens.WalkInScreen
import com.example.ui.theme.BanrTheme
import com.example.ui.viewmodel.BanrViewModel
import kotlinx.coroutines.delay

object BanrRoutes {
    const val HOME = "home"
    const val TOKEN = "token"
    const val APPOINTMENTS = "appointments"
    const val ACCOUNT = "account"
    const val FACILITY = "facility"
    const val SCHEDULE = "schedule"
    const val LOGIN = "login"
    const val DETAILS = "details"
    const val CONFIRM = "confirm"
    const val WALKIN = "walkin"
    const val LOCATION = "location"
    const val SPECIALTIES = "specialties"
    const val NOTIFICATIONS = "notifications"
    const val HELP = "help"
    const val PRIVACY = "privacy"
    const val REFUND = "refund"
    const val ABOUT = "about"
    const val EXPERTS = "experts"
    const val PROVIDER = "provider"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        val deepLinkFacility = extractFacilityFromIntent(intent)
        setContent {
            BanrTheme(darkTheme = false) {
                BanrApp(initialWalkInFacility = deepLinkFacility)
            }
        }
    }

    private fun extractFacilityFromIntent(intent: Intent?): String? {
        val data = intent?.data ?: return null
        return if (data.scheme == "banr" && data.host == "facility") {
            data.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() }
        } else {
            data.getQueryParameter("facility")?.takeIf { it.isNotBlank() }
        }
    }
}

@Composable
fun BanrApp(
    initialWalkInFacility: String? = null,
    viewModel: BanrViewModel = viewModel()
) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val providerState by viewModel.providerState.collectAsStateWithLifecycle()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: BanrRoutes.HOME

    LaunchedEffect(initialWalkInFacility) {
        if (!initialWalkInFacility.isNullOrBlank()) {
            viewModel.openWalkIn(initialWalkInFacility)
            navController.navigate(BanrRoutes.WALKIN) {
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(currentRoute, uiState.isLive, uiState.currentUser) {
        if (uiState.isLive && uiState.currentUser != null &&
            currentRoute in setOf(BanrRoutes.TOKEN, BanrRoutes.APPOINTMENTS, BanrRoutes.WALKIN)
        ) {
            while (true) {
                delay(5000L)
                viewModel.refreshAppointments()
            }
        }
    }

    LaunchedEffect(currentRoute, uiState.isLive, uiState.selectedFacilityId) {
        val facId = uiState.selectedFacilityId
        if (uiState.isLive && currentRoute == BanrRoutes.FACILITY && !facId.isNullOrBlank()) {
            while (true) {
                delay(15000L)
                viewModel.refreshFacilitySessions(facId)
            }
        }
    }

    val topLevelTabs = setOf(BanrRoutes.HOME, BanrRoutes.TOKEN, BanrRoutes.APPOINTMENTS, BanrRoutes.ACCOUNT)
    val activeBottomTab = when (currentRoute) {
        BanrRoutes.TOKEN -> BanrRoutes.TOKEN
        BanrRoutes.APPOINTMENTS -> BanrRoutes.APPOINTMENTS
        BanrRoutes.ACCOUNT, BanrRoutes.HELP, BanrRoutes.PRIVACY, BanrRoutes.REFUND,
        BanrRoutes.ABOUT, BanrRoutes.PROVIDER -> BanrRoutes.ACCOUNT
        else -> BanrRoutes.HOME
    }

    fun navigateTopTab(route: String) {
        navController.navigate(route) {
            popUpTo(BanrRoutes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BanrBackdrop {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 600.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (isWideScreen) {
                    BanrSideNavRail(
                        currentTab = activeBottomTab,
                        onSelectTab = ::navigateTopTab
                    )
                }

                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    topBar = {
                        BanrTopBar(
                            canGoBack = currentRoute !in topLevelTabs,
                            onBack = { navController.popBackStack() },
                            onNotificationsClick = {
                                navController.navigate(BanrRoutes.NOTIFICATIONS) {
                                    launchSingleTop = true
                                }
                            },
                            subtitle = if (currentRoute == BanrRoutes.PROVIDER) {
                                "Provider Portal"
                            } else {
                                "Save Your Time"
                            }
                        )
                    },
                    bottomBar = {
                        if (!isWideScreen) {
                            BanrBottomNavBar(
                                currentTab = activeBottomTab,
                                onSelectTab = ::navigateTopTab
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        val contentModifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 640.dp)

                        NavHost(
                            navController = navController,
                            startDestination = BanrRoutes.HOME,
                            modifier = contentModifier
                        ) {
                            composable(BanrRoutes.HOME) {
                                HomeScreen(
                                    state = uiState,
                                    onSearchChange = viewModel::updateSearchQuery,
                                    onClearFilter = viewModel::clearFilters,
                                    onSelectCategory = viewModel::selectCategory,
                                    onOpenLocation = {
                                        viewModel.resetLocationLookup()
                                        navController.navigate(BanrRoutes.LOCATION) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onOpenSpecialties = {
                                        navController.navigate(BanrRoutes.SPECIALTIES)
                                    },
                                    onOpenFacility = { facilityId ->
                                        viewModel.openFacility(facilityId)
                                        navController.navigate(BanrRoutes.FACILITY)
                                    },
                                    onOpenExperts = {
                                        navController.navigate(BanrRoutes.EXPERTS)
                                    },
                                    onRetryCatalog = viewModel::retryCatalog
                                )
                            }

                            composable(BanrRoutes.FACILITY) {
                                FacilityDetailScreen(
                                    state = uiState,
                                    onBookDoctor = { doctorIdx ->
                                        val facId = uiState.selectedFacilityId ?: return@FacilityDetailScreen
                                        viewModel.startBookingSchedule(facId, doctorIdx)
                                        navController.navigate(BanrRoutes.SCHEDULE)
                                    }
                                )
                            }

                            composable(BanrRoutes.SCHEDULE) {
                                ScheduleScreen(
                                    state = uiState,
                                    onSelectDate = viewModel::selectScheduleDate,
                                    onSelectSession = viewModel::selectScheduleSession,
                                    onRetrySchedule = viewModel::loadScheduleSessions,
                                    onContinue = {
                                        if (uiState.isSignedIn) {
                                            viewModel.clearAuthMessages()
                                            navController.navigate(BanrRoutes.DETAILS)
                                        } else {
                                            viewModel.prepareLogin(BanrRoutes.DETAILS)
                                            navController.navigate(BanrRoutes.LOGIN)
                                        }
                                    }
                                )
                            }

                            composable(BanrRoutes.LOGIN) {
                                LoginScreen(
                                    state = uiState,
                                    onLiveAuth = { email, password, isSignUp ->
                                        viewModel.submitLiveEmailAuth(email, password, isSignUp) { dest ->
                                            navController.navigate(dest) {
                                                popUpTo(BanrRoutes.LOGIN) { inclusive = true }
                                                launchSingleTop = true
                                            }
                                        }
                                    }
                                )
                            }

                            composable(BanrRoutes.DETAILS) {
                                PatientDetailsScreen(
                                    state = uiState,
                                    onConfirmBooking = { name, age, sex ->
                                        viewModel.confirmBooking(name, age, sex) { dest ->
                                            navController.navigate(dest) {
                                                popUpTo(BanrRoutes.FACILITY) { inclusive = false }
                                                launchSingleTop = true
                                            }
                                        }
                                    }
                                )
                            }

                            composable(BanrRoutes.CONFIRM) {
                                BookingConfirmScreen(
                                    state = uiState,
                                    onTrackToken = { bookingId ->
                                        viewModel.selectActiveBooking(bookingId)
                                        navigateTopTab(BanrRoutes.TOKEN)
                                    }
                                )
                            }

                            composable(BanrRoutes.TOKEN) {
                                TokenScreen(
                                    state = uiState,
                                    onSelectBooking = viewModel::selectActiveBooking,
                                    onFindDoctor = { navigateTopTab(BanrRoutes.HOME) },
                                    onLogin = {
                                        viewModel.prepareLogin(BanrRoutes.TOKEN)
                                        navController.navigate(BanrRoutes.LOGIN)
                                    }
                                )
                            }

                            composable(BanrRoutes.APPOINTMENTS) {
                                AppointmentsScreen(
                                    state = uiState,
                                    onSelectHistoryTab = viewModel::setHistoryTab,
                                    onTrackToken = { bookingId ->
                                        viewModel.selectActiveBooking(bookingId)
                                        navigateTopTab(BanrRoutes.TOKEN)
                                    },
                                    onCancelBooking = viewModel::cancelAppointment,
                                    onLogin = {
                                        viewModel.prepareLogin(BanrRoutes.APPOINTMENTS)
                                        navController.navigate(BanrRoutes.LOGIN)
                                    },
                                    onFindDoctor = { navigateTopTab(BanrRoutes.HOME) }
                                )
                            }

                            composable(BanrRoutes.WALKIN) {
                                WalkInScreen(
                                    state = uiState,
                                    onOpenFacility = { facId ->
                                        viewModel.openFacility(facId)
                                        navController.navigate(BanrRoutes.FACILITY)
                                    },
                                    onLogin = {
                                        viewModel.prepareLogin(BanrRoutes.WALKIN)
                                        navController.navigate(BanrRoutes.LOGIN)
                                    },
                                    onFindDoctor = { navigateTopTab(BanrRoutes.HOME) }
                                )
                            }

                            composable(BanrRoutes.ACCOUNT) {
                                AccountScreen(
                                    state = uiState,
                                    onSaveProfile = viewModel::saveProfile,
                                    onSubmitSupport = viewModel::submitSupportRequest,
                                    onSignOut = viewModel::signOut,
                                    onLogin = {
                                        viewModel.prepareLogin(BanrRoutes.ACCOUNT)
                                        navController.navigate(BanrRoutes.LOGIN)
                                    },
                                    onOpenResource = { route ->
                                        navController.navigate(route)
                                    },
                                    onOpenProviderPortal = {
                                        navController.navigate(BanrRoutes.PROVIDER)
                                    }
                                )
                            }

                            composable(BanrRoutes.LOCATION) {
                                fun returnHomeAfterLocation() {
                                    if (!navController.popBackStack(BanrRoutes.HOME, inclusive = false)) {
                                        navigateTopTab(BanrRoutes.HOME)
                                    }
                                }
                                LocationScreen(
                                    state = uiState,
                                    onSearchLocations = viewModel::searchLocations,
                                    onSelectLocation = { name ->
                                        viewModel.selectLocation(name) {
                                            returnHomeAfterLocation()
                                        }
                                    },
                                    onClearLocation = {
                                        viewModel.clearLocation {
                                            returnHomeAfterLocation()
                                        }
                                    },
                                    onLocationDetecting = viewModel::startLocationDetection,
                                    onReverseGeocode = { lat, lon ->
                                        viewModel.reverseGeocodeCoordinates(lat, lon) {
                                            returnHomeAfterLocation()
                                        }
                                    },
                                    onLocationError = viewModel::setLocationStatusMessage
                                )
                            }

                            composable(BanrRoutes.SPECIALTIES) {
                                SpecialtiesScreen(
                                    onSelectSpecialty = { spec ->
                                        viewModel.selectCategory(spec)
                                        navigateTopTab(BanrRoutes.HOME)
                                    }
                                )
                            }

                            composable(BanrRoutes.NOTIFICATIONS) {
                                NotificationsScreen()
                            }

                            composable(BanrRoutes.HELP) {
                                HelpCenterScreen(state = uiState)
                            }

                            composable(BanrRoutes.PRIVACY) {
                                PrivacyPolicyScreen(state = uiState)
                            }

                            composable(BanrRoutes.REFUND) {
                                RefundPolicyScreen(state = uiState)
                            }

                            composable(BanrRoutes.ABOUT) {
                                AboutBanrScreen()
                            }

                            composable(BanrRoutes.EXPERTS) {
                                ExpertQaScreen(state = uiState)
                            }

                            composable(BanrRoutes.PROVIDER) {
                                ProviderPortalScreen(
                                    state = providerState,
                                    onInit = viewModel::initProviderPortal,
                                    onSignIn = viewModel::signInProvider,
                                    onSignOut = viewModel::signOutProvider,
                                    onSelectFacility = viewModel::selectProviderFacility,
                                    onSelectDoctor = viewModel::selectProviderDoctor,
                                    onSelectSession = viewModel::selectProviderSession,
                                    onSelectTab = viewModel::setProviderTab,
                                    onQueueAction = viewModel::performProviderAction,
                                    onRefreshQueue = viewModel::refreshProviderQueue,
                                    onSaveFacility = viewModel::saveProviderFacility,
                                    onSaveDoctor = viewModel::saveProviderDoctor,
                                    onDeleteDoctor = viewModel::deleteSelectedProviderDoctor,
                                    onSaveSession = viewModel::saveProviderSession,
                                    onSubmitOnboarding = viewModel::submitProviderOnboarding,
                                    onOpenPatientWalkIn = { facId ->
                                        viewModel.openWalkIn(facId)
                                        navController.navigate(BanrRoutes.WALKIN)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
