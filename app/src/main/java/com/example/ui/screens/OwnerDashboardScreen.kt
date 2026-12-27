package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddHome
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.ALL_FACILITIES
import com.example.model.EnquiryStatus
import com.example.model.FurnishingType
import com.example.model.ListingStatus
import com.example.model.PropertyEnquiry
import com.example.model.PropertyType
import com.example.model.RentalProperty
import com.example.model.SupportedLanguage
import com.example.model.UiState
import com.example.model.formatInr
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PropertyImage
import com.example.ui.components.formatFreshness
import com.example.ui.theme.SuccessGreen
import com.example.viewmodel.PalaseViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OwnerDashboardScreen(
    viewModel: PalaseViewModel,
    modifier: Modifier = Modifier
) {
    val ownerState by viewModel.ownerPropertiesState.collectAsStateWithLifecycle()
    val enquiriesState by viewModel.enquiriesState.collectAsStateWithLifecycle()
    val activeEnquiry by viewModel.activeEnquiry.collectAsStateWithLifecycle()
    val activeMessages by viewModel.activeEnquiryMessages.collectAsStateWithLifecycle()

    val listings = (ownerState as? UiState.Success)?.data.orEmpty()
    val enquiries = (enquiriesState as? UiState.Success)?.data.orEmpty()

    var activeTab by remember { mutableIntStateOf(0) }
    var showAddSheet by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Owner Hub",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Publish rentals, confirm availability & manage visits.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = { showAddSheet = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("add_property_button")
            ) {
                Icon(Icons.Filled.AddHome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(5.dp))
                Text("Add")
            }
        }

        TabRow(selectedTabIndex = activeTab) {
            Tab(
                selected = activeTab == 0,
                onClick = { activeTab = 0 },
                text = { Text("My Listings (${listings.size})") }
            )
            Tab(
                selected = activeTab == 1,
                onClick = { activeTab = 1 },
                text = { Text("Enquiries (${enquiries.size})") }
            )
        }

        if (activeTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (listings.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.HomeWork,
                            title = "No properties published yet",
                            subtitle = "Add your rental home with rent, advance, maintenance, and facilities so nearby tenants discover it immediately.",
                            action = {
                                Button(onClick = { showAddSheet = true }) {
                                    Text("Publish Your First Home")
                                }
                            }
                        )
                    }
                } else {
                    items(listings, key = { it.id }) { prop ->
                        OwnerListingCard(
                            property = prop,
                            onStatusChange = { status -> viewModel.updateListingStatus(prop.id, status) },
                            onReconfirm = { viewModel.reconfirmListing(prop.id) },
                            onDelete = { viewModel.deleteListing(prop.id) }
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (enquiries.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.MarkEmailRead,
                            title = "No enquiries yet",
                            subtitle = "Visit schedules and translated tenant messages will appear here in real time."
                        )
                    }
                } else {
                    items(enquiries, key = { it.id }) { enquiry ->
                        EnquiryCard(
                            enquiry = enquiry,
                            onOpenChat = { viewModel.openEnquiryThread(enquiry) },
                            onConfirm = {
                                viewModel.updateEnquiryStatus(enquiry.id, EnquiryStatus.CONFIRMED, "Visit confirmed by owner")
                            },
                            onClose = {
                                viewModel.updateEnquiryStatus(enquiry.id, EnquiryStatus.CLOSED, "Enquiry closed")
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        AddPropertySheet(
            onDismiss = { showAddSheet = false },
            onPublish = { prop ->
                viewModel.publishProperty(prop) { showAddSheet = false }
            }
        )
    }

    activeEnquiry?.let { enquiry ->
        var reply by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { viewModel.closeEnquiryThread() },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(enquiry.propertyTitle, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "Messages are auto-translated using Gemini AI",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(activeMessages, key = { it.id }) { msg ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(msg.senderName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(msg.originalText, style = MaterialTheme.typography.bodyMedium)
                                if (msg.translatedText != msg.originalText) {
                                    Text(
                                        text = "${msg.targetLang.uppercase()}: ${msg.translatedText}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = reply,
                        onValueChange = { reply = it },
                        placeholder = { Text("Send translated reply…") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    )
                    Button(
                        onClick = {
                            if (reply.isNotBlank()) {
                                viewModel.sendEnquiryTranslatedMessage(reply)
                                reply = ""
                            }
                        },
                        modifier = Modifier.height(52.dp)
                    ) {
                        Icon(Icons.Filled.Send, contentDescription = "Send reply")
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnerListingCard(
    property: RentalProperty,
    onStatusChange: (ListingStatus) -> Unit,
    onReconfirm: () -> Unit,
    onDelete: () -> Unit
) {
    val currentStatus = ListingStatus.fromRaw(property.listingStatus)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PropertyImage(
                    imageKey = property.imageKey,
                    contentDescription = property.title,
                    modifier = Modifier
                        .size(68.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(property.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${property.bhk} BHK · ${property.locality} · ${formatInr(property.monthlyRent)}/mo",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatFreshness(property.lastConfirmedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = SuccessGreen
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete listing")
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ListingStatus.entries.forEach { st ->
                    FilterChip(
                        selected = currentStatus == st,
                        onClick = { onStatusChange(st) },
                        label = { Text(st.label) }
                    )
                }
                OutlinedButton(onClick = onReconfirm, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Confirm Today")
                }
            }
        }
    }
}

@Composable
private fun EnquiryCard(
    enquiry: PropertyEnquiry,
    onOpenChat: () -> Unit,
    onConfirm: () -> Unit,
    onClose: () -> Unit
) {
    val status = EnquiryStatus.fromRaw(enquiry.enquiryStatus)
    val terminal = status == EnquiryStatus.CANCELLED || status == EnquiryStatus.CLOSED
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(enquiry.propertyTitle, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = status.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Text(
                text = "From: ${enquiry.tenantName} · ${enquiry.lastMessagePreview}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenChat, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.Filled.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Reply")
                }
                if (!terminal) {
                    Button(onClick = onConfirm, modifier = Modifier.height(48.dp)) {
                        Text("Confirm")
                    }
                    OutlinedButton(onClick = onClose, modifier = Modifier.height(48.dp)) {
                        Text("Close")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddPropertySheet(
    onDismiss: () -> Unit,
    onPublish: (RentalProperty) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var locality by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("Chennai") }
    var description by remember { mutableStateOf("") }
    var rentText by remember { mutableStateOf("22000") }
    var advanceText by remember { mutableStateOf("100000") }
    var maintText by remember { mutableStateOf("1500") }
    var otherText by remember { mutableStateOf("0") }
    var areaText by remember { mutableStateOf("1100") }
    var bhk by remember { mutableStateOf(2L) }
    var propType by remember { mutableStateOf(PropertyType.APARTMENT) }
    var furnishing by remember { mutableStateOf(FurnishingType.SEMI_FURNISHED) }
    var imageKey by remember { mutableStateOf("apartment") }
    var selectedFacilities by remember { mutableStateOf(setOf("24x7 Water", "Covered Parking")) }
    var selectedLanguages by remember { mutableStateOf(setOf("en", "ta")) }
    var formError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Publish Rental House", style = MaterialTheme.typography.headlineMedium)

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Property title") },
                placeholder = { Text("e.g., Sunny Corner 2BHK Flat") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_prop_title_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = locality,
                    onValueChange = { locality = it },
                    label = { Text("Locality") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    label = { Text("City") },
                    singleLine = true,
                    modifier = Modifier.weight(0.8f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = rentText,
                    onValueChange = { rentText = it.filter(Char::isDigit) },
                    label = { Text("Rent ₹/mo") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = advanceText,
                    onValueChange = { advanceText = it.filter(Char::isDigit) },
                    label = { Text("Advance ₹") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = maintText,
                    onValueChange = { maintText = it.filter(Char::isDigit) },
                    label = { Text("Maint. ₹") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = otherText,
                    onValueChange = { otherText = it.filter(Char::isDigit) },
                    label = { Text("Other ₹") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = areaText,
                    onValueChange = { areaText = it.filter(Char::isDigit) },
                    label = { Text("Sq.ft") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Text("BHK", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1L, 2L, 3L, 4L).forEach { count ->
                    FilterChip(
                        selected = bhk == count,
                        onClick = { bhk = count },
                        label = { Text("$count BHK") }
                    )
                }
            }

            Text("Photo Theme", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("apartment" to "Flat", "villa" to "Villa", "studio" to "Studio", "duplex" to "Duplex").forEach { (key, label) ->
                    FilterChip(
                        selected = imageKey == key,
                        onClick = { imageKey = key },
                        label = { Text(label) }
                    )
                }
            }

            Text("Facilities", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ALL_FACILITIES.take(8).forEach { fac ->
                    val chosen = fac in selectedFacilities
                    FilterChip(
                        selected = chosen,
                        onClick = {
                            selectedFacilities = if (chosen) selectedFacilities - fac else selectedFacilities + fac
                        },
                        label = { Text(fac) }
                    )
                }
            }

            Text("Languages Spoken", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SupportedLanguage.entries.take(4).forEach { lang ->
                    val chosen = lang.code in selectedLanguages
                    FilterChip(
                        selected = chosen,
                        onClick = {
                            selectedLanguages = if (chosen && selectedLanguages.size > 1) selectedLanguages - lang.code
                            else selectedLanguages + lang.code
                        },
                        label = { Text(lang.displayName) }
                    )
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            if (formError != null) {
                Text(
                    text = formError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    val rent = rentText.toLongOrNull() ?: 0L
                    if (title.trim().length < 3 || locality.trim().length < 2 || rent < 1000L) {
                        formError = "Enter a valid title (3+ chars), locality, and rent (₹1,000+)."
                    } else {
                        formError = null
                        onPublish(
                            RentalProperty(
                                title = title.trim(),
                                description = description.trim(),
                                locality = locality.trim(),
                                city = city.trim().ifEmpty { "Chennai" },
                                bhk = bhk,
                                propertyType = propType.name,
                                monthlyRent = rent,
                                advanceAmount = advanceText.toLongOrNull() ?: 0L,
                                maintenanceMonthly = maintText.toLongOrNull() ?: 0L,
                                otherCharges = otherText.toLongOrNull() ?: 0L,
                                areaSqFt = areaText.toLongOrNull()?.coerceAtLeast(100L) ?: 800L,
                                furnishing = furnishing.name,
                                facilities = selectedFacilities.toList(),
                                imageKey = imageKey,
                                ownerLanguages = selectedLanguages.toList(),
                                virtualTourStops = listOf("Living Room", "Balcony", "Bedroom", "Kitchen")
                            )
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("publish_property_submit_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Publish Live to PALASE", fontWeight = FontWeight.Bold)
            }
        }
    }
}
