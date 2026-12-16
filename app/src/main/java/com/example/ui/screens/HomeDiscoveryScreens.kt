package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.content.PatientContent
import com.example.data.location.ForegroundLocationFetcher
import com.example.data.location.ForegroundLocationResult
import com.example.data.model.BanrFormat
import com.example.data.model.BanrTime
import com.example.data.model.Facility
import com.example.data.model.OpdSession
import com.example.data.model.PromotionSlide
import com.example.ui.components.BanrChip
import com.example.ui.components.BanrNoticeBanner
import com.example.ui.components.BanrPrimaryButton
import com.example.ui.components.BanrRaisedCard
import com.example.ui.theme.AlertContainerLight
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.DeepTeal
import com.example.ui.theme.MutedTeal
import com.example.ui.theme.PaleBorder
import com.example.ui.theme.PoppinsFontFamily
import com.example.ui.theme.SoftAqua
import com.example.ui.theme.SuccessContainerLight
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TealCharcoal
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainerLight
import com.example.ui.viewmodel.BanrUiState
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    state: BanrUiState,
    onSearchChange: (String) -> Unit,
    onClearFilter: () -> Unit,
    onSelectCategory: (String) -> Unit,
    onOpenLocation: () -> Unit,
    onOpenSpecialties: () -> Unit,
    onOpenFacility: (String) -> Unit,
    onOpenExperts: () -> Unit,
    onRetryCatalog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val filtered = remember(
        state.facilities,
        state.searchQuery,
        state.selectedCategory,
        state.locationName,
        state.detectedLat,
        state.detectedLon
    ) {
        state.filteredFacilities()
    }
    val hasFilter = state.searchQuery.isNotBlank() || state.selectedCategory.isNotBlank()
    val locationLabel = state.locationName.ifBlank { stringResource(R.string.select_location) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Home",
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                BanrRaisedCard(
                    onClick = onOpenLocation,
                    cornerRadius = 15,
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .widthIn(max = 220.dp)
                        .testTag("location_picker_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = "Location",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = locationLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        item {
            BanrRaisedCard(
                cornerRadius = 25,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.search_placeholder),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(
                                    imageVector = Icons.Filled.Clear,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        cursorColor = MaterialTheme.colorScheme.primary,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_search_input")
                )
            }
        }

        item {
            HomeBannerPager(
                slides = state.homeBanners,
                bannerImages = state.bannerImages
            )
        }

        item {
            SectionHeaderRow(
                title = "Find Doctor by Specialist",
                actionLabel = "View All",
                onAction = onOpenSpecialties
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                SpecialistTile(
                    label = "General",
                    icon = Icons.Filled.MedicalServices,
                    onClick = { onSelectCategory("General") },
                    modifier = Modifier.weight(1f)
                )
                SpecialistTile(
                    label = "Physician",
                    icon = Icons.Filled.Person,
                    onClick = { onSelectCategory("Physician") },
                    modifier = Modifier.weight(1f)
                )
                SpecialistTile(
                    label = "Dentist",
                    icon = Icons.Filled.HealthAndSafety,
                    onClick = { onSelectCategory("Dentist") },
                    modifier = Modifier.weight(1f)
                )
                SpecialistTile(
                    label = "Gynae",
                    icon = Icons.Filled.LocalHospital,
                    onClick = { onSelectCategory("Gynae") },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (state.catalogError != null) {
            item {
                BanrNoticeBanner(text = state.catalogError, isError = true)
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(onClick = onRetryCatalog) {
                    Text("Retry", textDecoration = TextDecoration.Underline)
                }
            }
        } else if (state.facilities.isEmpty() && !state.isInitializing) {
            item {
                BanrRaisedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("empty_facilities_card")
                ) {
                    Text(
                        text = "No facilities are listed yet.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        } else if (hasFilter) {
            item {
                SectionHeaderRow(
                    title = state.selectedCategory.ifBlank { "Search results" },
                    actionLabel = "Clear",
                    onAction = onClearFilter
                )
            }
            if (filtered.isEmpty()) {
                item {
                    BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No clinics or hospitals match your search.",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        if (state.locationName.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            TextButton(onClick = onOpenLocation, contentPadding = PaddingValues(0.dp)) {
                                Text(
                                    text = "Change location (${state.locationName})",
                                    textDecoration = TextDecoration.Underline
                                )
                            }
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }) { facility ->
                    FacilityListCard(
                        facility = facility,
                        onClick = { onOpenFacility(facility.id) }
                    )
                }
            }
        } else {
            val clinics = filtered.filter { it.type.equals("Clinic", ignoreCase = true) }
            val hospitals = filtered.filter { it.type.equals("Hospital", ignoreCase = true) }

            item {
                SectionHeaderRow(
                    title = "Nearest Clinic",
                    actionLabel = "View More",
                    onAction = { onSelectCategory("Clinic") }
                )
            }
            if (clinics.isEmpty()) {
                item {
                    Text(
                        text = if (state.locationName.isNotBlank()) {
                            "No listings in ${state.locationName}."
                        } else {
                            "No listings in this area."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(clinics, key = { "clinic-${it.id}" }) { facility ->
                    FacilityListCard(
                        facility = facility,
                        onClick = { onOpenFacility(facility.id) }
                    )
                }
            }

            item {
                SectionHeaderRow(
                    title = "Nearest Hospital",
                    actionLabel = "View More",
                    onAction = { onSelectCategory("Hospital") }
                )
            }
            if (hospitals.isEmpty()) {
                item {
                    Text(
                        text = if (state.locationName.isNotBlank()) {
                            "No listings in ${state.locationName}."
                        } else {
                            "No listings in this area."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(hospitals, key = { "hosp-${it.id}" }) { facility ->
                    FacilityListCard(
                        facility = facility,
                        onClick = { onOpenFacility(facility.id) }
                    )
                }
            }
        }

        item {
            SectionHeaderRow(
                title = "Expert Q&A",
                actionLabel = "View All",
                onAction = onOpenExperts
            )
            Spacer(modifier = Modifier.height(6.dp))
            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                val topAnswer = state.expertAnswers.firstOrNull { it.review?.verified == true }
                if (topAnswer == null) {
                    Text(
                        text = "No reviewed answers are available yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = topAnswer.question,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = topAnswer.answer,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun HomeBannerPager(
    slides: List<PromotionSlide> = PatientContent.PROMOTIONS,
    bannerImages: Map<String, ByteArray> = emptyMap()
) {
    val safeSlides = slides.ifEmpty { PatientContent.PROMOTIONS }
    val pageCount = 1 + safeSlides.size
    val pagerState = rememberPagerState(pageCount = { pageCount })
    val scope = rememberCoroutineScope()

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(
            state = pagerState,
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 152.dp),
                shape = RoundedCornerShape(20.dp),
                color = SoftAqua,
                border = BorderStroke(1.dp, PaleBorder),
                shadowElevation = 2.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp)
                ) {
                    if (page == 0) {
                        Image(
                            painter = painterResource(R.drawable.hero_banner),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .width(150.dp)
                                .height(118.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .alpha(0.95f)
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth(0.7f)
                                .align(Alignment.CenterStart)
                        ) {
                            Text(
                                text = buildAnnotatedString {
                                    append("Skip the Wait,\nBook Your OPD\nwith ")
                                    withStyle(SpanStyle(color = DeepTeal, fontWeight = FontWeight.Black)) {
                                        append("BANR")
                                    }
                                },
                                fontFamily = PoppinsFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 22.sp,
                                lineHeight = 26.sp,
                                color = TealCharcoal
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "✓ Live Token  ✓ Wait Time  ✓ Easy Booking",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedTeal
                            )
                        }
                    } else {
                        val slide = safeSlides[page - 1]
                        val imageBytes = slide.imageUrl?.let { bannerImages[it] }
                        val decodedImage = remember(slide.imageUrl, imageBytes) {
                            imageBytes?.let { bytes ->
                                runCatching {
                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                                }.getOrNull()
                            }
                        }
                        if (decodedImage != null) {
                            Image(
                                bitmap = decodedImage,
                                contentDescription = slide.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .width(120.dp)
                                    .height(100.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth(if (decodedImage != null) 0.68f else 1f)
                                .align(Alignment.CenterStart),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = slide.title,
                                fontFamily = PoppinsFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 22.sp,
                                lineHeight = 26.sp,
                                color = TealCharcoal
                            )
                            Text(
                                text = slide.description,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MutedTeal
                            )
                            if (slide.sponsored) {
                                Text(
                                    text = "Sponsored",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepTeal
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(pageCount) { index ->
                val selected = pagerState.currentPage == index
                Box(
                    modifier = Modifier
                        .size(width = 24.dp, height = 24.dp)
                        .clip(CircleShape)
                        .clickable {
                            scope.launch { pagerState.animateScrollToPage(index) }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (selected) DeepTeal else PaleBorder)
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onAction) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                textDecoration = TextDecoration.Underline
            )
        }
    }
}

@Composable
private fun SpecialistTile(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BanrRaisedCard(
        onClick = onClick,
        cornerRadius = 15,
        contentPadding = PaddingValues(vertical = 12.dp, horizontal = 4.dp),
        modifier = modifier
            .heightIn(min = 76.dp)
            .testTag("specialist_$label")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun FacilityListCard(
    facility: Facility,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coverRes = if (facility.type.equals("Hospital", ignoreCase = true)) {
        R.drawable.hospital_cover
    } else {
        R.drawable.clinic_cover
    }
    val subtitle = listOfNotNull(
        facility.area.ifBlank { facility.address }.takeIf { it.isNotBlank() },
        facility.distance.takeIf { it.isNotBlank() },
        facility.hours.takeIf { it.isNotBlank() }
    ).joinToString(" · ")
    val specialties = facility.doctors.joinToString(", ") { it.specialty }

    BanrRaisedCard(
        onClick = onClick,
        cornerRadius = 19,
        contentPadding = PaddingValues(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("facility_card_${facility.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(coverRes),
                contentDescription = facility.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 88.dp, height = 74.dp)
                    .clip(RoundedCornerShape(13.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = facility.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (specialties.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SoftAqua,
                        border = BorderStroke(1.dp, PaleBorder)
                    ) {
                        Text(
                            text = specialties,
                            style = MaterialTheme.typography.labelSmall,
                            color = TealCharcoal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun FacilityDetailScreen(
    state: BanrUiState,
    onBookDoctor: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val facility = state.selectedFacility
    if (facility == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Facility not found.")
        }
        return
    }
    val context = LocalContext.current
    val coverRes = if (facility.type.equals("Hospital", ignoreCase = true)) {
        R.drawable.hospital_cover
    } else {
        R.drawable.clinic_cover
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = facility.name,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        item {
            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                Image(
                    painter = painterResource(coverRes),
                    contentDescription = facility.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = facility.address.ifBlank { facility.area },
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = facility.hours,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!facility.contact.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Contact: ${facility.contact}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (facility.address.isNotBlank() || facility.latitude != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = {
                            val q = if (facility.latitude != null && facility.longitude != null) {
                                "${facility.latitude},${facility.longitude}"
                            } else {
                                facility.address.ifBlank { facility.area }
                            }
                            val uri = Uri.parse("https://www.google.com/maps/search/?api=1&query=${Uri.encode(q)}")
                            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                        },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(
                            text = "Get Directions",
                            style = MaterialTheme.typography.labelLarge,
                            textDecoration = TextDecoration.Underline
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = "Doctors at ${facility.name}",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (facility.doctors.isEmpty()) {
            item {
                BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No doctors or OPD sessions are listed at this clinic yet.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        } else {
            items(facility.doctors.indices.toList(), key = { idx -> facility.doctors[idx].id }) { index ->
                val doctor = facility.doctors[index]
                val opdBadge = rememberDoctorOpdStatus(
                    doctorId = doctor.id,
                    sessions = state.facilityTodaySessions,
                    hasError = state.facilityStatusError
                )

                BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = doctor.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${doctor.specialty} · ₹${doctor.fee}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (opdBadge.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val badgeBg = when {
                            opdBadge.startsWith("OPD Live") -> SuccessContainerLight
                            opdBadge.startsWith("OPD Paused") || opdBadge.startsWith("OPD Delayed") -> WarningContainerLight
                            opdBadge.startsWith("OPD closed") || opdBadge.contains("unavailable") -> AlertContainerLight
                            else -> SoftAqua
                        }
                        val badgeFg = when {
                            opdBadge.startsWith("OPD Live") -> SuccessGreen
                            opdBadge.startsWith("OPD Paused") || opdBadge.startsWith("OPD Delayed") -> WarningAmber
                            opdBadge.startsWith("OPD closed") || opdBadge.contains("unavailable") -> AlertCrimson
                            else -> TealCharcoal
                        }
                        val badgeBorder = when {
                            opdBadge.startsWith("OPD Live") -> SuccessGreen.copy(alpha = 0.25f)
                            opdBadge.startsWith("OPD Paused") || opdBadge.startsWith("OPD Delayed") -> WarningAmber.copy(alpha = 0.25f)
                            opdBadge.startsWith("OPD closed") || opdBadge.contains("unavailable") -> AlertCrimson.copy(alpha = 0.25f)
                            else -> PaleBorder
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = badgeBg,
                            border = BorderStroke(1.dp, badgeBorder)
                        ) {
                            Text(
                                text = opdBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeFg,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    BanrPrimaryButton(
                        text = "Book Appointment",
                        onClick = { onBookDoctor(index) },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "book_doctor_$index"
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

private fun rememberDoctorOpdStatus(
    doctorId: String,
    sessions: List<OpdSession>?,
    hasError: Boolean
): String {
    if (sessions == null) return "Checking today's OPD…"
    if (hasError) return "Today's OPD status unavailable"
    val today = sessions.filter { it.doctorId == doctorId }
    val now = System.currentTimeMillis()
    val current = today.firstOrNull {
        val s = BanrTime.parseIsoMillis(it.startsAt) ?: 0L
        val e = BanrTime.parseIsoMillis(it.endsAt) ?: 0L
        s <= now && now < e && it.status != "closed"
    }
    val upcoming = today.firstOrNull {
        val s = BanrTime.parseIsoMillis(it.startsAt) ?: 0L
        s > now && it.status != "closed"
    }
    val session = current ?: upcoming
        ?: return if (today.isNotEmpty()) "OPD closed for today" else "No OPD scheduled today"
    val status = if (current != null) {
        when (session.status) {
            "open" -> "OPD Live"
            "paused" -> "OPD Paused"
            "late" -> "OPD Delayed"
            else -> "OPD Not Started"
        }
    } else {
        "OPD Scheduled"
    }
    val hours = BanrFormat.sessionHours(session, true)
    val avail = if (today.any { BanrFormat.isSessionAvailable(it, true) }) {
        "Today's booking available"
    } else {
        "Fully booked today"
    }
    return "$status · $hours · $avail"
}

@Composable
fun LocationScreen(
    state: BanrUiState,
    onSearchLocations: (String) -> Unit,
    onSelectLocation: (String) -> Unit,
    onClearLocation: () -> Unit,
    onLocationDetecting: () -> Unit,
    onReverseGeocode: (Double, Double) -> Unit,
    onLocationError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var needsLocationSettingsButton by remember { mutableStateOf(false) }
    var needsAppPermissionsButton by remember { mutableStateOf(false) }

    fun keptAreaSuffix(): String =
        if (state.locationName.isNotBlank()) " Keeping ${state.locationName}." else ""

    val retryAfterResolutionRef = remember { arrayOf<(() -> Unit)?>(null) }

    val resolutionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        if (activityResult.resultCode == Activity.RESULT_OK) {
            retryAfterResolutionRef.firstOrNull()?.invoke()
        } else {
            needsLocationSettingsButton = true
            needsAppPermissionsButton = false
            onLocationError(
                "Device location remained turned off.${keptAreaSuffix()} Turn on Location or search for an Indian locality or PIN below."
            )
        }
    }

    fun fetchFreshForegroundLocation(hasFine: Boolean, hasCoarse: Boolean) {
        coroutineScope.launch {
            needsLocationSettingsButton = false
            needsAppPermissionsButton = false
            onLocationDetecting()
            when (
                val result = ForegroundLocationFetcher.fetchFreshForegroundFix(
                    context = context,
                    hasFinePermission = hasFine,
                    hasCoarsePermission = hasCoarse
                )
            ) {
                is ForegroundLocationResult.Fix -> {
                    onReverseGeocode(result.latitude, result.longitude)
                }
                is ForegroundLocationResult.ResolutionRequired -> {
                    try {
                        resolutionLauncher.launch(IntentSenderRequest.Builder(result.resolution).build())
                    } catch (_: Exception) {
                        needsLocationSettingsButton = true
                        onLocationError(
                            "Could not open Location settings.${keptAreaSuffix()} Enable GPS or search for an Indian locality or PIN below."
                        )
                    }
                }
                ForegroundLocationResult.ProvidersDisabled -> {
                    needsLocationSettingsButton = true
                    onLocationError(
                        "GPS/location services are turned off.${keptAreaSuffix()} Enable GPS or search for an Indian locality or PIN below."
                    )
                }
                ForegroundLocationResult.Uncertain -> {
                    onLocationError(
                        "Could not get a fresh GPS fix right now.${keptAreaSuffix()} Search for an Indian locality or PIN below."
                    )
                }
            }
        }
    }

    retryAfterResolutionRef[0] = {
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCoarse) {
            fetchFreshForegroundLocation(hasFine = hasFine, hasCoarse = hasCoarse)
        } else {
            needsAppPermissionsButton = true
            onLocationError(
                "Location permission is required.${keptAreaSuffix()} Search for an Indian locality or PIN below."
            )
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarseGranted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (fineGranted || coarseGranted) {
            needsAppPermissionsButton = false
            fetchFreshForegroundLocation(hasFine = fineGranted, hasCoarse = coarseGranted)
        } else {
            needsAppPermissionsButton = true
            onLocationError(
                "Location permission denied.${keptAreaSuffix()} Search for an Indian locality or PIN instead."
            )
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Change Location",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        item {
            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                if (state.locationName.isNotBlank()) {
                    Text(
                        text = "Selected area: ${state.locationName}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = onClearLocation,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.testTag("clear_location_button")
                    ) {
                        Text("Clear selected area", textDecoration = TextDecoration.Underline)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                BanrPrimaryButton(
                    text = "Use Current Location",
                    onClick = {
                        val hasFine = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.ACCESS_FINE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                        val hasCoarse = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasFine || hasCoarse) {
                            fetchFreshForegroundLocation(hasFine = hasFine, hasCoarse = hasCoarse)
                        } else {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    enabled = !state.locationLoading,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "use_current_location_button"
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MyLocation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Uses a fresh foreground GPS / Google Location fix and OpenStreetMap (Photon / Nominatim) to identify your locality.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text("Search Location", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Indian locality or 6-digit PIN (e.g. Mumbra, 400612)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearchLocations(query) }),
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
                        .testTag("location_search_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                BanrPrimaryButton(
                    text = "Search",
                    onClick = { onSearchLocations(query) },
                    enabled = !state.locationLoading,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "location_search_submit"
                )

                if (state.locationLoading) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = state.locationStatus ?: "Searching…",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else if (!state.locationStatus.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    BanrNoticeBanner(
                        text = state.locationStatus,
                        isError = state.locationStatus != "Choose a location.",
                        modifier = Modifier.testTag("location_status_text")
                    )
                    if (needsLocationSettingsButton) {
                        Spacer(modifier = Modifier.height(4.dp))
                        TextButton(
                            onClick = {
                                try {
                                    context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                } catch (_: Exception) {
                                }
                            },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.testTag("open_location_settings_button")
                        ) {
                            Text("Open Location Settings", textDecoration = TextDecoration.Underline)
                        }
                    } else if (needsAppPermissionsButton) {
                        Spacer(modifier = Modifier.height(4.dp))
                        TextButton(
                            onClick = {
                                try {
                                    val intent = Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", context.packageName, null)
                                    )
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                }
                            },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.testTag("open_app_permissions_button")
                        ) {
                            Text("Open App Permissions", textDecoration = TextDecoration.Underline)
                        }
                    }
                }

                if (state.locationResults.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.locationResults.forEach { item ->
                            val label = if (item.context.isNotBlank()) {
                                "${item.name} · ${item.context}"
                            } else {
                                item.name
                            }
                            BanrChip(
                                label = label,
                                selected = false,
                                onClick = { onSelectLocation(item.name) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SpecialtiesScreen(
    onSelectSpecialty: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Specialties",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        item {
            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PatientContent.SPECIALTIES.forEach { specialty ->
                        BanrChip(
                            label = specialty,
                            selected = false,
                            onClick = { onSelectSpecialty(specialty) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NotificationsScreen(modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.notifications_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        item {
            BanrRaisedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.notifications_empty),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
    }
}
