package com.example.data.rail

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Build
import com.example.domain.model.Station
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class ProximityVerificationStatus(val label: String) {
    VERIFIED_AT_PERIMETER("GPS Perimeter Verified"),
    OUTSIDE_PERIMETER("Outside Station Perimeter"),
    REJECTED_STALE("Stale Fix Rejected"),
    REJECTED_INACCURATE("Low Accuracy Rejected"),
    REJECTED_MOCK("Mock GPS Rejected"),
    MANUAL_UNVERIFIED("Manual Station Check-In")
}

data class ProximityCheckResult(
    val stationCode: String,
    val distanceMeters: Double,
    val isWithinStationPerimeter: Boolean,
    val accuracyMeters: Float = 0f,
    val ageMillis: Long = 0L,
    val isMockDetected: Boolean = false,
    val verificationStatus: ProximityVerificationStatus = if (isWithinStationPerimeter) {
        ProximityVerificationStatus.VERIFIED_AT_PERIMETER
    } else {
        ProximityVerificationStatus.OUTSIDE_PERIMETER
    }
)

/**
 * Optional one-shot proximity check-in signal.
 * Hardens against stale cached fixes, coarse/low-accuracy locations (> 250m), and mock providers.
 * Never performs continuous background location tracking and never persists or transmits raw coordinates.
 */
class LocationProximityHelper(context: Context) {
    private val fusedClient = LocationServices.getFusedLocationProviderClient(context.applicationContext)

    @SuppressLint("MissingPermission")
    suspend fun checkSingleShotProximity(
        station: Station,
        clockMillis: () -> Long = { System.currentTimeMillis() }
    ): Result<ProximityCheckResult> {
        return try {
            val tokenSource = CancellationTokenSource()
            val freshLocation = withTimeoutOrNull(LOCATION_TIMEOUT_MS) {
                fusedClient
                    .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, tokenSource.token)
                    .await()
            } ?: run {
                tokenSource.cancel()
                fusedClient.lastLocation.await()
            } ?: return Result.failure(IllegalStateException("Current GPS fix unavailable. Choose your station manually."))

            evaluateLocationSample(
                station = station,
                latitude = freshLocation.latitude,
                longitude = freshLocation.longitude,
                hasAccuracy = freshLocation.hasAccuracy(),
                accuracyMeters = freshLocation.accuracy,
                fixTimeMillis = freshLocation.time,
                isMock = detectMockLocation(freshLocation),
                nowMillis = clockMillis()
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @Suppress("DEPRECATION")
    private fun detectMockLocation(location: Location): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            location.isMock
        } else {
            location.isFromMockProvider
        }
    }

    companion object {
        const val STATION_PERIMETER_METERS = 1500.0
        const val MAX_ACCURACY_METERS = 250f
        const val MAX_LOCATION_AGE_MS = 120_000L
        private const val LOCATION_TIMEOUT_MS = 8_000L

        fun evaluateLocationSample(
            station: Station,
            latitude: Double,
            longitude: Double,
            hasAccuracy: Boolean,
            accuracyMeters: Float,
            fixTimeMillis: Long,
            isMock: Boolean,
            nowMillis: Long = System.currentTimeMillis()
        ): Result<ProximityCheckResult> {
            if (isMock) {
                return Result.failure(
                    SecurityException("Simulated or mock GPS location detected and rejected.")
                )
            }
            val ageMillis = (nowMillis - fixTimeMillis).coerceAtLeast(0L)
            if (fixTimeMillis <= 0L || ageMillis > MAX_LOCATION_AGE_MS) {
                return Result.failure(
                    IllegalStateException("GPS location is too old (${ageMillis / 1000}s). Retry outdoors or select station manually.")
                )
            }
            if (!hasAccuracy || accuracyMeters <= 0f || accuracyMeters > MAX_ACCURACY_METERS) {
                return Result.failure(
                    IllegalStateException("GPS accuracy is too coarse (${accuracyMeters.toInt()}m). Move near open sky or select station manually.")
                )
            }
            val distanceMeters = haversineMeters(
                latitude,
                longitude,
                station.latitude,
                station.longitude
            )
            val within = distanceMeters <= STATION_PERIMETER_METERS
            return Result.success(
                ProximityCheckResult(
                    stationCode = station.code,
                    distanceMeters = distanceMeters,
                    isWithinStationPerimeter = within,
                    accuracyMeters = accuracyMeters,
                    ageMillis = ageMillis,
                    isMockDetected = false,
                    verificationStatus = if (within) {
                        ProximityVerificationStatus.VERIFIED_AT_PERIMETER
                    } else {
                        ProximityVerificationStatus.OUTSIDE_PERIMETER
                    }
                )
            )
        }

        fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6371000.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
            val c = 2 * atan2(sqrt(a), sqrt(1 - a))
            return r * c
        }
    }
}
