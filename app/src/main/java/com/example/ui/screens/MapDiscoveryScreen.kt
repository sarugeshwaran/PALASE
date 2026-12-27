package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Vrpano
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.launchNavigationToProperty
import com.example.model.RentalProperty
import com.example.model.formatInr
import com.example.ui.components.PropertyImage
import com.example.viewmodel.PalaseViewModel
import com.example.viewmodel.PropertyWithDistance
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun MapDiscoveryScreen(
    viewModel: PalaseViewModel,
    onOpenProperty: (RentalProperty) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val userCoords by viewModel.userCoords.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val allProperties by viewModel.allCatalogProperties.collectAsStateWithLifecycle()
    val nearby = remember(allProperties, filters.radiusKm) {
        allProperties.filter { it.distanceKm <= filters.radiusKm + 0.05 }
    }

    var focusedItem by remember(nearby) { mutableStateOf<PropertyWithDistance?>(nearby.firstOrNull()) }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) viewModel.refreshLocation(context)
    }

    val ringColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val bgTint = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)

    Column(modifier = modifier.fillMaxSize()) {
        // Header + Radius switcher
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Nearby Map",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${nearby.size} homes within ${filters.radiusKm} km of ${userCoords.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1L, 3L, 5L, 10L).forEach { km ->
                    FilterChip(
                        selected = filters.radiusKm == km,
                        onClick = { viewModel.selectRadius(km) },
                        label = { Text("$km km") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("map_radius_${km}km")
                    )
                }
            }
        }

        // Interactive Radar Map Canvas with projected GPS pins
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(bgTint)
        ) {
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }
            val centerX = widthPx / 2f
            val centerY = heightPx * 0.44f
            val maxRadiusPx = minOf(widthPx, heightPx) * 0.40f

            Canvas(modifier = Modifier.fillMaxSize()) {
                // Subtle architectural street grid
                val step = size.width / 8f
                var x = step
                while (x < size.width) {
                    drawLine(gridColor.copy(alpha = 0.45f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    x += step
                }
                var y = step
                while (y < size.height) {
                    drawLine(gridColor.copy(alpha = 0.45f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    y += step
                }

                // Distance rings (33%, 66%, 100%)
                val center = Offset(centerX, centerY)
                drawCircle(
                    color = ringColor.copy(alpha = 0.08f),
                    radius = maxRadiusPx,
                    center = center
                )
                drawCircle(
                    color = ringColor.copy(alpha = 0.38f),
                    radius = maxRadiusPx,
                    center = center,
                    style = Stroke(width = 2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
                )
                drawCircle(
                    color = ringColor.copy(alpha = 0.25f),
                    radius = maxRadiusPx * 0.66f,
                    center = center,
                    style = Stroke(width = 2f)
                )
                drawCircle(
                    color = ringColor.copy(alpha = 0.25f),
                    radius = maxRadiusPx * 0.33f,
                    center = center,
                    style = Stroke(width = 2f)
                )

                // User live GPS beacon
                drawCircle(color = ringColor.copy(alpha = 0.20f), radius = 34f, center = center)
                drawCircle(color = Color.White, radius = 16f, center = center)
                drawCircle(color = ringColor, radius = 11f, center = center)
            }

            // Radius legend pill
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp),
                shape = RoundedCornerShape(50.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
            ) {
                Text(
                    text = "Outer ring: ${filters.radiusKm} km",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }

            // Project each property using real lat/lng offset relative to user GPS
            nearby.forEachIndexed { index, item ->
                val dLat = item.property.latitude - userCoords.latitude
                val dLng = item.property.longitude - userCoords.longitude
                val bearing = kotlin.math.atan2(dLng, dLat)
                val normDist = (item.distanceKm / filters.radiusKm.toDouble()).coerceIn(0.18, 0.95)
                val px = centerX + (sin(bearing) * maxRadiusPx * normDist).toFloat()
                val py = centerY - (cos(bearing) * maxRadiusPx * normDist).toFloat()
                val isSelected = focusedItem?.property?.id == item.property.id

                Surface(
                    shape = RoundedCornerShape(50.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                    shadowElevation = if (isSelected) 8.dp else 3.dp,
                    border = BorderStroke(2.dp, Color.White),
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (px - with(density) { 42.dp.toPx() }).roundToInt(),
                                y = (py - with(density) { 24.dp.toPx() }).roundToInt()
                            )
                        }
                        .testTag("map_pin_$index")
                        .clickable { focusedItem = item }
                ) {
                    Text(
                        text = "${formatInr(item.property.monthlyRent / 1000)}k",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Recenter GPS FAB
            FloatingActionButton(
                onClick = {
                    val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    if (hasFine) {
                        viewModel.refreshLocation(context)
                    } else {
                        locationLauncher.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                        )
                    }
                },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .testTag("map_recenter_gps_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.MyLocation,
                    contentDescription = "Center on my GPS location"
                )
            }

            // Selected property preview card docked at bottom of map
            androidx.compose.animation.AnimatedVisibility(
                visible = focusedItem != null,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp)
            ) {
                focusedItem?.let { item ->
                    val prop = item.property
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PropertyImage(
                                    imageKey = prop.imageKey,
                                    contentDescription = prop.title,
                                    modifier = Modifier
                                        .size(76.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = prop.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${prop.bhk} BHK · ${prop.locality} · ${String.format(Locale.US, "%.1f km", item.distanceKm)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${formatInr(prop.monthlyRent)}/mo · Adv ${formatInr(prop.advanceAmount)}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        launchNavigationToProperty(context, prop.latitude, prop.longitude, prop.title)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("map_directions_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Directions")
                                }
                                Button(
                                    onClick = { onOpenProperty(prop) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("map_view_details_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Filled.Vrpano, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Tour & Info")
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}
