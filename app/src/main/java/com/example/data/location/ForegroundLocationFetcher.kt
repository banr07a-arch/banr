package com.example.data.location

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.abs

sealed interface ForegroundLocationResult {
    data class Fix(val latitude: Double, val longitude: Double) : ForegroundLocationResult
    data class ResolutionRequired(val resolution: PendingIntent) : ForegroundLocationResult
    data object ProvidersDisabled : ForegroundLocationResult
    data object Uncertain : ForegroundLocationResult
}

object ForegroundLocationFetcher {

    private const val RECENT_FIX_MAX_AGE_MS = 300_000L
    private const val HIGH_ACCURACY_THRESHOLD_METERS = 150f
    private const val GPS_ACCEPTABLE_THRESHOLD_METERS = 250f
    private const val COARSE_GRACE_WINDOW_MS = 2_000L
    private const val TOTAL_FETCH_TIMEOUT_MS = 9_000L

    fun isUsableFix(location: Location?): Boolean {
        if (location == null) return false
        val lat = location.latitude
        val lon = location.longitude
        if (lat.isNaN() || lon.isNaN()) return false
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return false
        if (abs(lat) < 0.0001 && abs(lon) < 0.0001) return false
        return true
    }

    internal fun isRecentFix(
        location: Location?,
        nowWallMs: Long = System.currentTimeMillis(),
        nowElapsedNanos: Long = SystemClock.elapsedRealtimeNanos()
    ): Boolean {
        if (!isUsableFix(location) || location == null) return false
        val elapsedNanos = location.elapsedRealtimeNanos
        if (elapsedNanos > 0L && nowElapsedNanos >= elapsedNanos) {
            val ageMs = (nowElapsedNanos - elapsedNanos) / 1_000_000L
            if (ageMs <= RECENT_FIX_MAX_AGE_MS) return true
        }
        val wallTime = location.time
        if (wallTime > 0L && abs(nowWallMs - wallTime) <= RECENT_FIX_MAX_AGE_MS) {
            return true
        }
        return false
    }

    internal fun isHighAccuracyFix(location: Location): Boolean {
        if (!location.hasAccuracy()) return true
        val acc = location.accuracy
        if (acc <= 0f) return true
        val threshold = if (location.provider == LocationManager.GPS_PROVIDER) {
            GPS_ACCEPTABLE_THRESHOLD_METERS
        } else {
            HIGH_ACCURACY_THRESHOLD_METERS
        }
        return acc <= threshold
    }

    internal fun pickBetterFix(currentBest: Location?, candidate: Location?): Location? {
        if (!isUsableFix(candidate) || candidate == null) return currentBest
        if (!isUsableFix(currentBest) || currentBest == null) return candidate

        val curHigh = isHighAccuracyFix(currentBest)
        val candHigh = isHighAccuracyFix(candidate)
        if (candHigh && !curHigh) return candidate
        if (curHigh && !candHigh) return currentBest

        val curAcc = if (currentBest.hasAccuracy() && currentBest.accuracy > 0f) currentBest.accuracy else Float.MAX_VALUE
        val candAcc = if (candidate.hasAccuracy() && candidate.accuracy > 0f) candidate.accuracy else Float.MAX_VALUE
        val timeDiffMs = candidate.time - currentBest.time

        // Strongly prefer a meaningfully fresher fix (> 15s newer) unless it is wildly coarser (> 4x)
        if (timeDiffMs > 15_000L && candAcc <= curAcc * 4f) return candidate
        if (timeDiffMs < -15_000L && curAcc <= candAcc * 4f) return currentBest

        return if (candAcc < curAcc) candidate else currentBest
    }

    private sealed interface SettingsCheckOutcome {
        data object Satisfied : SettingsCheckOutcome
        data class Resolvable(val resolution: PendingIntent) : SettingsCheckOutcome
        data object Unavailable : SettingsCheckOutcome
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchFreshForegroundFix(
        context: Context,
        hasFinePermission: Boolean,
        hasCoarsePermission: Boolean
    ): ForegroundLocationResult = coroutineScope {
        if (!hasFinePermission && !hasCoarsePermission) {
            return@coroutineScope ForegroundLocationResult.Uncertain
        }

        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return@coroutineScope ForegroundLocationResult.ProvidersDisabled
        val gpsEnabled = hasFinePermission && manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        val networkEnabled = manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        val fusedProviderEnabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            manager.isProviderEnabled(LocationManager.FUSED_PROVIDER)
        val systemLocationOn = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && manager.isLocationEnabled

        val fusedPriority = if (hasFinePermission) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        // If platform providers appear off, check Google Location Settings before giving up
        if (!gpsEnabled && !networkEnabled && !fusedProviderEnabled) {
            return@coroutineScope when (val settings = checkGoogleLocationSettings(context, fusedPriority)) {
                is SettingsCheckOutcome.Resolvable -> ForegroundLocationResult.ResolutionRequired(settings.resolution)
                SettingsCheckOutcome.Satisfied -> {
                    if (systemLocationOn) {
                        // Coarse-only devices with Play Services satisfied can still query FusedLocation
                        val fusedFix = tryFusedCurrentLocation(context, fusedPriority, timeoutMs = 6_000L)
                            ?: tryFusedLastLocation(context, timeoutMs = 1_500L)?.takeIf { isRecentFix(it) }
                        if (isUsableFix(fusedFix) && fusedFix != null) {
                            ForegroundLocationResult.Fix(fusedFix.latitude, fusedFix.longitude)
                        } else {
                            ForegroundLocationResult.Uncertain
                        }
                    } else {
                        ForegroundLocationResult.ProvidersDisabled
                    }
                }
                SettingsCheckOutcome.Unavailable -> ForegroundLocationResult.ProvidersDisabled
            }
        }

        val bestFix = CompletableDeferred<Location?>()
        val candidateLock = Any()
        var bestCoarseCandidate: Location? = null

        fun submitCandidate(loc: Location?) {
            if (!isUsableFix(loc) || loc == null || bestFix.isCompleted) return
            if (isHighAccuracyFix(loc) || !hasFinePermission) {
                bestFix.complete(loc)
            } else {
                synchronized(candidateLock) {
                    bestCoarseCandidate = pickBetterFix(bestCoarseCandidate, loc)
                }
            }
        }

        // Race Google FusedLocation (getCurrentLocation + up to 3 streamed updates) & LocationManager
        val workers = launch {
            val fusedOneShot = async {
                tryFusedCurrentLocation(context, fusedPriority, timeoutMs = 8_000L)
            }
            val fusedStream = launch {
                collectFusedUpdates(context, fusedPriority, timeoutMs = TOTAL_FETCH_TIMEOUT_MS) { loc ->
                    submitCandidate(loc)
                }
            }
            val platformFused = async {
                if (fusedProviderEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    tryPlatformCurrentLocation(context, manager, LocationManager.FUSED_PROVIDER, timeoutMs = TOTAL_FETCH_TIMEOUT_MS)
                } else null
            }
            val platformGps = async {
                if (gpsEnabled) {
                    tryPlatformCurrentLocation(context, manager, LocationManager.GPS_PROVIDER, timeoutMs = TOTAL_FETCH_TIMEOUT_MS)
                } else null
            }
            val platformNet = async {
                if (networkEnabled) {
                    tryPlatformCurrentLocation(context, manager, LocationManager.NETWORK_PROVIDER, timeoutMs = 7_000L)
                } else null
            }

            launch { submitCandidate(fusedOneShot.await()) }
            launch { submitCandidate(platformFused.await()) }
            launch { submitCandidate(platformGps.await()) }
            launch { submitCandidate(platformNet.await()) }
            fusedStream.join()
        }

        val workersCompleted = AtomicBoolean(false)
        workers.invokeOnCompletion { workersCompleted.set(true) }

        // Wait up to 9s for a high-accuracy fix; if only coarse fixes arrived, wait 2s for GPS/Wi-Fi upgrade
        val settled = withTimeoutOrNull(TOTAL_FETCH_TIMEOUT_MS) {
            var waitedMs = 0L
            while (!bestFix.isCompleted && waitedMs < TOTAL_FETCH_TIMEOUT_MS) {
                val coarseSnapshot = synchronized(candidateLock) { bestCoarseCandidate }
                if (coarseSnapshot != null && (waitedMs >= COARSE_GRACE_WINDOW_MS || workersCompleted.get())) {
                    bestFix.complete(coarseSnapshot)
                    break
                }
                if (workersCompleted.get() && coarseSnapshot == null) {
                    break
                }
                delay(150L)
                waitedMs += 150L
            }
            if (bestFix.isCompleted) bestFix.await() else synchronized(candidateLock) { bestCoarseCandidate }
        } ?: synchronized(candidateLock) { bestCoarseCandidate }

        workers.cancel()
        if (isUsableFix(settled) && settled != null) {
            return@coroutineScope ForegroundLocationResult.Fix(settled.latitude, settled.longitude)
        }

        // Fallback: pick the freshest & sharpest recent fix (<= 5 min old) across Fused + Platform providers
        val recentCandidates = mutableListOf<Location>()
        tryFusedLastLocation(context, timeoutMs = 1_500L)
            ?.takeIf { isRecentFix(it) }
            ?.let { recentCandidates += it }

        listOfNotNull(
            if (gpsEnabled) LocationManager.GPS_PROVIDER else null,
            if (fusedProviderEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocationManager.FUSED_PROVIDER else null,
            if (networkEnabled) LocationManager.NETWORK_PROVIDER else null
        ).forEach { provider ->
            try {
                manager.getLastKnownLocation(provider)
                    ?.takeIf { isRecentFix(it) }
                    ?.let { recentCandidates += it }
            } catch (_: Throwable) {
            }
        }

        var bestRecent: Location? = null
        for (candidate in recentCandidates) {
            bestRecent = pickBetterFix(bestRecent, candidate)
        }
        if (bestRecent != null) {
            return@coroutineScope ForegroundLocationResult.Fix(bestRecent.latitude, bestRecent.longitude)
        }

        // If location providers or Google Location Accuracy need enabling, prompt system dialog
        val settings = checkGoogleLocationSettings(context, fusedPriority)
        if (settings is SettingsCheckOutcome.Resolvable) {
            return@coroutineScope ForegroundLocationResult.ResolutionRequired(settings.resolution)
        }

        return@coroutineScope ForegroundLocationResult.Uncertain
    }

    private suspend fun checkGoogleLocationSettings(
        context: Context,
        priority: Int
    ): SettingsCheckOutcome = withTimeoutOrNull(2_000L) {
        suspendCancellableCoroutine { cont ->
            try {
                val request = LocationRequest.Builder(priority, 1_000L).build()
                val settingsReq = LocationSettingsRequest.Builder()
                    .addLocationRequest(request)
                    .setAlwaysShow(true)
                    .build()
                LocationServices.getSettingsClient(context)
                    .checkLocationSettings(settingsReq)
                    .addOnSuccessListener {
                        if (cont.isActive) cont.resume(SettingsCheckOutcome.Satisfied)
                    }
                    .addOnFailureListener { ex ->
                        val pending = (ex as? ResolvableApiException)?.resolution
                        if (cont.isActive) {
                            cont.resume(
                                if (pending != null) SettingsCheckOutcome.Resolvable(pending)
                                else SettingsCheckOutcome.Unavailable
                            )
                        }
                    }
                    .addOnCanceledListener {
                        if (cont.isActive) cont.resume(SettingsCheckOutcome.Unavailable)
                    }
            } catch (_: Throwable) {
                if (cont.isActive) cont.resume(SettingsCheckOutcome.Unavailable)
            }
        }
    } ?: SettingsCheckOutcome.Unavailable

    @SuppressLint("MissingPermission")
    private suspend fun tryFusedCurrentLocation(
        context: Context,
        priority: Int,
        timeoutMs: Long
    ): Location? = withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { cont ->
            try {
                val fused = LocationServices.getFusedLocationProviderClient(context)
                val cts = CancellationTokenSource()
                cont.invokeOnCancellation { cts.cancel() }
                val req = CurrentLocationRequest.Builder()
                    .setPriority(priority)
                    .setMaxUpdateAgeMillis(60_000L)
                    .setDurationMillis(timeoutMs)
                    .build()
                fused.getCurrentLocation(req, cts.token)
                    .addOnSuccessListener { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
                    .addOnCanceledListener {
                        if (cont.isActive) cont.resume(null)
                    }
            } catch (_: Throwable) {
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun collectFusedUpdates(
        context: Context,
        priority: Int,
        timeoutMs: Long,
        onLocation: (Location) -> Unit
    ) {
        withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                try {
                    val fused = LocationServices.getFusedLocationProviderClient(context)
                    val req = LocationRequest.Builder(priority, 400L)
                        .setMinUpdateIntervalMillis(200L)
                        .setWaitForAccurateLocation(false)
                        .setMaxUpdates(3)
                        .setDurationMillis(timeoutMs)
                        .build()
                    var deliveredCount = 0
                    val callback = object : LocationCallback() {
                        override fun onLocationResult(result: LocationResult) {
                            result.locations.forEach { loc -> onLocation(loc) }
                            result.lastLocation?.let(onLocation)
                            deliveredCount++
                            if (deliveredCount >= 3) {
                                try {
                                    fused.removeLocationUpdates(this)
                                } catch (_: Throwable) {
                                }
                                if (cont.isActive) cont.resume(Unit)
                            }
                        }
                    }
                    cont.invokeOnCancellation {
                        try {
                            fused.removeLocationUpdates(callback)
                        } catch (_: Throwable) {
                        }
                    }
                    fused.requestLocationUpdates(req, callback, Looper.getMainLooper())
                        .addOnFailureListener {
                            if (cont.isActive) cont.resume(Unit)
                        }
                } catch (_: Throwable) {
                    if (cont.isActive) cont.resume(Unit)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun tryFusedLastLocation(
        context: Context,
        timeoutMs: Long
    ): Location? = withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { cont ->
            try {
                LocationServices.getFusedLocationProviderClient(context)
                    .lastLocation
                    .addOnSuccessListener { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
                    .addOnCanceledListener {
                        if (cont.isActive) cont.resume(null)
                    }
            } catch (_: Throwable) {
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private suspend fun tryPlatformCurrentLocation(
        context: Context,
        manager: LocationManager,
        provider: String,
        timeoutMs: Long
    ): Location? = withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { cont ->
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    manager.getCurrentLocation(
                        provider,
                        signal,
                        ContextCompat.getMainExecutor(context)
                    ) { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                } else {
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            if (cont.isActive) cont.resume(location)
                            try {
                                manager.removeUpdates(this)
                            } catch (_: Throwable) {
                            }
                        }

                        @Deprecated("Deprecated in Android API 29")
                        override fun onStatusChanged(p: String?, status: Int, extras: Bundle?) {}
                        override fun onProviderEnabled(p: String) {}
                        override fun onProviderDisabled(p: String) {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                    cont.invokeOnCancellation {
                        try {
                            manager.removeUpdates(listener)
                        } catch (_: Throwable) {
                        }
                    }
                    manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                }
            } catch (_: Throwable) {
                if (cont.isActive) cont.resume(null)
            }
        }
    }
}
