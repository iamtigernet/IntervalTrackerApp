package com.example.intervaltracker.util

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

object LocationFetcher {

    @SuppressLint("MissingPermission")
    suspend fun fetchFreshLocation(context: Context): Location? {
        val appContext = context.applicationContext
        val client = LocationServices.getFusedLocationProviderClient(appContext)
        val cts = CancellationTokenSource()

        // 1. Try FusedLocationProviderClient with fresh 15s window and 6s timeout
        val fusedLoc = try {
            val request = CurrentLocationRequest.Builder()
                .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                .setMaxUpdateAgeMillis(15_000L)
                .setDurationMillis(6_000L)
                .build()
            withTimeoutOrNull(7_000L) {
                client.getCurrentLocation(request, cts.token).await()
            }
        } catch (_: Exception) {
            null
        } finally {
            cts.cancel()
        }

        if (fusedLoc != null) return fusedLoc

        // 2. Fallback to native LocationManager listening to BOTH GPS and Network simultaneously
        val nativeLoc = withTimeoutOrNull(8_000L) {
            fetchFromLocationManager(appContext)
        }
        if (nativeLoc != null) return nativeLoc

        // 3. Last resort: return latest known location from Fused or LocationManager
        return try {
            client.lastLocation.await() ?: getBestLastKnown(appContext)
        } catch (_: Exception) {
            getBestLastKnown(appContext)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchFromLocationManager(context: Context): Location? =
        suspendCancellableCoroutine { cont ->
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val hasGps = runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
            val hasNet = runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)

            if (!hasGps && !hasNet) {
                cont.resume(null)
                return@suspendCancellableCoroutine
            }

            var bestNetworkLoc: Location? = null
            var resumed = false

            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (resumed) return
                    if (location.provider == LocationManager.GPS_PROVIDER || location.accuracy <= 35f) {
                        resumed = true
                        runCatching { lm.removeUpdates(this) }
                        if (cont.isActive) cont.resume(location)
                    } else {
                        bestNetworkLoc = location
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit
            }

            if (hasGps) {
                runCatching {
                    lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0L, 0f, listener, Looper.getMainLooper())
                }
            }
            if (hasNet) {
                runCatching {
                    lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 0L, 0f, listener, Looper.getMainLooper())
                }
            }

            // If GPS doesn't lock within 3.5s, return the network location if we got one
            val fallbackJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                delay(3_500L)
                if (!resumed && bestNetworkLoc != null) {
                    resumed = true
                    runCatching { lm.removeUpdates(listener) }
                    if (cont.isActive) cont.resume(bestNetworkLoc)
                }
            }

            cont.invokeOnCancellation {
                fallbackJob.cancel()
                runCatching { lm.removeUpdates(listener) }
            }
        }

    @SuppressLint("MissingPermission")
    private fun getBestLastKnown(context: Context): Location? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val gps = runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
        val net = runCatching { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
        return when {
            gps != null && net != null -> if (gps.time >= net.time) gps else net
            else -> gps ?: net
        }
    }
}
