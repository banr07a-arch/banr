package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BanrFormat
import com.example.data.model.BanrTime
import com.example.data.model.Doctor
import com.example.data.model.Facility
import com.example.data.model.OpdSession
import com.example.ui.components.BanrChip
import com.example.ui.components.BanrNoticeBanner
import com.example.ui.components.BanrPrimaryButton
import com.example.ui.components.BanrRaisedCard
import com.example.ui.components.QrCodeImage
import com.example.ui.theme.InputSurface
import com.example.ui.theme.MintStat
import com.example.ui.theme.PoppinsFontFamily
import com.example.ui.viewmodel.ProviderUiState
import kotlinx.coroutines.delay
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProviderPortalScreen(
    state: ProviderUiState,
    onInit: () -> Unit,
    onSignIn: (String, String) -> Unit,
    onSignOut: () -> Unit,
    onSelectFacility: (String) -> Unit,
    onSelectDoctor: (String) -> Unit,
    onSelectSession: (String) -> Unit,
    onSelectTab: (String) -> Unit,
    onQueueAction: (String, JSONObject) -> Unit,
    onRefreshQueue: () -> Unit,
    onSaveFacility: (String, String, String, String, String) -> Unit,
    onSaveDoctor: (String?, String, String, String, String) -> Unit,
    onDeleteDoctor: () -> Unit,
    onSaveSession: (String?, String, String, String, String) -> Unit,
    onSubmitOnboarding: (String, String, String, String, String, String, String, String, String) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onOpenPatientWalkIn: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) {
        onInit()
    }

    LaunchedEffect(state.isSignedIn, state.activeTab, state.selectedSessionId) {
        if (state.isSignedIn && state.activeTab == "opd" && state.selectedSessionId.isNotBlank()) {
            while (true) {
                delay(5000L)
                onRefreshQueue()
            }
        }
    }

    var showCloseDialog by remember { mutableStateOf(false) }
    var showDeleteDoctorDialog by remember { mutableStateOf(false) }

    if (showCloseDialog && state.queueState != null) {
        val pending = state.queueState.waiting + if (state.queueState.serving) 1 else 0
        AlertDialog(
            onDismissRequest = { showCloseDialog = false },
            title = { Text("Close OPD") },
            text = {
                Text(
                    if (pending > 0) "Close OPD with $pending pending patient(s)?"
                    else "Close this OPD session?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showCloseDialog = false
                    onQueueAction("close", JSONObject())
                }) { Text("Close OPD") }
            },
            dismissButton = {
                TextButton(onClick = { showCloseDialog = false }) { Text("Cancel") }
            }
        )
    }

    val selectedDoctor = state.doctors.find { it.id == state.selectedDoctorId }
    if (showDeleteDoctorDialog && selectedDoctor != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDoctorDialog = false },
            title = { Text("Delete Doctor") },
            text = { Text("Delete ${selectedDoctor.name}? Doctors with OPD sessions cannot be deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDoctorDialog = false
                    onDeleteDoctor()
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDoctorDialog = false }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!state.errorMessage.isNullOrBlank()) {
            item { BanrNoticeBanner(text = state.errorMessage, isError = true) }
        }
        if (!state.statusMessage.isNullOrBlank()) {
            item { BanrNoticeBanner(text = state.statusMessage) }
        }

        if (!state.isSignedIn) {
            item {
                ProviderSignInSection(
                    busy = state.busy,
                    onSignIn = onSignIn
                )
            }
            return@LazyColumn
        }

        if (state.facilities.isEmpty() && !state.busy) {
            item {
                Text(
                    text = "Facility access required",
                    style = MaterialTheme.typography.headlineLarge
                )
                Spacer(modifier = Modifier.height(10.dp))
                BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                    Text("This account has no assigned facility.", style = MaterialTheme.typography.bodyLarge)
                    if (state.onboardingRequests.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Onboarding applications", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        state.onboardingRequests.forEach { req ->
                            val statusText = "${req.facilityName} (${req.facilityType}) · ${req.status.uppercase()}"
                            BanrNoticeBanner(
                                text = if (!req.reviewNote.isNullOrBlank()) "$statusText · ${req.reviewNote}" else statusText,
                                isSuccess = req.status == "approved",
                                isWarning = req.status == "pending",
                                isError = req.status == "rejected"
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    BanrPrimaryButton(text = "Sign Out", onClick = onSignOut, modifier = Modifier.fillMaxWidth())
                }
            }
            item {
                ProviderOnboardingApplicationCard(
                    busy = state.busy,
                    onSubmitOnboarding = onSubmitOnboarding
                )
            }
            return@LazyColumn
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BanrChip(
                    label = "Live OPD",
                    selected = state.activeTab == "opd",
                    onClick = { onSelectTab("opd") },
                    modifier = Modifier.weight(1f)
                )
                BanrChip(
                    label = "Facility Settings",
                    selected = state.activeTab == "settings",
                    onClick = { onSelectTab("settings") },
                    modifier = Modifier.weight(1f)
                )
                BanrChip(
                    label = "Sign Out",
                    selected = false,
                    onClick = onSignOut
                )
            }
        }

        item {
            ProviderContextSelectors(
                state = state,
                onSelectFacility = onSelectFacility,
                onSelectDoctor = onSelectDoctor,
                onSelectSession = onSelectSession
            )
        }

        if (state.activeTab == "opd") {
            item {
                ProviderLiveOpdSection(
                    state = state,
                    onQueueAction = onQueueAction,
                    onRequestClose = { showCloseDialog = true }
                )
            }
        } else {
            val selectedFacility = state.facilities.find { it.id == state.selectedFacilityId }
            val selectedSession = state.sessions.find { it.id == state.selectedSessionId }
            if (selectedFacility != null) {
                item {
                    ProviderSettingsSection(
                        facility = selectedFacility,
                        doctor = selectedDoctor,
                        session = selectedSession,
                        singleDoctorClinic = state.doctors.size <= 1 &&
                            !selectedFacility.type.equals("Hospital", ignoreCase = true),
                        busy = state.busy,
                        onSaveFacility = onSaveFacility,
                        onSaveDoctor = onSaveDoctor,
                        onDeleteDoctor = { showDeleteDoctorDialog = true },
                        onSaveSession = onSaveSession,
                        onOpenPatientWalkIn = { onOpenPatientWalkIn(selectedFacility.id) }
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(10.dp)) }
    }
}

@Composable
private fun ProviderSignInSection(
    busy: Boolean,
    onSignIn: (String, String) -> Unit
) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Staff Sign In",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
            Text("Staff email", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = InputSurface,
                    unfocusedContainerColor = InputSurface
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("provider_email_input")
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text("Password", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = InputSurface,
                    unfocusedContainerColor = InputSurface
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("provider_password_input")
            )
            Spacer(modifier = Modifier.height(16.dp))
            BanrPrimaryButton(
                text = "Sign In",
                onClick = { onSignIn(email, password) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                testTag = "provider_signin_button"
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProviderContextSelectors(
    state: ProviderUiState,
    onSelectFacility: (String) -> Unit,
    onSelectDoctor: (String) -> Unit,
    onSelectSession: (String) -> Unit
) {
    val selectedFac = state.facilities.find { it.id == state.selectedFacilityId }
    val selectedDoc = state.doctors.find { it.id == state.selectedDoctorId }
    val selectedSess = state.sessions.find { it.id == state.selectedSessionId }
    val isSingleDoc = state.doctors.size <= 1 &&
        !selectedFac?.type.equals("Hospital", ignoreCase = true)

    var facExpanded by remember { mutableStateOf(false) }
    var docExpanded by remember { mutableStateOf(false) }
    var sessExpanded by remember { mutableStateOf(false) }

    BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Facility", style = MaterialTheme.typography.labelLarge)
            ExposedDropdownMenuBox(
                expanded = facExpanded,
                onExpandedChange = { facExpanded = !facExpanded }
            ) {
                OutlinedTextField(
                    value = selectedFac?.name.orEmpty(),
                    onValueChange = {},
                    readOnly = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = facExpanded) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = InputSurface,
                        unfocusedContainerColor = InputSurface
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                )
                ExposedDropdownMenu(
                    expanded = facExpanded,
                    onDismissRequest = { facExpanded = false }
                ) {
                    state.facilities.forEach { fac ->
                        DropdownMenuItem(
                            text = { Text(fac.name) },
                            onClick = {
                                onSelectFacility(fac.id)
                                facExpanded = false
                            }
                        )
                    }
                }
            }

            if (isSingleDoc) {
                if (selectedDoc != null) {
                    Text(
                        text = selectedDoc.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Text("Doctor", style = MaterialTheme.typography.labelLarge)
                ExposedDropdownMenuBox(
                    expanded = docExpanded,
                    onExpandedChange = { docExpanded = !docExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedDoc?.name.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = docExpanded) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = InputSurface,
                            unfocusedContainerColor = InputSurface
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = docExpanded,
                        onDismissRequest = { docExpanded = false }
                    ) {
                        state.doctors.forEach { doc ->
                            DropdownMenuItem(
                                text = { Text(doc.name) },
                                onClick = {
                                    onSelectDoctor(doc.id)
                                    docExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            if (state.sessions.isNotEmpty()) {
                Text("Session", style = MaterialTheme.typography.labelLarge)
                ExposedDropdownMenuBox(
                    expanded = sessExpanded,
                    onExpandedChange = { sessExpanded = !sessExpanded }
                ) {
                    val label = selectedSess?.let {
                        "${it.name} · ${BanrTime.formatDateTimeMedium(it.startsAt)} · ${BanrFormat.providerStatusLabel(it.status)}"
                    }.orEmpty()
                    OutlinedTextField(
                        value = label,
                        onValueChange = {},
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sessExpanded) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = InputSurface,
                            unfocusedContainerColor = InputSurface
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = sessExpanded,
                        onDismissRequest = { sessExpanded = false }
                    ) {
                        state.sessions.forEach { sess ->
                            val itemLabel = "${sess.name} · ${BanrTime.formatDateTimeMedium(sess.startsAt)} · ${BanrFormat.providerStatusLabel(sess.status)}"
                            DropdownMenuItem(
                                text = { Text(itemLabel) },
                                onClick = {
                                    onSelectSession(sess.id)
                                    sessExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProviderLiveOpdSection(
    state: ProviderUiState,
    onQueueAction: (String, JSONObject) -> Unit,
    onRequestClose: () -> Unit
) {
    val queue = state.queueState
    if (state.selectedSessionId.isBlank()) {
        BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
            Text("Select or add a doctor and session in Facility Settings.", style = MaterialTheme.typography.bodyLarge)
        }
        return
    }
    if (queue == null) {
        BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
            Text("Loading queue…", style = MaterialTheme.typography.bodyLarge)
        }
        return
    }

    var lockSeconds by remember(queue.advanceAfter) { mutableIntStateOf(0) }
    LaunchedEffect(queue.advanceAfter) {
        val afterMs = BanrTime.parseIsoMillis(queue.advanceAfter)
        if (afterMs == null) {
            lockSeconds = 0
        } else {
            while (true) {
                val rem = max(0, ceil((afterMs - System.currentTimeMillis()) / 1000.0).toInt())
                lockSeconds = rem
                if (rem <= 0) break
                delay(250L)
            }
        }
    }

    val started = queue.status == "open"
    val preStart = queue.status in listOf("scheduled", "late")

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "Today's OPD",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground
        )

        BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = BanrFormat.providerStatusLabel(queue.status),
                style = MaterialTheme.typography.headlineMedium
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(13.dp))
                        .background(MintStat)
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Current token", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF102B22))
                    Text(
                        text = if (queue.serving) queue.currentToken.toString() else "—",
                        fontFamily = PoppinsFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 36.sp,
                        color = Color(0xFF064B36)
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(13.dp))
                        .background(MintStat)
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Waiting", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF102B22))
                    Text(
                        text = queue.waiting.toString(),
                        fontFamily = PoppinsFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 36.sp,
                        color = Color(0xFF064B36)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text("${queue.bookedCount} of ${queue.capacity} appointments booked", style = MaterialTheme.typography.bodyLarge)
            if (!queue.revisedStartAt.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Revised start: ${BanrTime.formatDateTimeMedium(queue.revisedStartAt)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(14.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (preStart) {
                    BanrPrimaryButton(
                        text = "Go Online",
                        onClick = { onQueueAction("start", JSONObject()) },
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "provider_go_online_button"
                    )
                }
                if (started) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BanrPrimaryButton(
                            text = if (lockSeconds > 0) "Next (${lockSeconds}s)" else "Next",
                            onClick = { onQueueAction("next", JSONObject()) },
                            enabled = !state.busy && lockSeconds == 0 && (queue.serving || queue.waiting > 0),
                            modifier = Modifier.weight(1f),
                            testTag = "provider_next_button"
                        )
                        BanrPrimaryButton(
                            text = "No Show",
                            onClick = { onQueueAction("no_show", JSONObject()) },
                            enabled = !state.busy && lockSeconds == 0 && queue.serving,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    BanrPrimaryButton(
                        text = "Pause",
                        onClick = { onQueueAction("pause", JSONObject()) },
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (queue.status == "paused") {
                    BanrPrimaryButton(
                        text = "Resume",
                        onClick = { onQueueAction("resume", JSONObject()) },
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (queue.status != "closed") {
                    BanrPrimaryButton(
                        text = "Close OPD",
                        onClick = onRequestClose,
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (preStart) {
            var delayExpanded by remember { mutableStateOf(false) }
            var selectedDelay by remember { mutableStateOf("") }
            val delayOptions = listOf(5, 10, 15, 20, 25, 30)

            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                Text("Doctor Delay", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(10.dp))
                ExposedDropdownMenuBox(
                    expanded = delayExpanded,
                    onExpandedChange = { delayExpanded = !delayExpanded }
                ) {
                    OutlinedTextField(
                        value = if (selectedDelay.isBlank()) "Choose minutes" else "$selectedDelay min",
                        onValueChange = {},
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = delayExpanded) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = InputSurface,
                            unfocusedContainerColor = InputSurface
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = delayExpanded,
                        onDismissRequest = { delayExpanded = false }
                    ) {
                        delayOptions.forEach { mins ->
                            DropdownMenuItem(
                                text = { Text("$mins min") },
                                onClick = {
                                    selectedDelay = mins.toString()
                                    delayExpanded = false
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                BanrPrimaryButton(
                    text = "Update Start Time",
                    onClick = {
                        selectedDelay.toIntOrNull()?.let { mins ->
                            onQueueAction("late", JSONObject().put("delay_minutes", mins))
                            selectedDelay = ""
                        }
                    },
                    enabled = !state.busy && selectedDelay.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (queue.status != "closed") {
            var walkinName by rememberSaveable { mutableStateOf("") }
            var walkinMobile by rememberSaveable { mutableStateOf("") }
            var walkinAge by rememberSaveable { mutableStateOf("") }
            var walkinSex by rememberSaveable { mutableStateOf("") }
            var sexExpanded by remember { mutableStateOf(false) }

            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                Text("Add Walk-in", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = walkinName,
                    onValueChange = { if (it.length <= 80) walkinName = it },
                    label = { Text("Patient name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = InputSurface,
                        unfocusedContainerColor = InputSurface
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = walkinMobile,
                    onValueChange = { walkinMobile = it },
                    label = { Text("Mobile number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = InputSurface,
                        unfocusedContainerColor = InputSurface
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                ExposedDropdownMenuBox(
                    expanded = sexExpanded,
                    onExpandedChange = { sexExpanded = !sexExpanded }
                ) {
                    OutlinedTextField(
                        value = walkinSex.ifBlank { "Select sex" },
                        onValueChange = {},
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sexExpanded) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = InputSurface,
                            unfocusedContainerColor = InputSurface
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = sexExpanded,
                        onDismissRequest = { sexExpanded = false }
                    ) {
                        listOf("Female", "Male", "Intersex", "Prefer not to say").forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt) },
                                onClick = {
                                    walkinSex = opt
                                    sexExpanded = false
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = walkinAge,
                    onValueChange = { if (it.length <= 3) walkinAge = it.filter(Char::isDigit) },
                    label = { Text("Age") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = InputSurface,
                        unfocusedContainerColor = InputSurface
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                BanrPrimaryButton(
                    text = "Add Walk-in",
                    onClick = {
                        val payload = JSONObject()
                            .put("name", walkinName.trim())
                            .put("mobile", walkinMobile.trim())
                            .put("sex", walkinSex)
                            .put("age", walkinAge.toIntOrNull() ?: -1)
                        onQueueAction("walkin", payload)
                        walkinName = ""
                        walkinMobile = ""
                        walkinAge = ""
                        walkinSex = ""
                    },
                    enabled = !state.busy && walkinName.isNotBlank() && walkinMobile.isNotBlank() &&
                        walkinSex.isNotBlank() && walkinAge.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "provider_add_walkin_button"
                )
            }
        }

        BanrRaisedCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("provider_session_appointments_card")
        ) {
            Text("Session Queue", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(8.dp))
            if (state.sessionAppointments.isEmpty()) {
                Text(
                    text = "No patients booked for this doctor session yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.sessionAppointments.forEach { appt ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${BanrFormat.tokenLabel(appt.token)} · ${appt.patientName}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${appt.source.replaceFirstChar { it.uppercase() }}${appt.patientAge?.let { " · $it y" } ?: ""}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = appt.status.replace('_', ' ').replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderOnboardingApplicationCard(
    busy: Boolean,
    onSubmitOnboarding: (String, String, String, String, String, String, String, String, String) -> Unit
) {
    var facilityType by rememberSaveable { mutableStateOf("Clinic") }
    var facilityName by rememberSaveable { mutableStateOf("") }
    var area by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var hours by rememberSaveable { mutableStateOf("9:00 AM - 8:00 PM") }
    var contact by rememberSaveable { mutableStateOf("") }
    var doctorName by rememberSaveable { mutableStateOf("") }
    var doctorSpecialty by rememberSaveable { mutableStateOf("General") }
    var doctorFee by rememberSaveable { mutableStateOf("500") }

    BanrRaisedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("provider_onboarding_card")
    ) {
        Text("Apply for Facility Onboarding", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Submit your clinic or hospital details for Super Admin approval.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BanrChip(
                label = "Clinic",
                selected = facilityType == "Clinic",
                onClick = { facilityType = "Clinic" },
                modifier = Modifier.weight(1f)
            )
            BanrChip(
                label = "Hospital",
                selected = facilityType == "Hospital",
                onClick = { facilityType = "Hospital" },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        ProviderField("Facility name", facilityName) { facilityName = it }
        ProviderField("Locality / Area", area) { area = it }
        ProviderField("Address", address) { address = it }
        ProviderField("Opening hours", hours) { hours = it }
        ProviderField("Public contact", contact) { contact = it }
        ProviderField("Lead doctor name", doctorName) { doctorName = it }
        ProviderField("Specialty", doctorSpecialty) { doctorSpecialty = it }
        ProviderField("Consultation fee (₹)", doctorFee, KeyboardType.Number) { doctorFee = it }
        Spacer(modifier = Modifier.height(8.dp))
        BanrPrimaryButton(
            text = "Submit Onboarding Request",
            onClick = {
                onSubmitOnboarding(
                    facilityName,
                    facilityType,
                    area,
                    address,
                    hours,
                    contact,
                    doctorName,
                    doctorSpecialty,
                    doctorFee
                )
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
            testTag = "submit_onboarding_button"
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProviderSettingsSection(
    facility: Facility,
    doctor: Doctor?,
    session: OpdSession?,
    singleDoctorClinic: Boolean,
    busy: Boolean,
    onSaveFacility: (String, String, String, String, String) -> Unit,
    onSaveDoctor: (String?, String, String, String, String) -> Unit,
    onDeleteDoctor: () -> Unit,
    onSaveSession: (String?, String, String, String, String) -> Unit,
    onOpenPatientWalkIn: () -> Unit
) {
    var facName by rememberSaveable(facility.id) { mutableStateOf(facility.name) }
    var facArea by rememberSaveable(facility.id) { mutableStateOf(facility.area) }
    var facAddress by rememberSaveable(facility.id) { mutableStateOf(facility.address) }
    var facHours by rememberSaveable(facility.id) { mutableStateOf(facility.hours) }
    var facContact by rememberSaveable(facility.id) { mutableStateOf(facility.contact.orEmpty()) }

    var newDocName by rememberSaveable { mutableStateOf("") }
    var newDocSpec by rememberSaveable { mutableStateOf("") }
    var newDocFee by rememberSaveable { mutableStateOf("500") }
    var newDocMins by rememberSaveable { mutableStateOf("10") }

    var editDocName by rememberSaveable(doctor?.id) { mutableStateOf(doctor?.name.orEmpty()) }
    var editDocSpec by rememberSaveable(doctor?.id) { mutableStateOf(doctor?.specialty.orEmpty()) }
    var editDocFee by rememberSaveable(doctor?.id) { mutableStateOf(doctor?.fee?.toString().orEmpty()) }
    var editDocMins by rememberSaveable(doctor?.id) { mutableStateOf(doctor?.consultationMinutes?.toString().orEmpty()) }

    val defaultStart = remember { BanrTime.istInputString(System.currentTimeMillis() + 3_600_000L) }
    val defaultEnd = remember { BanrTime.istInputString(System.currentTimeMillis() + 14_400_000L) }
    var sessName by rememberSaveable { mutableStateOf("Morning") }
    var sessStarts by rememberSaveable { mutableStateOf(defaultStart) }
    var sessEnds by rememberSaveable { mutableStateOf(defaultEnd) }
    var sessCap by rememberSaveable { mutableStateOf("18") }
    var sessNameExpanded by remember { mutableStateOf(false) }

    val canEditSession = session != null &&
        session.status in listOf("scheduled", "late") &&
        session.bookedCount == 0 &&
        (BanrTime.parseIsoMillis(session.startsAt) ?: 0L) > System.currentTimeMillis()

    var editSessName by rememberSaveable(session?.id) { mutableStateOf(session?.name ?: "Morning") }
    var editSessStarts by rememberSaveable(session?.id) {
        mutableStateOf(
            BanrTime.parseIsoMillis(session?.startsAt)?.let { BanrTime.istInputString(it) } ?: defaultStart
        )
    }
    var editSessEnds by rememberSaveable(session?.id) {
        mutableStateOf(
            BanrTime.parseIsoMillis(session?.endsAt)?.let { BanrTime.istInputString(it) } ?: defaultEnd
        )
    }
    var editSessCap by rememberSaveable(session?.id) { mutableStateOf(session?.capacity?.toString() ?: "18") }
    var editSessNameExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "Facility Settings",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground
        )

        BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
            Text("Facility Profile", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(10.dp))
            ProviderField("Facility name", facName) { facName = it }
            ProviderField("Locality", facArea) { facArea = it }
            ProviderField("Address", facAddress) { facAddress = it }
            ProviderField("Opening hours", facHours) { facHours = it }
            ProviderField("Public contact", facContact) { facContact = it }
            Spacer(modifier = Modifier.height(8.dp))
            BanrPrimaryButton(
                text = "Save Profile",
                onClick = { onSaveFacility(facName, facArea, facAddress, facHours, facContact) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (!singleDoctorClinic || doctor == null) {
            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                Text("Add Doctor", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(10.dp))
                ProviderField("Doctor name", newDocName) { newDocName = it }
                ProviderField("Specialty", newDocSpec) { newDocSpec = it }
                ProviderField("Consultation fee (₹)", newDocFee, KeyboardType.Number) { newDocFee = it }
                ProviderField("Average consultation (minutes)", newDocMins, KeyboardType.Number) { newDocMins = it }
                Spacer(modifier = Modifier.height(8.dp))
                BanrPrimaryButton(
                    text = "Add Doctor",
                    onClick = {
                        onSaveDoctor(null, newDocName, newDocSpec, newDocFee, newDocMins)
                        newDocName = ""
                        newDocSpec = ""
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (doctor != null) {
            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                Text("Edit Selected Doctor", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(10.dp))
                ProviderField("Doctor name", editDocName) { editDocName = it }
                ProviderField("Specialty", editDocSpec) { editDocSpec = it }
                ProviderField("Consultation fee (₹)", editDocFee, KeyboardType.Number) { editDocFee = it }
                ProviderField("Average consultation (minutes)", editDocMins, KeyboardType.Number) { editDocMins = it }
                Spacer(modifier = Modifier.height(8.dp))
                BanrPrimaryButton(
                    text = "Save Doctor",
                    onClick = { onSaveDoctor(doctor.id, editDocName, editDocSpec, editDocFee, editDocMins) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(onClick = onDeleteDoctor) {
                    Text("Delete Selected Doctor")
                }
            }

            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                Text("Add OPD Session", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(10.dp))
                Text("OPD session", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(4.dp))
                ExposedDropdownMenuBox(
                    expanded = sessNameExpanded,
                    onExpandedChange = { sessNameExpanded = !sessNameExpanded }
                ) {
                    OutlinedTextField(
                        value = sessName,
                        onValueChange = {},
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sessNameExpanded) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = InputSurface,
                            unfocusedContainerColor = InputSurface
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = sessNameExpanded,
                        onDismissRequest = { sessNameExpanded = false }
                    ) {
                        listOf("Morning", "Evening").forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt) },
                                onClick = {
                                    sessName = opt
                                    sessNameExpanded = false
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                ProviderField("Starts (YYYY-MM-DD HH:MM IST)", sessStarts) { sessStarts = it }
                ProviderField("Ends (YYYY-MM-DD HH:MM IST)", sessEnds) { sessEnds = it }
                ProviderField("Appointment limit", sessCap, KeyboardType.Number) { sessCap = it }
                Spacer(modifier = Modifier.height(8.dp))
                BanrPrimaryButton(
                    text = "Add Session",
                    onClick = { onSaveSession(null, sessName, sessStarts, sessEnds, sessCap) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (canEditSession && session != null) {
            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                Text("Edit Selected OPD", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(10.dp))
                ExposedDropdownMenuBox(
                    expanded = editSessNameExpanded,
                    onExpandedChange = { editSessNameExpanded = !editSessNameExpanded }
                ) {
                    OutlinedTextField(
                        value = editSessName,
                        onValueChange = {},
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = editSessNameExpanded) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = InputSurface,
                            unfocusedContainerColor = InputSurface
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = editSessNameExpanded,
                        onDismissRequest = { editSessNameExpanded = false }
                    ) {
                        listOf("Morning", "Evening").forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt) },
                                onClick = {
                                    editSessName = opt
                                    editSessNameExpanded = false
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                ProviderField("Starts (YYYY-MM-DD HH:MM IST)", editSessStarts) { editSessStarts = it }
                ProviderField("Ends (YYYY-MM-DD HH:MM IST)", editSessEnds) { editSessEnds = it }
                ProviderField("Appointment limit", editSessCap, KeyboardType.Number) { editSessCap = it }
                Spacer(modifier = Modifier.height(8.dp))
                BanrPrimaryButton(
                    text = "Save Session",
                    onClick = { onSaveSession(session.id, editSessName, editSessStarts, editSessEnds, editSessCap) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        BanrRaisedCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(18.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Facility QR", style = MaterialTheme.typography.titleLarge)
                val qrUrl = "banr://facility/${facility.id}"
                QrCodeImage(content = qrUrl)
                Text(
                    text = qrUrl,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                BanrPrimaryButton(
                    text = "Open Patient Entry",
                    onClick = onOpenPatientWalkIn,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "open_patient_qr_entry"
                )
            }
        }
    }
}

@Composable
private fun ProviderField(
    label: String,
    value: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    onValueChange: (String) -> Unit
) {
    Column(modifier = Modifier.padding(bottom = 8.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = InputSurface,
                unfocusedContainerColor = InputSurface
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
