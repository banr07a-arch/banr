package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.ui.components.BanrChip
import com.example.ui.components.BanrNoticeBanner
import com.example.ui.components.BanrPrimaryButton
import com.example.ui.components.BanrRaisedCard
import com.example.ui.theme.InputSurface
import com.example.ui.viewmodel.BanrUiState
import androidx.compose.foundation.shape.RoundedCornerShape

@Composable
fun AccountScreen(
    state: BanrUiState,
    onSaveProfile: (String, String, String) -> Unit,
    onSubmitSupport: (String, String, String) -> Unit = { _, _, _ -> },
    onSignOut: () -> Unit,
    onLogin: () -> Unit,
    onOpenResource: (String) -> Unit,
    onOpenProviderPortal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val initialProfile = state.profile
    var name by rememberSaveable(initialProfile?.name, state.isSignedIn) {
        mutableStateOf(initialProfile?.name.orEmpty())
    }
    var age by rememberSaveable(initialProfile?.age, state.isSignedIn) {
        mutableStateOf(if (initialProfile != null && initialProfile.age > 0) initialProfile.age.toString() else "")
    }
    var sex by rememberSaveable(initialProfile?.sex, state.isSignedIn) {
        mutableStateOf(initialProfile?.sex.orEmpty())
    }
    var supportSubject by rememberSaveable { mutableStateOf("") }
    var supportMessage by rememberSaveable { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Account",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (!state.accountError.isNullOrBlank()) {
            item { BanrNoticeBanner(text = state.accountError, isError = true) }
        }

        item {
            if (state.isSignedIn) {
                BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                    val acctStatus = state.profile?.accountStatus ?: "active"
                    if (acctStatus != "active") {
                        val reason = state.profile?.statusReason?.takeIf { it.isNotBlank() }
                        val msg = buildString {
                            append("Account status: ${acctStatus.replaceFirstChar { it.uppercase() }}")
                            if (reason != null) append(" · $reason")
                        }
                        BanrNoticeBanner(
                            text = msg,
                            isError = acctStatus == "suspended",
                            isWarning = acctStatus == "restricted"
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    PatientProfileFields(
                        name = name,
                        onNameChange = { name = it },
                        age = age,
                        onAgeChange = { age = it },
                        sex = sex,
                        onSexChange = { sex = it },
                        readOnlyEmail = state.currentUser?.email.orEmpty()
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
                        text = "Save Profile",
                        onClick = { onSaveProfile(name, age, sex) },
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "save_profile_button"
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("signout_button")
                    ) {
                        Text("Sign Out", textDecoration = TextDecoration.Underline)
                    }
                }
            } else {
                BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Sign in to manage your patient profile and bookings.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    BanrPrimaryButton(
                        text = "Email Login",
                        onClick = onLogin,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "account_login_button"
                    )
                }
            }
        }

        if (state.isSignedIn) {
            item {
                BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Account Support", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Need help with a booking, token, or account restriction? Send a request to support.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = supportSubject,
                        onValueChange = { if (it.length <= 120) supportSubject = it },
                        label = { Text("Subject") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = InputSurface,
                            unfocusedContainerColor = InputSurface
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("support_subject_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = supportMessage,
                        onValueChange = { if (it.length <= 1000) supportMessage = it },
                        label = { Text("How can we help?") },
                        minLines = 2,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = InputSurface,
                            unfocusedContainerColor = InputSurface
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("support_message_input")
                    )
                    if (!state.supportErrorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        BanrNoticeBanner(text = state.supportErrorMessage, isError = true)
                    }
                    if (!state.supportStatusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        BanrNoticeBanner(text = state.supportStatusMessage, isSuccess = true)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    BanrPrimaryButton(
                        text = "Send Support Request",
                        onClick = {
                            onSubmitSupport("general", supportSubject, supportMessage)
                            if (supportSubject.trim().length >= 2 && supportMessage.trim().length >= 4) {
                                supportSubject = ""
                                supportMessage = ""
                            }
                        },
                        enabled = !state.supportSubmitting,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "submit_support_button"
                    )
                    if (state.supportTickets.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Recent requests", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.supportTickets.take(5).forEach { ticket ->
                                Column {
                                    Text(
                                        text = "${ticket.subject} · ${ticket.status.replace('_', ' ')}",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    if (!ticket.adminResponse.isNullOrBlank()) {
                                        Text(
                                            text = "Reply: ${ticket.adminResponse}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                Text("Clinic & Hospital Staff", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Manage live OPD tokens, walk-ins, doctor delays, schedules, and facility QR codes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                BanrPrimaryButton(
                    text = "Open Provider Portal",
                    onClick = onOpenProviderPortal,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "open_provider_portal_button"
                )
            }
        }

        item {
            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                Text("Account resources", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "help" to "Help Center",
                        "privacy" to "Privacy Policy",
                        "refund" to "Refund Policy",
                        "about" to "About BANR"
                    ).forEach { (route, label) ->
                        BanrChip(
                            label = label,
                            selected = false,
                            onClick = { onOpenResource(route) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("resource_$route")
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
fun HelpCenterScreen(
    state: BanrUiState = BanrUiState(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Help Center",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        items(state.helpFaqs) { item ->
            var expanded by remember { mutableStateOf(false) }
            BanrRaisedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.question,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null
                    )
                }
                AnimatedVisibility(visible = expanded) {
                    Text(
                        text = item.answer,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            }
        }
        item {
            if (state.supportEmail.isNotBlank()) {
                BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = {
                        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${state.supportEmail}"))
                        context.startActivity(intent)
                    }) {
                        Text("BANR support ${state.supportEmail}")
                    }
                }
            } else {
                BanrNoticeBanner(
                    text = "For help with an existing visit, contact your clinic or hospital reception."
                )
            }
        }
    }
}

@Composable
fun PrivacyPolicyScreen(
    state: BanrUiState = BanrUiState(),
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Privacy Policy",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        item {
            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    state.privacySections.forEach { section ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = section.heading,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = section.copy,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RefundPolicyScreen(
    state: BanrUiState = BanrUiState(),
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Refund Policy",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        item {
            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                if (state.refundTerms.isEmpty()) {
                    BanrNoticeBanner(text = "Draft · Refund terms are awaiting approval.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        state.refundTerms.forEach { term ->
                            Text(text = term, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AboutBanrScreen(modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "About BANR",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        item {
            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "BANR helps you find clinics and hospitals in your area, choose a doctor and book an available OPD visit.",
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "After booking, open Appointments to find your visit or My Token to see your token, the latest queue status and an estimated wait when available.",
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
    }
}

@Composable
fun ExpertQaScreen(
    state: BanrUiState = BanrUiState(),
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Expert Q&A",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        val verifiedAnswers = state.expertAnswers.filter { it.review?.verified == true }
        if (verifiedAnswers.isEmpty()) {
            item {
                BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No reviewed answers are available yet.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        } else {
            items(verifiedAnswers) { answer ->
                BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                    if (answer.topic.isNotBlank()) {
                        Text(
                            text = answer.topic,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Text(
                        text = answer.question,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = answer.answer,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    answer.review?.let { rev ->
                        if (rev.name.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Reviewed by ${rev.name}${if (rev.credential.isNotBlank()) " · ${rev.credential}" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
