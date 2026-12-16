package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Appointment
import com.example.data.model.BanrFormat
import com.example.data.model.BanrTime
import com.example.ui.components.BanrChip
import com.example.ui.components.BanrNoticeBanner
import com.example.ui.components.BanrPrimaryButton
import com.example.ui.components.BanrRaisedCard
import com.example.ui.theme.DeepTeal
import com.example.ui.theme.MutedTeal
import com.example.ui.theme.PaleBorder
import com.example.ui.theme.PoppinsFontFamily
import com.example.ui.theme.SoftAqua
import com.example.ui.theme.TealCharcoal
import com.example.ui.viewmodel.BanrUiState
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TokenScreen(
    state: BanrUiState,
    onSelectBooking: (String) -> Unit,
    onFindDoctor: () -> Unit,
    onLogin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeList = remember(state.appointments) {
        state.appointments
            .filter { BanrFormat.isActive(it, true) }
            .sortedWith(
                compareBy<Appointment> { BanrTime.parseIsoMillis(it.startsAt) ?: 0L }
                    .thenBy { it.token }
            )
    }
    val b = activeList.find { it.id == state.activeBookingId } ?: activeList.firstOrNull()
    var dropdownExpanded by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "My Token",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (b == null) {
            if (!state.queueError.isNullOrBlank()) {
                item { BanrNoticeBanner(text = state.queueError, isError = true) }
            }
            item {
                BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                    Text("No active token", style = MaterialTheme.typography.headlineMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Open an active appointment to see your token.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    BanrPrimaryButton(
                        text = "Find a Doctor",
                        onClick = onFindDoctor,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "token_find_doctor_button"
                    )
                    if (!state.isSignedIn) {
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            onClick = onLogin,
                            modifier = Modifier.testTag("token_login_button")
                        ) {
                            Text("Email Login", textDecoration = TextDecoration.Underline)
                        }
                    }
                }
            }
            return@LazyColumn
        }

        if (activeList.size > 1) {
            item {
                Column {
                    Text("Select appointment", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    ExposedDropdownMenuBox(
                        expanded = dropdownExpanded,
                        onExpandedChange = { dropdownExpanded = !dropdownExpanded }
                    ) {
                        OutlinedTextField(
                            value = "${b.doctor} · ${BanrTime.prettyDay(b.date)} · ${b.sessionName} · ${BanrFormat.tokenLabel(b.token)}",
                            onValueChange = {},
                            readOnly = true,
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded)
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                cursorColor = MaterialTheme.colorScheme.primary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = dropdownExpanded,
                            onDismissRequest = { dropdownExpanded = false }
                        ) {
                            activeList.forEach { item ->
                                DropdownMenuItem(
                                    text = {
                                        Text("${item.doctor} · ${BanrTime.prettyDay(item.date)} · ${item.sessionName} · ${BanrFormat.tokenLabel(item.token)}")
                                    },
                                    onClick = {
                                        onSelectBooking(item.id)
                                        dropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            val nowServing: Int? = if (
                b.opdStatus != "open" || b.currentStartedAt.isNullOrBlank() || b.currentToken <= 0
            ) {
                null
            } else {
                b.currentToken
            }
            val estimate = BanrFormat.waitEstimate(b, true)
            val statusMessage = when {
                b.opdStatus == "paused" -> "OPD paused · Timing update pending"
                b.opdStatus == "late" -> "Doctor running late" +
                    if (!b.revisedStartAt.isNullOrBlank()) " · Revised start ${BanrTime.formatTimeFromIso(b.revisedStartAt)}" else ""
                b.opdStatus == "scheduled" -> "OPD yet to start · ${BanrTime.formatTimeFromIso(b.startsAt)}"
                b.status == "serving" -> "Your turn now. Please report to reception."
                b.currentToken >= b.token -> "Please check with reception for your token status."
                estimate.minutes != null && estimate.minutes <= 5 -> "Your turn is near. Please be ready."
                else -> ""
            }

            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = b.doctor,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${b.facilityName} · ${BanrTime.prettyDay(b.date)} · ${b.sessionName} OPD",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TokenStatBox(
                        label = "Now Serving",
                        value = nowServing?.let { BanrFormat.tokenLabel(it) } ?: "—",
                        modifier = Modifier.weight(1f)
                    )
                    TokenStatBox(
                        label = "Your Token",
                        value = BanrFormat.tokenLabel(b.token),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (statusMessage.isNotBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    val isTurnNow = b.status == "serving"
                    val isWarningNotice = !isTurnNow && (
                        b.opdStatus == "paused" ||
                            b.opdStatus == "late" ||
                            (estimate.minutes != null && estimate.minutes <= 5)
                        )
                    BanrNoticeBanner(
                        text = statusMessage,
                        isSuccess = isTurnNow,
                        isWarning = isWarningNotice
                    )
                }

                if (estimate.minutes != null && b.status != "serving" && b.currentToken < b.token) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "${estimate.ahead} patients ahead",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val arrivalTime = BanrTime.formatTime(
                        System.currentTimeMillis() + max(0, estimate.minutes - 5) * 60_000L
                    )
                    Text(
                        text = "Estimated wait ${estimate.minutes} min\nSuggested arrival $arrivalTime",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }

                if (!state.queueError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    BanrNoticeBanner(text = state.queueError, isError = true)
                }
            }
        }
    }
}

@Composable
private fun TokenStatBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(SoftAqua)
            .border(width = 1.dp, color = PaleBorder, shape = shape)
            .padding(vertical = 14.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MutedTeal,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            fontFamily = PoppinsFontFamily,
            fontWeight = FontWeight.Black,
            fontSize = 36.sp,
            color = DeepTeal
        )
    }
}

@Composable
fun AppointmentsScreen(
    state: BanrUiState,
    onSelectHistoryTab: (String) -> Unit,
    onTrackToken: (String) -> Unit,
    onCancelBooking: (String) -> Unit = {},
    onLogin: () -> Unit,
    onFindDoctor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val list = remember(state.appointments, state.historyTab) {
        val wantUpcoming = state.historyTab == "upcoming"
        state.appointments.filter { BanrFormat.isActive(it, true) == wantUpcoming }
    }
    var pendingCancelId by remember { mutableStateOf<String?>(null) }

    if (pendingCancelId != null) {
        AlertDialog(
            onDismissRequest = { pendingCancelId = null },
            title = { Text("Cancel Appointment") },
            text = { Text("Cancel this waiting OPD appointment? Your token slot will be released.") },
            confirmButton = {
                TextButton(onClick = {
                    val id = pendingCancelId
                    pendingCancelId = null
                    if (id != null) onCancelBooking(id)
                }) { Text("Cancel Appointment") }
            },
            dismissButton = {
                TextButton(onClick = { pendingCancelId = null }) { Text("Keep") }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Appointments",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BanrChip(
                    label = "Upcoming",
                    selected = state.historyTab == "upcoming",
                    onClick = { onSelectHistoryTab("upcoming") },
                    modifier = Modifier.testTag("tab_upcoming")
                )
                BanrChip(
                    label = "Past",
                    selected = state.historyTab == "past",
                    onClick = { onSelectHistoryTab("past") },
                    modifier = Modifier.testTag("tab_past")
                )
            }
        }

        if (!state.accountError.isNullOrBlank()) {
            item { BanrNoticeBanner(text = state.accountError, isError = true) }
        }

        if (list.isEmpty()) {
            item {
                BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No ${state.historyTab} appointments.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    if (!state.isSignedIn) {
                        BanrPrimaryButton(
                            text = "Email Login",
                            onClick = onLogin,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        BanrPrimaryButton(
                            text = "Find a Doctor",
                            onClick = onFindDoctor,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        } else {
            items(list, key = { it.id }) { b ->
                val active = BanrFormat.isActive(b, true)
                BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = b.doctor,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${b.facilityName} · ${BanrTime.prettyDay(b.date)} · ${b.sessionName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SoftAqua,
                        border = BorderStroke(1.dp, PaleBorder)
                    ) {
                        Text(
                            text = "Token ${BanrFormat.tokenLabel(b.token)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TealCharcoal,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    if (active) {
                        Text(
                            text = appointmentQueueStatus(b),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        BanrPrimaryButton(
                            text = "Track Token",
                            onClick = { onTrackToken(b.id) },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "track_appt_${b.id}"
                        )
                        if (b.status == "waiting" && b.source == "online") {
                            Spacer(modifier = Modifier.height(6.dp))
                            TextButton(
                                onClick = { pendingCancelId = b.id },
                                enabled = !state.busy,
                                modifier = Modifier.testTag("cancel_appt_${b.id}")
                            ) {
                                Text("Cancel Appointment", textDecoration = TextDecoration.Underline)
                            }
                        }
                    } else {
                        val pastLabel = when (b.status) {
                            "completed" -> "Completed"
                            "no_show" -> "No Show"
                            "cancelled" -> "Cancelled"
                            else -> "Session ended"
                        }
                        Text(
                            text = pastLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun appointmentQueueStatus(b: Appointment): String {
    return when {
        b.opdStatus == "paused" -> "OPD paused"
        b.opdStatus == "late" -> "Doctor running late" +
            if (!b.revisedStartAt.isNullOrBlank()) " · Revised start ${BanrTime.formatTimeFromIso(b.revisedStartAt)}" else ""
        b.opdStatus == "scheduled" -> "OPD hasn't started yet"
        b.status == "serving" -> "Your turn now · 0 min wait"
        else -> {
            val mins = BanrFormat.waitEstimate(b, true).minutes
            if (mins == null) "Waiting" else "Estimated wait · $mins min"
        }
    }
}

@Composable
fun WalkInScreen(
    state: BanrUiState,
    onOpenFacility: (String) -> Unit,
    onLogin: () -> Unit,
    onFindDoctor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val facilityId = state.walkInFacilityId.orEmpty()
    val facility = state.facilities.find { it.id == facilityId }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Facility Entry",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        item {
            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = facility?.name ?: "Facility",
                    style = MaterialTheme.typography.headlineMedium
                )
                if (facility != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    BanrPrimaryButton(
                        text = "View Doctors & Book",
                        onClick = { onOpenFacility(facility.id) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Online bookings and tokens are available with email sign-in.",
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (!state.isSignedIn) {
                    BanrPrimaryButton(
                        text = "Email Login",
                        onClick = onLogin,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                BanrPrimaryButton(
                    text = "Find a Doctor",
                    onClick = onFindDoctor,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
