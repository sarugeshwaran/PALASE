package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.VoiceAssistantController
import com.example.model.ALL_FACILITIES
import com.example.model.RentalProperty
import com.example.model.UiState
import com.example.model.formatInr
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PropertyListingCard
import com.example.viewmodel.PalaseViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DiscoverScreen(
    viewModel: PalaseViewModel,
    onOpenProperty: (RentalProperty) -> Unit,
    onOpenVoiceTab: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val userCoords by viewModel.userCoords.collectAsStateWithLifecycle()
    val locationLoading by viewModel.locationLoading.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val properties by viewModel.filteredProperties.collectAsStateWithLifecycle()
    val suggestedRadius by viewModel.suggestedExpandedRadiusKm.collectAsStateWithLifecycle()
    val savedState by viewModel.savedPropertiesState.collectAsStateWithLifecycle()
    val aiRecState by viewModel.aiRecommendation.collectAsStateWithLifecycle()
    val sourceLang by viewModel.sourceLang.collectAsStateWithLifecycle()

    val savedIds = remember(savedState) {
        (savedState as? UiState.Success)?.data?.map { it.propertyId }?.toSet().orEmpty()
    }

    var searchText by remember { mutableStateOf(filters.query) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var isVoiceListening by remember { mutableStateOf(false) }
    var voiceNotice by remember { mutableStateOf<String?>(null) }

    val voiceController = remember(context) { VoiceAssistantController(context) }
    DisposableEffect(voiceController) {
        onDispose { voiceController.release() }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) viewModel.refreshLocation(context)
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceNotice = null
            voiceController.startListening(
                language = sourceLang,
                onResult = { spoken ->
                    searchText = spoken
                    viewModel.runAiSearch(spoken)
                },
                onError = { err -> voiceNotice = err },
                onListeningChanged = { isVoiceListening = it }
            )
        } else {
            voiceNotice = "Microphone permission is needed for voice search."
        }
    }

    fun requestGpsOrRefresh() {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCoarse) {
            viewModel.refreshLocation(context)
        } else {
            locationLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("discover_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Editorial top header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PALASE",
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        onClick = { requestGpsOrRefresh() },
                        modifier = Modifier.testTag("location_pill_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (locationLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(
                                    imageVector = if (userCoords.liveGps) Icons.Filled.MyLocation else Icons.Filled.LocationOn,
                                    contentDescription = "Refresh GPS location",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = userCoords.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showFilterSheet = true },
                        modifier = Modifier.testTag("open_filters_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = "Filter houses",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Sign out",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // AI Search & Voice bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = searchText,
                    onValueChange = {
                        searchText = it
                        viewModel.updateFilters { f -> f.copy(query = it) }
                    },
                    placeholder = {
                        Text(
                            text = if (isVoiceListening) "Listening in ${sourceLang.displayName}…" else "Ask AI: \"2BHK with parking under ₹25k\"",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val hasMic = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasMic) {
                                        voiceController.startListening(
                                            language = sourceLang,
                                            onResult = { spoken ->
                                                searchText = spoken
                                                viewModel.runAiSearch(spoken)
                                            },
                                            onError = { err -> voiceNotice = err },
                                            onListeningChanged = { isVoiceListening = it }
                                        )
                                    } else {
                                        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                modifier = Modifier.testTag("voice_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Mic,
                                    contentDescription = "Voice search",
                                    tint = if (isVoiceListening) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                                )
                            }
                            if (searchText.isNotBlank()) {
                                IconButton(
                                    onClick = { viewModel.runAiSearch(searchText) },
                                    modifier = Modifier.testTag("ai_search_submit_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = "Get AI Recommendations",
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        if (searchText.isNotBlank()) viewModel.runAiSearch(searchText)
                    }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("discover_search_input")
                )
                if (voiceNotice != null) {
                    Text(
                        text = voiceNotice.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }

        // Radius & quick BHK chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(1L, 3L, 5L, 10L).forEach { km ->
                    FilterChip(
                        selected = filters.radiusKm == km,
                        onClick = { viewModel.selectRadius(km) },
                        label = { Text("${km} km") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("radius_chip_${km}km")
                    )
                }
                listOf(0L to "Any BHK", 1L to "1 BHK", 2L to "2 BHK", 3L to "3 BHK").forEach { (bhk, label) ->
                    FilterChip(
                        selected = filters.selectedBhk == bhk,
                        onClick = { viewModel.updateFilters { f -> f.copy(selectedBhk = bhk) } },
                        label = { Text(label) }
                    )
                }
            }
        }

        // AI Recommendation Card
        item {
            AnimatedVisibility(visible = aiRecState != null) {
                when (val state = aiRecState) {
                    is UiState.Loading -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text(
                                    text = "Gemini is matching nearby homes to your request…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    is UiState.Success -> {
                        val rec = state.data
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_recommendation_card"),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "AI Recommended",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    IconButton(onClick = { viewModel.clearAiRecommendation(); searchText = "" }) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Clear AI filter",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = rec.summary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                if (rec.alternativeNeighborhoodTip.isNotBlank()) {
                                    Text(
                                        text = "Tip: ${rec.alternativeNeighborhoodTip}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                    }

                    is UiState.Error -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { viewModel.clearAiRecommendation() }) {
                                    Text("Dismiss")
                                }
                            }
                        }
                    }

                    null -> {}
                }
            }
        }

        // Results summary & quick Voice AI pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${properties.size} homes within ${filters.radiusKm} km",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    onClick = onOpenVoiceTab,
                    modifier = Modifier.testTag("open_voice_shortcut")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Voice AI")
                }
            }
        }

        // Smart Search Radius expansion banner
        if (properties.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Outlined.HomeWork,
                    title = "No matches within ${filters.radiusKm} km",
                    subtitle = if (suggestedRadius != null) {
                        "We found rental homes matching your budget if you expand your radius to $suggestedRadius km."
                    } else {
                        "Try adjusting your budget, BHK, or required facilities to see available houses."
                    },
                    action = {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (suggestedRadius != null) {
                                Button(
                                    onClick = { viewModel.selectRadius(suggestedRadius!!) },
                                    modifier = Modifier.testTag("expand_radius_button")
                                ) {
                                    Text("Expand to ${suggestedRadius} km")
                                }
                            }
                            OutlinedButton(onClick = {
                                searchText = ""
                                viewModel.updateFilters {
                                    it.copy(query = "", radiusKm = 10L, maxRent = 60000L, selectedBhk = 0L, requiredFacilities = emptySet())
                                }
                            }) {
                                Text("Reset Filters")
                            }
                        }
                    }
                )
            }
        } else {
            items(properties, key = { it.property.id }) { item ->
                PropertyListingCard(
                    property = item.property,
                    distanceKm = item.distanceKm,
                    saved = item.property.id in savedIds,
                    onCardClick = { onOpenProperty(item.property) },
                    onToggleSave = {
                        viewModel.toggleSaveProperty(item.property, item.property.id in savedIds)
                    }
                )
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (showFilterSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Filter Rentals",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Column {
                    Text(
                        text = "Max Monthly Rent: ${formatInr(filters.maxRent)}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = filters.maxRent.toFloat(),
                        onValueChange = { v ->
                            val snapped = (v / 1000f).toLong() * 1000L
                            viewModel.updateFilters { it.copy(maxRent = snapped.coerceIn(5000L, 100000L)) }
                        },
                        valueRange = 5000f..100000f
                    )
                }

                Column {
                    Text(
                        text = "Max Advance Deposit: ${formatInr(filters.maxAdvance)}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = filters.maxAdvance.toFloat(),
                        onValueChange = { v ->
                            val snapped = (v / 10000f).toLong() * 10000L
                            viewModel.updateFilters { it.copy(maxAdvance = snapped.coerceIn(20000L, 500000L)) }
                        },
                        valueRange = 20000f..500000f
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "Facilities", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ALL_FACILITIES.forEach { facility ->
                            val selected = facility in filters.requiredFacilities
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    viewModel.updateFilters { f ->
                                        val next = if (selected) f.requiredFacilities - facility else f.requiredFacilities + facility
                                        f.copy(requiredFacilities = next)
                                    }
                                },
                                label = { Text(facility) }
                            )
                        }
                    }
                }

                Button(
                    onClick = { showFilterSheet = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Show ${properties.size} Homes")
                }
            }
        }
    }
}
