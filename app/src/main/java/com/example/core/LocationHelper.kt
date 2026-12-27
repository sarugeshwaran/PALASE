package com.example.core

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.tasks.await

data class UserCoords(
    val latitude: Double,
    val longitude: Double,
    val label: String,
    val liveGps: Boolean
)

val DEFAULT_CITY_COORDS = UserCoords(
    latitude = 13.0850,
    longitude = 80.2101,
    label = "Anna Nagar, Chennai",
    liveGps = false
)

@SuppressLint("MissingPermission")
suspend fun fetchCurrentLocation(context: Context): UserCoords? {
    return try {
        val client = LocationServices.getFusedLocationProviderClient(context)
        val last = client.lastLocation.await()
        if (last != null) {
            return UserCoords(last.latitude, last.longitude, "Current GPS Location", true)
        }
        val cts = CancellationTokenSource()
        val current = client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token).await()
        current?.let {
            UserCoords(it.latitude, it.longitude, "Current GPS Location", true)
        }
    } catch (e: Exception) {
        Log.w("LocationHelper", "Unable to fetch GPS location: ${e.message}")
        null
    }
}

fun launchNavigationToProperty(context: Context, lat: Double, lng: Double, title: String) {
    val encodedTitle = Uri.encode(title)
    val geoUri = Uri.parse("geo:$lat,$lng?q=$lat,$lng($encodedTitle)")
    val geoIntent = Intent(Intent.ACTION_VIEW, geoUri)
    try {
        context.startActivity(geoIntent)
    } catch (_: Exception) {
        val webUri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$lat,$lng")
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
        } catch (e: Exception) {
            Log.e("LocationHelper", "No map app available for navigation", e)
        }
    }
}
