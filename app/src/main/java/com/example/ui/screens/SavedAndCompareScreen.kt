package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.SavedProperty
import com.example.model.UiState
import com.example.model.formatInr
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PropertyImage
import com.example.ui.theme.SuccessGreen
import com.example.viewmodel.PalaseViewModel

@Composable
fun SavedAndCompareScreen(
    viewModel: PalaseViewModel,
    onOpenPropertyById: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val savedState by viewModel.savedPropertiesState.collectAsStateWithLifecycle()
    val alertsState by viewModel.alertsState.collectAsStateWithLifecycle()
    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()

    val saved = (savedState as? UiState.Success)?.data.orEmpty()
    val alerts = (alertsState as? UiState.Success)?.data.orEmpty()
    val memoryEnabled = (profileState as? UiState.Success)?.data?.memoryConsent ?: true

    var showAlertDialog by remember { mutableStateOf(false) }
    var alertLocality by remember { mutableStateOf("Anna Nagar") }
    var alertBudget by remember { mutableStateOf("30000") }

    val lowestInitialCost = remember(saved) { saved.minOfOrNull { it.initialMoveInCost } }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Saved & Compare",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Compare monthly rent, advance, and known initial move-in cost.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Smart Rental Cost Comparison matrix
        if (saved.size >= 2) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cost_comparison_card"),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Side-by-Side Cost Comparison", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            saved.take(4).forEach { item ->
                                val isLowest = item.initialMoveInCost == lowestInitialCost
                                CompareColumn(item = item, lowest = isLowest)
                            }
                        }
                    }
                }
            }
        }

        // Saved homes list
        if (saved.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Outlined.BookmarkBorder,
                    title = "No saved homes yet",
                    subtitle = "Tap the bookmark icon on any house in Discover to save and compare costs side by side."
                )
            }
        } else {
            items(saved, key = { it.propertyId }) { item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenPropertyById(item.propertyId) },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PropertyImage(
                            imageKey = item.imageKey,
                            contentDescription = item.title,
                            modifier = Modifier
                                .size(74.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${item.bhk} BHK · ${item.locality}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Rent ${formatInr(item.monthlyRent)} · Initial ${formatInr(item.initialMoveInCost)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = {
                                viewModel.toggleSaveProperty(
                                    com.example.model.RentalProperty(id = item.propertyId),
                                    currentlySaved = true
                                )
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "Remove saved home",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Smart Availability Alerts
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Smart Availability Alerts", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(
                    onClick = { showAlertDialog = true },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("create_alert_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.AddAlert, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("New Alert")
                }
            }
        }

        if (alerts.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Set an alert to get notified when a house matching your budget and BHK is listed nearby.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(alerts, key = { it.id }) { alert ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(alert.locality, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Up to ${formatInr(alert.maxRent)} · ${if (alert.minBhk == 0L) "Any" else "${alert.minBhk}+"} BHK · ${alert.radiusKm} km",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { viewModel.deleteAlert(alert.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete alert")
                        }
                    }
                }
            }
        }

        // Rental Preference Memory card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Rental Preference Memory", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Remember budget (${formatInr(filters.maxRent)}), radius (${filters.radiusKm} km), and language across sessions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = memoryEnabled,
                        onCheckedChange = { viewModel.updateMemoryConsent(it) },
                        modifier = Modifier.testTag("preference_memory_switch")
                    )
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (showAlertDialog) {
        AlertDialog(
            onDismissRequest = { showAlertDialog = false },
            title = { Text("Create Availability Alert") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = alertLocality,
                        onValueChange = { alertLocality = it },
                        label = { Text("Preferred area / locality") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = alertBudget,
                        onValueChange = { alertBudget = it.filter(Char::isDigit) },
                        label = { Text("Max monthly rent (INR)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val budget = alertBudget.toLongOrNull()?.coerceIn(1000L, 500000L) ?: 30000L
                        viewModel.createAlert(
                            locality = alertLocality.ifBlank { "Nearby" },
                            maxRent = budget,
                            minBhk = filters.selectedBhk,
                            radiusKm = filters.radiusKm
                        )
                        showAlertDialog = false
                    }
                ) { Text("Save Alert") }
            },
            dismissButton = {
                TextButton(onClick = { showAlertDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CompareColumn(item: SavedProperty, lowest: Boolean) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (lowest) SuccessGreen.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, if (lowest) SuccessGreen else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.width(156.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (lowest) {
                Text(
                    text = "LOWEST MOVE-IN",
                    style = MaterialTheme.typography.labelSmall,
                    color = SuccessGreen,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${item.bhk} BHK · ${item.locality}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            HorizontalDivider()
            CompareLine("Rent", formatInr(item.monthlyRent))
            CompareLine("Maint.", formatInr(item.maintenanceMonthly))
            CompareLine("Advance", formatInr(item.advanceAmount))
            CompareLine("Other", formatInr(item.otherCharges))
            HorizontalDivider()
            CompareLine("Initial", formatInr(item.initialMoveInCost), bold = true)
        }
    }
}

@Composable
private fun CompareLine(label: String, value: String, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            color = if (bold) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}
