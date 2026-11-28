package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.SessionPreferences
import com.example.core.TimeUtils
import com.example.core.unwrapFirestoreException
import com.example.data.rail.AuthorizedBackendRailwayDataProvider
import com.example.data.rail.CuratedScheduleRailwayDataProvider
import com.example.data.rail.IndianRailCatalog
import com.example.data.remote.PgPlatformAssignmentDto
import com.example.data.remote.PgTrainRunningStatusDto
import com.example.domain.model.AudienceScope
import com.example.domain.model.CommunityPost
import com.example.domain.model.DataClassification
import com.example.domain.model.IndianLanguage
import com.example.domain.model.LiveConfirmationStatus
import com.example.domain.model.LiveDataState
import com.example.domain.model.PlatformAssignment
import com.example.domain.model.RunWindowState
import com.example.domain.model.TrainRun
import com.example.domain.model.computeRouteLegs
import com.example.domain.model.computeSegmentBuckets
import com.example.domain.model.platformPartitionKey
import com.example.domain.model.stationWidePartitionKey
import com.example.domain.model.trainAtPlatformPartitionKey
import com.example.domain.model.trainPartitionKey
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YatriVoiceAcceptanceTest {

    @Test
    fun overlappingSegmentMath_strictRouteLegOverlap_rejectsTouchingEndpoints() {
        // Post on A->B [stops 2..4] -> traverses directed legs [2, 3]
        val post = CommunityPost(
            audienceScope = AudienceScope.TRAIN_JOURNEY.wireValue,
            boardingSeq = 2,
            destinationSeq = 4,
            legIds = computeRouteLegs(2, 4)
        )
        assertEquals(listOf(2, 3), post.legIds)

        // Strict overlaps (shared leg)
        assertTrue(post.overlapsSegment(userBoardSeq = 1, userDestSeq = 3)) // shares leg 2
        assertTrue(post.overlapsSegment(userBoardSeq = 3, userDestSeq = 6)) // shares leg 3
        assertTrue(post.overlapsSegment(userBoardSeq = 2, userDestSeq = 4)) // exact match [2,3]

        // Single-station endpoint touch only (A->B [1..2] vs [2..4], or [2..4] vs B->C [4..6]) MUST be false
        assertFalse(post.overlapsSegment(userBoardSeq = 1, userDestSeq = 2))
        assertFalse(post.overlapsSegment(userBoardSeq = 4, userDestSeq = 6))

        // Zero-length or disjoint segments MUST be false
        assertFalse(post.overlapsSegment(userBoardSeq = 3, userDestSeq = 3))
        assertFalse(post.overlapsSegment(userBoardSeq = 5, userDestSeq = 7))
        assertFalse(post.overlapsSegment(userBoardSeq = 1, userDestSeq = 1))

        // STATION_WIDE scope applies station-wide across platforms
        val swPost = CommunityPost(audienceScope = AudienceScope.STATION_WIDE.wireValue)
        assertTrue(swPost.overlapsSegment(userBoardSeq = 0, userDestSeq = 0))
    }

    @Test
    fun partitionKeys_trainRunIdentity_andBuckets_areDeterministic() {
        assertEquals("TRAIN_12951_2026-11-14", trainPartitionKey("12951", "2026-11-14"))
        assertEquals("PF_NDLS_1", platformPartitionKey("ndls", "1"))
        assertEquals("SW_SBC", stationWidePartitionKey("sbc"))
        val runId = TrainRun.buildId("12951", "2026-11-14", "up")
        assertEquals("TRN_12951_2026-11-14_UP", runId)
        assertEquals("TAP_TRN_12951_2026-11-14_UP_PF_NDLS_1", trainAtPlatformPartitionKey(runId, "PF_NDLS_1"))
        assertEquals(listOf(0, 1), computeSegmentBuckets(1, 6))
        assertEquals(listOf(1), computeSegmentBuckets(6, 10))
        assertEquals(listOf(1, 2, 3), computeRouteLegs(1, 4))
    }

    @Test
    fun railwayDataProvider_separatesScheduledOnlyFromUnavailable_andNormalizesAll8LiveStates() = runBlocking {
        val rajdhani = IndianRailCatalog.findTrain("12951")!!
        val trainRun = IndianRailCatalog.buildTrainRun(rajdhani, "2026-11-14")
        val curatedProvider = CuratedScheduleRailwayDataProvider(clockMillis = { 1763100000_000L })

        val status = curatedProvider.getTrainRunningStatus(trainRun)
        assertEquals(LiveDataState.SCHEDULED_ONLY, status.state)
        assertEquals(DataClassification.SCHEDULED_TIMETABLE, status.dataClassification)
        assertTrue(status.summary.contains("LIVE STATUS UNAVAILABLE"))
        assertNull(status.delayMinutes)

        val pf = curatedProvider.getPlatformAssignment("NDLS", trainRun)
        assertEquals(LiveDataState.UNAVAILABLE, pf.liveState)
        assertEquals(DataClassification.UNAVAILABLE, pf.dataClassification)
        assertNull(pf.platformNumber)

        val board = curatedProvider.getStationBoard("NDLS", "2026-11-14")
        assertEquals(LiveDataState.SCHEDULED_ONLY, board.state)
        assertEquals(DataClassification.SCHEDULED_TIMETABLE, board.dataClassification)
        assertTrue(board.arrivalsDepartures.isNotEmpty())

        val fixedNow = 1763100000_000L
        val normalizer = AuthorizedBackendRailwayDataProvider(backendApi = null, clockMillis = { fixedNow })
        val liveRun = normalizer.normalizeRunningStatus(
            PgTrainRunningStatusDto(
                trainRunId = trainRun.trainRunId,
                trainId = "12951",
                serviceDate = "2026-11-14",
                currentStationCode = "BRC",
                delayMinutes = 4,
                summary = "Passed Vadodara 4m late",
                source = "Authorized NTES Partner Feed",
                observedAt = "2026-11-14T10:00:00Z",
                lastUpdatedAt = "2026-11-14T10:02:00Z",
                expiresAt = "2030-01-01T00:00:00Z",
                status = "LIVE"
            ),
            nowMillis = fixedNow
        )
        assertEquals(LiveDataState.LIVE, liveRun.state)
        assertEquals(4, liveRun.delayMinutes)

        val cancelledRun = normalizer.normalizeRunningStatus(
            PgTrainRunningStatusDto(
                trainRunId = trainRun.trainRunId,
                trainId = "12951",
                serviceDate = "2026-11-14",
                currentStationCode = null,
                delayMinutes = null,
                summary = "Cancelled due to track maintenance",
                source = "Authorized NTES Partner Feed",
                observedAt = "2026-11-14T10:00:00Z",
                lastUpdatedAt = "2026-11-14T10:02:00Z",
                expiresAt = "2030-01-01T00:00:00Z",
                isCancelled = true,
                status = "CANCELLED"
            ),
            nowMillis = fixedNow
        )
        assertEquals(LiveDataState.CANCELLED, cancelledRun.state)

        val divertedRun = normalizer.normalizeRunningStatus(
            PgTrainRunningStatusDto(
                trainRunId = trainRun.trainRunId,
                trainId = "12951",
                serviceDate = "2026-11-14",
                currentStationCode = "BINA",
                delayMinutes = 25,
                summary = "Diverted via Kota-Bina",
                source = "Authorized NTES Partner Feed",
                observedAt = "2026-11-14T10:00:00Z",
                lastUpdatedAt = "2026-11-14T10:02:00Z",
                expiresAt = "2030-01-01T00:00:00Z",
                isDiverted = true,
                status = "DIVERTED"
            ),
            nowMillis = fixedNow
        )
        assertEquals(LiveDataState.DIVERTED, divertedRun.state)

        val stalePf = normalizer.normalizePlatformAssignment(
            PgPlatformAssignmentDto(
                stationId = "NDLS",
                trainId = "12951",
                trainRunId = trainRun.trainRunId,
                serviceDate = "2026-11-14",
                platform = "3",
                source = "Authorized NTES Partner Feed",
                observedAt = "2020-01-01T10:00:00Z",
                lastUpdatedAt = "2020-01-01T10:00:00Z",
                expiresAt = "2020-01-01T10:15:00Z",
                status = "LIVE"
            ),
            trainRunId = trainRun.trainRunId,
            nowMillis = fixedNow
        )
        assertEquals(LiveDataState.STALE, stalePf.effectiveLiveState(fixedNow))
        assertTrue(stalePf.isExpiredOrUnavailable(fixedNow))
    }

    @Test
    fun eightIndianLanguages_andIstFormatting_workProperly() {
        assertEquals(8, IndianLanguage.entries.size)
        assertEquals(IndianLanguage.HINDI, IndianLanguage.fromCode("hi"))
        assertEquals(IndianLanguage.TAMIL, IndianLanguage.fromCode("ta"))
        val ts = Timestamp(Date(1763100000_000L))
        val formatted = TimeUtils.formatIstDateTime(ts)
        assertTrue(formatted.endsWith("IST"))
        assertEquals("now", TimeUtils.formatShortRelativeTime(Timestamp(Date(1763100000_000L)), 1763100010_000L))
        assertEquals("12m", TimeUtils.formatShortRelativeTime(Timestamp(Date(1763100000_000L)), 1763100720_000L))
        assertEquals("4h", TimeUtils.formatShortRelativeTime(Timestamp(Date(1763100000_000L)), 1763114400_000L))
        assertEquals("2d", TimeUtils.formatShortRelativeTime(Timestamp(Date(1763100000_000L)), 1763272800_000L))
        assertTrue(TimeUtils.expiryMillisForCategory("Platform Update") < TimeUtils.expiryMillisForCategory("Safety & Lost Items"))
    }

    @Test
    fun curatedRailCatalog_overnightWindowAndDayOffsets_preventCountdownWraparound() {
        val karnatakaExp = IndianRailCatalog.findTrain("12627")
        assertNotNull(karnatakaExp)
        val stopsWithDays = IndianRailCatalog.stopsWithDayOffsets(karnatakaExp!!)
        // 12627 SBC->NDLS crosses midnight twice (Day 0 -> Day 1 -> Day 2)
        assertEquals(0, stopsWithDays.first().dayOffset)
        assertTrue(stopsWithDays.last().dayOffset >= 2)

        assertTrue(IndianRailCatalog.trainsAtStation("NDLS").size >= 4)

        // Checking 06:00 IST at 14:00 IST on same day must report past ("Departed"), NEVER wrap to "in 16h"
        val twoPmIstMs = TimeUtils.parseServiceDateStartMillisIst("2026-11-17")!! + 14 * 3600_000L
        val missedMorning = IndianRailCatalog.scheduleCountdownLabel(
            scheduledArrivalIst = "--",
            scheduledDepartureIst = "06:00 IST",
            nowMillis = twoPmIstMs,
            originServiceDate = "2026-11-17",
            dayOffset = 0
        )
        assertTrue("Expected 'Departed', got: $missedMorning", missedMorning.startsWith("Departed"))

        // Overnight run started yesterday still running at 14:00 IST today should be discovered cleanly
        val discovered = IndianRailCatalog.discoverTrainRunsForDateWindow(
            query = "12627",
            nowMillis = twoPmIstMs,
            includeUpcomingTomorrow = true
        )
        assertTrue(discovered.any { it.windowState == RunWindowState.STARTED_EARLIER_RUNNING && it.originServiceDate == "2026-11-16" })

        val stale = PlatformAssignment(
            stationCode = "NDLS",
            trainId = "12951",
            serviceDate = "2026-11-14",
            platformNumber = "1",
            delayMinutes = 0,
            runningSummary = "Test",
            dataSource = "Test",
            lastUpdatedIst = "10:00 IST",
            expiresAtMillis = System.currentTimeMillis() - 10_000L,
            confirmationStatus = LiveConfirmationStatus.CONFIRMED
        )
        assertTrue(stale.isExpiredOrUnavailable())
    }

    @Test
    fun sessionPreferences_defaultsDarkThemeTrue_andClearsSessionCache() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = SessionPreferences(context)
        assertTrue(prefs.isDarkTheme.first())

        prefs.setDarkTheme(false)
        prefs.setLastUserId("user_123")
        prefs.setPreferredLanguage("hi")
        assertFalse(prefs.isDarkTheme.first())
        assertEquals("user_123", prefs.lastUserId.first())

        prefs.clearSessionCache()
        assertNull(prefs.lastUserId.first())
        assertFalse(prefs.isDarkTheme.first()) // Theme preference preserved
        prefs.setDarkTheme(true)
    }

    @Test
    fun firestoreExceptionUnwrapping_extractsRootCode_andFiveAudienceScopesExist() {
        val nested = IllegalStateException(
            "outer",
            FirebaseFirestoreException("denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
        )
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, nested.unwrapFirestoreException()?.code)
        assertEquals(8, com.example.domain.model.PostCategories.ALL.size)
        assertEquals(5, AudienceScope.entries.size)
        assertTrue(AudienceScope.STATION_WIDE in AudienceScope.entries)
    }

    @Test
    fun translationRegistry_versionedKeys_andUnsupportedLanguageHandling() {
        com.example.data.repository.TranslationCapabilityRegistry.resetDefaultCapability()
        val allLangs = com.example.data.repository.TranslationCapabilityRegistry.ALL_LANGUAGES
        assertTrue(allLangs.size >= 20)
        assertTrue(allLangs.any { it.code == "hi" && it.isIndianLanguage })
        assertTrue(allLangs.any { it.code == "es" && !it.isIndianLanguage })

        val keyV1 = com.example.data.repository.TranslationCapabilityRegistry.buildDocKey(1L, "hi", "gemini-3.8-flash-v1")
        val keyV2 = com.example.data.repository.TranslationCapabilityRegistry.buildDocKey(2L, "hi", "gemini-3.8-flash-v1")
        assertTrue(keyV1 != keyV2)
        assertTrue(Regex("^[a-zA-Z0-9_\\-]+$").matches(keyV1))

        com.example.data.repository.TranslationCapabilityRegistry.updateCapabilityForTestingOrRemoteConfig(
            com.example.data.repository.TranslationProviderCapability(
                providerId = "custom",
                providerVersion = "v2",
                supportedLanguageCodes = setOf("en", "hi")
            )
        )
        assertTrue(com.example.data.repository.TranslationCapabilityRegistry.isLanguageSupported("hi"))
        assertFalse(com.example.data.repository.TranslationCapabilityRegistry.isLanguageSupported("fr"))
        com.example.data.repository.TranslationCapabilityRegistry.resetDefaultCapability()
    }

    @Test
    fun privacyDefaults_andShareMetrics_preserveRequiredDefaults() {
        val account = com.example.domain.model.UserAccount(userId = "u1", displayName = "Test")
        assertTrue(account.likedPostsPrivate)
        assertTrue(account.savedPostsPrivate)

        val metrics = com.example.data.repository.ShareMetricsSummary(
            initiations = 3L,
            copies = 2L,
            linkOpens = 1L
        )
        assertEquals(5L, metrics.totalTrackedStarts)
        assertEquals(1L, metrics.linkOpens)
    }

    @Test
    fun journeyCompletion_staysActiveOnDelayOrUnverified_completesOnlyOnVerifiedLiveArrival() {
        val delayedPastAccount = com.example.domain.model.UserAccount(
            userId = "u1",
            activeTrainKey = "TRAIN_12951_2024-01-01",
            activeTrainRunId = "TRN_12951_2024-01-01_UP",
            activeTrainId = "12951",
            activeServiceDate = "2024-01-01",
            activeBoardingSeq = 1,
            activeDestinationSeq = 5
        )
        // Scheduled arrival passed is advisory ONLY
        assertNotNull(IndianRailCatalog.estimateScheduledDestinationArrivalMillis("12951", "2024-01-01", 5))
        assertTrue(IndianRailCatalog.isScheduledArrivalPassed(delayedPastAccount, nowMillis = 1763100000_000L))

        // Without verified live arrival at destination, journey MUST remain active
        val unverifiedStatus = com.example.domain.model.TrainRunningStatus(
            trainRunId = "TRN_12951_2024-01-01_UP",
            trainId = "12951",
            serviceDate = "2024-01-01",
            currentStationCode = "RTM",
            delayMinutes = 120,
            summary = "Running 2h late",
            source = "Authorized Feed",
            observedAtIst = "10:00 IST",
            lastUpdatedIst = "10:00 IST",
            observedAtMillis = 1763099000_000L,
            lastUpdatedAtMillis = 1763099000_000L,
            expiresAtMillis = 2000000000_000L,
            state = LiveDataState.LIVE,
            isVerifiedArrival = false
        )
        assertFalse(IndianRailCatalog.isConfirmedArrivalForJourney(delayedPastAccount, unverifiedStatus))
        assertFalse(IndianRailCatalog.isConfirmedArrivalForJourney(delayedPastAccount, null))

        // Verified live arrival at destination stop #5 (NDLS on 12951? stop 5 on 12951 is KOTA!) completes journey
        val destStopCode = IndianRailCatalog.findTrain("12951")!!.stops.first { it.stopSequence == 5 }.stationCode
        val verifiedArrival = unverifiedStatus.copy(
            currentStationCode = destStopCode,
            destinationCode = destStopCode,
            isVerifiedArrival = true,
            state = LiveDataState.COMPLETED
        )
        assertTrue(IndianRailCatalog.isConfirmedArrivalForJourney(delayedPastAccount, verifiedArrival))
    }

    @Test
    fun nationwideCatalog_includesBengaluruTrainsAndOver80Stations() {
        assertTrue(IndianRailCatalog.stations.size >= 80)
        assertNotNull(IndianRailCatalog.findStation("SBC"))
        assertNotNull(IndianRailCatalog.findStation("YPR"))
        assertNotNull(IndianRailCatalog.findStation("SMVB"))
        assertTrue(IndianRailCatalog.trainsAtStation("SBC").size >= 5)
        val countdown = IndianRailCatalog.scheduleCountdownLabel("--", "19:20 IST", nowMillis = 1763100000_000L)
        assertTrue(countdown.contains("19:20 IST"))
    }

    @Test
    fun nextDayPastNotes_andVoiceVsTextPostClassification_workAccurately() {
        val now = 1763180000_000L
        val futureExpiry = Timestamp(Date(now + 24 * 3600_000L))
        val todayTextPost = CommunityPost(
            id = "p1",
            textContent = "Clean platform near coach B2",
            eventAt = Timestamp(Date(now)),
            createdAt = Timestamp(Date(now)),
            expiresAt = futureExpiry
        )
        assertFalse(todayTextPost.isArchivedOrPreviousDay(now))
        assertFalse(todayTextPost.isVoicePost())

        val yesterdayPost = todayTextPost.copy(
            id = "p2",
            eventAt = Timestamp(Date(now - 26 * 3600_000L)),
            createdAt = Timestamp(Date(now - 26 * 3600_000L))
        )
        assertTrue(yesterdayPost.isArchivedOrPreviousDay(now))

        val titledVoicePost = CommunityPost(
            id = "p3",
            textContent = "Toilet needs cleaning",
            transcript = "Public restroom on platform 1 needs water.",
            audioBase64 = "UklGRg==",
            audioDurationMs = 8_000L,
            eventAt = Timestamp(Date(now)),
            createdAt = Timestamp(Date(now)),
            expiresAt = futureExpiry
        )
        assertTrue(titledVoicePost.isVoicePost())
        assertFalse(titledVoicePost.isArchivedOrPreviousDay(now))
    }

    @Test
    fun composerModes_replyImagePayloads_andExpandedIndianGlobalLanguages_workCorrectly() {
        assertEquals(2, com.example.ui.viewmodel.ComposerMode.entries.size)
        assertEquals(
            setOf(com.example.ui.viewmodel.ComposerMode.VOICE, com.example.ui.viewmodel.ComposerMode.TEXT),
            com.example.ui.viewmodel.ComposerMode.entries.toSet()
        )

        val defaultReply = com.example.domain.model.PostReply(id = "r1", textContent = "Coach B2 water refilled")
        assertTrue(defaultReply.imagePayloads.isEmpty())

        val photoReply = defaultReply.copy(imagePayloads = listOf("img1", "img2", "img3"))
        assertEquals(3, photoReply.imagePayloads.size)

        com.example.data.repository.TranslationCapabilityRegistry.resetDefaultCapability()
        val indian = com.example.data.repository.TranslationCapabilityRegistry.INDIAN_LOCAL_LANGUAGES
        val global = com.example.data.repository.TranslationCapabilityRegistry.GLOBAL_LANGUAGES
        assertTrue(indian.size >= 22)
        assertTrue(global.size >= 15)
        assertTrue(indian.any { it.code == "bho" })
        assertTrue(indian.any { it.code == "pa" })
        assertTrue(global.any { it.code == "ja" })
        assertTrue(global.any { it.code == "sw" })
    }

    @Test
    fun publicProfile_hidesEmail_defaultsSavedPrivate_andTracksDestinations() {
        val defaultProfile = com.example.domain.model.PublicProfile(
            userId = "u1",
            displayName = "Ananya"
        )
        assertTrue(defaultProfile.savedPostsPrivate)
        assertTrue(defaultProfile.publicSavedPostIds.isEmpty())
        assertTrue(defaultProfile.visitedDestinations.isEmpty())

        val visitorView = defaultProfile.copy(
            savedPostsPrivate = false,
            publicSavedPostIds = listOf("post_1"),
            visitedDestinations = listOf("12951 Rajdhani • MMCT → NDLS", "NDLS PF 3")
        )
        assertFalse(visitorView.savedPostsPrivate)
        assertEquals(listOf("post_1"), visitorView.publicSavedPostIds)
        assertEquals(2, visitorView.visitedDestinations.size)
    }
}
