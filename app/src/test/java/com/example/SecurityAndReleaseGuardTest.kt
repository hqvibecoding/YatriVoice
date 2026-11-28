package com.example

import com.example.data.rail.AuthorizedBackendRailwayDataProvider
import com.example.data.rail.IndianRailCatalog
import com.example.data.rail.LocationProximityHelper
import com.example.data.rail.ProximityVerificationStatus
import com.example.data.remote.BackendNetworkClient
import com.example.domain.model.DataClassification
import com.example.domain.model.LiveDataState
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicLong

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAndReleaseGuardTest {

    @Test
    fun `backend client safely returns null when base URL is empty or invalid`() {
        assertNull(BackendNetworkClient.createBackendApi(""))
        assertNull(BackendNetworkClient.createBackendApi("   "))
        assertNull(BackendNetworkClient.createBackendApi("ftp://invalid.example.com"))
    }

    @Test
    fun `android source contains no hardcoded railway vendor API keys or BuildConfig leakage`() {
        val candidateRoots = listOf(
            File("app/src/main/java"),
            File("src/main/java")
        )
        val mainSourceRoot = candidateRoots.firstOrNull { it.exists() }
        assertTrue("Expected Android main source tree to exist", mainSourceRoot != null)
        val ktFiles = mainSourceRoot!!.walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue(ktFiles.isNotEmpty())

        val forbiddenTokens = listOf(
            "RAIL_VENDOR_API_KEY",
            "IRCTC_API_KEY",
            "CRIS_CLIENT_SECRET",
            "RAPIDAPI_KEY",
            "x-rapidapi-key"
        )
        ktFiles.forEach { file ->
            val content = file.readText()
            forbiddenTokens.forEach { token ->
                assertFalse(
                    "Found forbidden server-only key reference '$token' in ${file.path}",
                    content.contains(token, ignoreCase = true)
                )
            }
        }
    }

    @Test
    fun `authorized provider enforces single-flight lock, TTL caching, and circuit breaker stale downgrade`() = runBlocking {
        val fakeClock = AtomicLong(1_763_100_000_000L)
        val fakeApi = FakeRailwayBackendApi(
            runningStatusResponder = { runId ->
                delay(25L)
                com.example.data.remote.PgTrainRunningStatusDto(
                    trainRunId = runId,
                    trainId = "12951",
                    serviceDate = "2026-11-17",
                    currentStationCode = "BRC",
                    delayMinutes = 3,
                    summary = "Passed Vadodara 3m late",
                    source = "Authorized NTES Proxy",
                    observedAt = "2026-11-17T10:00:00Z",
                    lastUpdatedAt = "2026-11-17T10:01:00Z",
                    expiresAt = "2026-11-17T10:01:30Z", // ~90s TTL normalized against synthetic clock via relative check
                    status = "LIVE",
                    dataClassification = "LIVE_ACTUAL"
                )
            }
        )
        // Use ISO expiry in the future so cache stays warm initially, then advance clock past TTL
        val provider = AuthorizedBackendRailwayDataProvider(
            backendApi = fakeApi,
            clockMillis = { fakeClock.get() }
        )
        val rajdhani = IndianRailCatalog.findTrain("12951")!!
        val run = IndianRailCatalog.buildTrainRun(rajdhani, "2026-11-17")

        // Concurrent requests must coalesce via single-flight Mutex (and cached hits return same value)
        val batch = (1..8).map {
            async { provider.getTrainRunningStatus(run) }
        }.awaitAll()
        assertEquals(LiveDataState.LIVE, batch.first().state)
        assertEquals(1, fakeApi.runningStatusCalls.get())

        // Subsequent failure when cache expires downgrades gracefully to STALE instead of throwing or faking LIVE
        fakeApi.runningStatusResponder = { throw java.io.IOException("502 Bad Gateway") }
        fakeClock.addAndGet(500_000_000_000L) // push far beyond any ISO expiresAt
        val staleResult = provider.getTrainRunningStatus(run)
        assertEquals(LiveDataState.STALE, staleResult.state)
        assertEquals(DataClassification.STALE_CACHE, staleResult.dataClassification)
    }

    @Test
    fun `circuit breaker opens after repeated upstream failures and falls back cleanly`() = runBlocking {
        val now = AtomicLong(1_763_100_000_000L)
        val failingApi = FakeRailwayBackendApi.failingSlowly(delayMs = 5L)
        val provider = AuthorizedBackendRailwayDataProvider(
            backendApi = failingApi,
            clockMillis = { now.get() }
        )
        val rajdhani = IndianRailCatalog.findTrain("12951")!!
        val run = IndianRailCatalog.buildTrainRun(rajdhani, "2026-11-17")

        // 3 sequential failures open circuit breaker (each fails with IOException)
        repeat(3) {
            val res = provider.getTrainRunningStatus(run)
            assertEquals(LiveDataState.SCHEDULED_ONLY, res.state)
        }
        val callsAtBreakerOpen = failingApi.runningStatusCalls.get()
        assertTrue(callsAtBreakerOpen >= 3)

        // While circuit breaker cooldown is active, upstream backend must NOT be hammered
        val fallbackDuringCooldown = provider.getTrainRunningStatus(run)
        assertEquals(LiveDataState.SCHEDULED_ONLY, fallbackDuringCooldown.state)
        assertEquals(callsAtBreakerOpen, failingApi.runningStatusCalls.get())
    }

    @Test
    fun `location proximity helper rejects mock, stale, and coarse locations while accepting fresh perimeter fixes`() {
        val sbc = IndianRailCatalog.findStation("SBC")!!
        val now = 1_763_100_000_000L

        val mockRes = LocationProximityHelper.evaluateLocationSample(
            station = sbc,
            latitude = sbc.latitude,
            longitude = sbc.longitude,
            hasAccuracy = true,
            accuracyMeters = 15f,
            fixTimeMillis = now - 5_000L,
            isMock = true,
            nowMillis = now
        )
        assertTrue(mockRes.isFailure)
        assertTrue(mockRes.exceptionOrNull() is SecurityException)

        val staleRes = LocationProximityHelper.evaluateLocationSample(
            station = sbc,
            latitude = sbc.latitude,
            longitude = sbc.longitude,
            hasAccuracy = true,
            accuracyMeters = 20f,
            fixTimeMillis = now - 300_000L, // 5 mins > 120s max age
            isMock = false,
            nowMillis = now
        )
        assertTrue(staleRes.isFailure)

        val coarseRes = LocationProximityHelper.evaluateLocationSample(
            station = sbc,
            latitude = sbc.latitude,
            longitude = sbc.longitude,
            hasAccuracy = true,
            accuracyMeters = 800f, // > 250m max accuracy
            fixTimeMillis = now - 2_000L,
            isMock = false,
            nowMillis = now
        )
        assertTrue(coarseRes.isFailure)

        val validNearRes = LocationProximityHelper.evaluateLocationSample(
            station = sbc,
            latitude = sbc.latitude + 0.002, // ~220m
            longitude = sbc.longitude,
            hasAccuracy = true,
            accuracyMeters = 25f,
            fixTimeMillis = now - 3_000L,
            isMock = false,
            nowMillis = now
        )
        assertTrue(validNearRes.isSuccess)
        val ok = validNearRes.getOrThrow()
        assertTrue(ok.isWithinStationPerimeter)
        assertEquals(ProximityVerificationStatus.VERIFIED_AT_PERIMETER, ok.verificationStatus)
    }
}
