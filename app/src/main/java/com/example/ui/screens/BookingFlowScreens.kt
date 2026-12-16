package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BanrFormat
import com.example.data.model.BanrTime
import com.example.ui.components.BanrChip
import com.example.ui.components.BanrNoticeBanner
import com.example.ui.components.BanrPrimaryButton
import com.example.ui.components.BanrRaisedCard
import com.example.ui.theme.PoppinsFontFamily
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.BanrUiState

@Composable
private fun banrFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    cursorColor = MaterialTheme.colorScheme.primary,
    disabledContainerColor = MaterialTheme.colorScheme.background,
    disabledBorderColor = MaterialTheme.colorScheme.outline,
    disabledTextColor = MaterialTheme.colorScheme.onSurfaceVariant
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleScreen(
    state: BanrUiState,
    onSelectDate: (String) -> Unit,
    onSelectSession: (Int) -> Unit,
    onRetrySchedule: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val facility = state.selectedFacility
    val doctor = state.selectedDoctor
    if (facility == null || doctor == null) {
        return
    }

    val dates = remember(state.availableSessions) {
        state.availableSessions.map { BanrTime.dateKeyFromIso(it.startsAt) }.distinct()
    }
    val sessionList = state.sessionOptions()
    val selectedSession = state.selectedSessionIndex?.let { sessionList.getOrNull(it) }
    val todayKey = BanrTime.dayKey(0)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Book Appointment",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        item {
            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = doctor.name,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${facility.name} · ₹${doctor.fee}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(16.dp))

                when {
                    state.scheduleLoading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("Loading OPD sessions…", style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    state.scheduleError != null -> {
                        BanrNoticeBanner(text = state.scheduleError, isError = true)
                        TextButton(onClick = onRetrySchedule) {
                            Text("Retry", textDecoration = TextDecoration.Underline)
                        }
                    }
                    dates.isEmpty() -> {
                        Text(
                            text = "No upcoming sessions for this doctor.",
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                    else -> {
                        Text("Choose a date", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            dates.forEach { date ->
                                val label = (if (date == todayKey) "Today · " else "") + BanrTime.prettyDay(date)
                                BanrChip(
                                    label = label,
                                    selected = state.selectedDate == date,
                                    onClick = { onSelectDate(date) },
                                    modifier = Modifier.testTag("date_chip_$date")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        Text("Choose a session", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            sessionList.forEachIndexed { idx, session ->
                                val unavail = BanrFormat.sessionUnavailable(session, true)
                                val hours = BanrFormat.sessionHours(session, true)
                                val tail = unavail.ifBlank { BanrFormat.sessionStatusLabel(session.status) }
                                val label = buildString {
                                    append("${session.name} · $hours")
                                    if (tail.isNotBlank()) append(" · $tail")
                                }
                                BanrChip(
                                    label = label,
                                    selected = state.selectedSessionIndex == idx,
                                    enabled = unavail.isEmpty(),
                                    onClick = { onSelectSession(idx) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("session_chip_$idx")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))
                        BanrPrimaryButton(
                            text = "Continue",
                            onClick = onContinue,
                            enabled = selectedSession != null && BanrFormat.isSessionAvailable(selectedSession, true),
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "schedule_continue_button"
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LoginScreen(
    state: BanrUiState,
    onLiveAuth: (String, String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var emailInput by rememberSaveable { mutableStateOf("") }
    var passwordInput by rememberSaveable { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Email Login",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        item {
            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                Text("Email", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = emailInput,
                    onValueChange = { emailInput = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    colors = banrFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("login_email_input")
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text("Password", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { passwordInput = it },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = banrFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("login_password_input")
                )
                if (!state.formError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    BanrNoticeBanner(text = state.formError, isError = true)
                }
                if (!state.formStatus.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    BanrNoticeBanner(text = state.formStatus, isSuccess = true)
                }
                Spacer(modifier = Modifier.height(14.dp))
                BanrPrimaryButton(
                    text = "Sign In",
                    onClick = { onLiveAuth(emailInput, passwordInput, false) },
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "login_signin_button"
                )
                Spacer(modifier = Modifier.height(10.dp))
                BanrPrimaryButton(
                    text = "Create Account",
                    onClick = { onLiveAuth(emailInput, passwordInput, true) },
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "login_signup_button"
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatientProfileFields(
    name: String,
    onNameChange: (String) -> Unit,
    age: String,
    onAgeChange: (String) -> Unit,
    sex: String,
    onSexChange: (String) -> Unit,
    readOnlyEmail: String
) {
    var sexExpanded by remember { mutableStateOf(false) }
    val sexOptions = listOf("Female", "Male", "Intersex", "Prefer not to say")

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            Text("Name", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 80) onNameChange(it) },
                singleLine = true,
                colors = banrFieldColors(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("patient_name_input")
            )
        }

        Column {
            Text("Age", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = age,
                onValueChange = { if (it.length <= 3) onAgeChange(it.filter(Char::isDigit)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = banrFieldColors(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("patient_age_input")
            )
        }

        Column {
            Text("Sex", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))
            ExposedDropdownMenuBox(
                expanded = sexExpanded,
                onExpandedChange = { sexExpanded = !sexExpanded }
            ) {
                OutlinedTextField(
                    value = sex.ifBlank { "Select" },
                    onValueChange = {},
                    readOnly = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sexExpanded) },
                    colors = banrFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .testTag("patient_sex_dropdown")
                )
                ExposedDropdownMenu(
                    expanded = sexExpanded,
                    onDismissRequest = { sexExpanded = false }
                ) {
                    sexOptions.forEach { opt ->
                        DropdownMenuItem(
                            text = { Text(opt) },
                            onClick = {
                                onSexChange(opt)
                                sexExpanded = false
                            }
                        )
                    }
                }
            }
        }

        Column {
            Text(text = "Email", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = readOnlyEmail,
                onValueChange = {},
                readOnly = true,
                enabled = false,
                colors = banrFieldColors(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun PatientDetailsScreen(
    state: BanrUiState,
    onConfirmBooking: (String, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val facility = state.selectedFacility ?: return
    val doctor = state.selectedDoctor ?: return
    val session = state.selectedSessionIndex?.let { state.sessionOptions().getOrNull(it) } ?: return

    val initialProfile = state.profile
    var name by rememberSaveable(initialProfile?.name) { mutableStateOf(initialProfile?.name.orEmpty()) }
    var age by rememberSaveable(initialProfile?.age) {
        mutableStateOf(if (initialProfile != null && initialProfile.age > 0) initialProfile.age.toString() else "")
    }
    var sex by rememberSaveable(initialProfile?.sex) { mutableStateOf(initialProfile?.sex.orEmpty()) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Confirm Patient Details",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        item {
            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                PatientProfileFields(
                    name = name,
                    onNameChange = { name = it },
                    age = age,
                    onAgeChange = { age = it },
                    sex = sex,
                    onSexChange = { sex = it },
                    readOnlyEmail = state.currentUser?.email.orEmpty()
                )
                Spacer(modifier = Modifier.height(14.dp))
                val summary = "${doctor.name}\n${facility.name} · ${BanrTime.prettyDay(state.selectedDate)}\n${session.name} · ${BanrFormat.sessionHours(session, true)} · ₹${doctor.fee}"
                BanrNoticeBanner(text = summary)

                if (!state.formError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    BanrNoticeBanner(text = state.formError, isError = true)
                }

                Spacer(modifier = Modifier.height(16.dp))
                BanrPrimaryButton(
                    text = "Confirm Booking",
                    onClick = { onConfirmBooking(name, age, sex) },
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "confirm_booking_button"
                )
            }
        }
    }
}

@Composable
fun BookingConfirmScreen(
    state: BanrUiState,
    onTrackToken: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val b = state.activeBooking ?: return
    val estimate = BanrFormat.waitEstimate(b, true)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Booking Confirmed",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        item {
            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = SuccessGreen
                    )
                    Text("Your Token", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = BanrFormat.tokenLabel(b.token),
                    fontFamily = PoppinsFontFamily,
                    fontWeight = FontWeight.Black,
                    fontSize = 48.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = b.doctor,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${b.facilityName} · ${BanrTime.prettyDay(b.date)}\n${b.sessionName}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (estimate.minutes != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    val consultTime = BanrTime.formatTime(System.currentTimeMillis() + estimate.minutes * 60_000L)
                    Text(
                        text = "Estimated consultation at $consultTime",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                BanrPrimaryButton(
                    text = "Track My Token",
                    onClick = { onTrackToken(b.id) },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "track_confirmed_token_button"
                )
            }
        }
    }
}
