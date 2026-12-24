package com.dodo.driver.car

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.location.LocationManager
import com.dodo.driver.Point

fun mayKnowLocation(context: Context): Boolean =
    listOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)
        .any { context.checkSelfPermission(it) == PERMISSION_GRANTED }

/** Good enough for sorting parking lots, and does not use the battery. */
@SuppressLint("MissingPermission")
fun lastKnownPoint(context: Context): Point? {
    if (!mayKnowLocation(context)) return null
    val locations = context.getSystemService(LocationManager::class.java)
    return locations.getProviders(true)
        .mapNotNull { provider ->
            try {
                locations.getLastKnownLocation(provider)
            } catch (_: SecurityException) {
                // Some providers need the precise permission.
                null
            }
        }
        .maxByOrNull { it.time }
        ?.let { Point(it.latitude, it.longitude) }
}
