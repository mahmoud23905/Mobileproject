package com.example.neuroguard

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

object LocationSafeZoneHelper {

    data class LocationSnapshot(
        val lat: Double,
        val lng: Double,
        val safeZoneStatus: String,
        val distanceMeters: Int
    )

    private var anchorLat: Double? = null
    private var anchorLng: Double? = null
    private const val DEFAULT_LAT = 30.0444
    private const val DEFAULT_LNG = 31.2357
    private const val SAFE_RADIUS_METERS = 500f

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    fun captureSnapshot(context: Context): LocationSnapshot {
        var bestLocation: Location? = null
        if (hasLocationPermission(context)) {
            try {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                if (lm != null) {
                    val providers = lm.getProviders(true)
                    for (provider in providers) {
                        val loc = lm.getLastKnownLocation(provider) ?: continue
                        if (bestLocation == null || loc.accuracy < bestLocation.accuracy) {
                            bestLocation = loc
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        val lat = bestLocation?.latitude ?: DEFAULT_LAT
        val lng = bestLocation?.longitude ?: DEFAULT_LNG
        val tag = if (bestLocation != null) "GPS" else "BASELINE"

        if (anchorLat == null || anchorLng == null) {
            anchorLat = lat
            anchorLng = lng
        }

        val results = FloatArray(1)
        Location.distanceBetween(anchorLat ?: lat, anchorLng ?: lng, lat, lng, results)
        val dist = results[0].roundToInt()
        val zoneLabel = if (results[0] <= SAFE_RADIUS_METERS) {
            "INSIDE SAFE ZONE (" + tag + ")"
        } else {
            "OUTSIDE SAFE ZONE (" + dist + "m)"
        }

        return LocationSnapshot(
            lat = lat,
            lng = lng,
            safeZoneStatus = zoneLabel,
            distanceMeters = dist
        )
    }
}