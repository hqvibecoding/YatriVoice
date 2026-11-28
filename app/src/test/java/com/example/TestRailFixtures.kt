package com.example

import com.example.data.remote.CursorPageDto
import com.example.data.remote.PgJourneyDto
import com.example.data.remote.PgPlatformAssignmentDto
import com.example.data.remote.PgPlatformMembershipDto
import com.example.data.remote.PgPostDto
import com.example.data.remote.PgPostLikeDto
import com.example.data.remote.PgPostRepostDto
import com.example.data.remote.PgPostShareDto
import com.example.data.remote.PgReplyDto
import com.example.data.remote.PgReportDto
import com.example.data.remote.PgStationArrivalDto
import com.example.data.remote.PgStationDto
import com.example.data.remote.PgTrainRunDto
import com.example.data.remote.PgTrainRunningStatusDto
import com.example.data.remote.PgTrainStopDto
import com.example.data.remote.PgTranslationDto
import com.example.data.remote.PgUserDto
import com.example.data.remote.YatriVoiceBackendApi
import kotlinx.coroutines.delay
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

/**
 * Deterministic in-memory fake of [YatriVoiceBackendApi] strictly isolated to unit tests.
 */
class FakeRailwayBackendApi(
    var runningStatusResponder: suspend (String) -> PgTrainRunningStatusDto = { trainRunId ->
        PgTrainRunningStatusDto(
            trainRunId = trainRunId,
            trainId = "12951",
            serviceDate = "2026-11-17",
            currentStationCode = "BRC",
            nextStationCode = "RTM",
            delayMinutes = 5,
            summary = "Running 5m late near BRC",
            source = "Authorized NTES Partner Feed",
            observedAt = "2026-11-17T10:00:00Z",
            lastUpdatedAt = "2026-11-17T10:01:00Z",
            expiresAt = "2035-01-01T00:00:00Z",
            status = "LIVE",
            dataClassification = "LIVE_ACTUAL",
            confidenceLabel = "Live Partner Telemetry"
        )
    },
    var platformResponder: suspend (String, String, String) -> PgPlatformAssignmentDto = { stationId, trainId, serviceDate ->
        PgPlatformAssignmentDto(
            stationId = stationId,
            trainId = trainId,
            trainRunId = "TRN_${trainId}_${serviceDate}_UP",
            serviceDate = serviceDate,
            platform = "3",
            delayMinutes = 2,
            summary = "Expected on PF 3",
            source = "Authorized NTES Partner Feed",
            observedAt = "2026-11-17T10:00:00Z",
            lastUpdatedAt = "2026-11-17T10:01:00Z",
            expiresAt = "2035-01-01T00:00:00Z",
            status = "LIVE",
            dataClassification = "LIVE_ACTUAL",
            confidenceLabel = "Live Partner Telemetry"
        )
    },
    var boardResponder: suspend (String, String) -> List<PgStationArrivalDto> = { _, _ -> emptyList() }
) : YatriVoiceBackendApi {

    val runningStatusCalls = AtomicInteger(0)
    val platformCalls = AtomicInteger(0)
    val boardCalls = AtomicInteger(0)

    override suspend fun getTrainRunningStatus(trainRunId: String): PgTrainRunningStatusDto {
        runningStatusCalls.incrementAndGet()
        return runningStatusResponder(trainRunId)
    }

    override suspend fun getPlatformAssignment(
        stationId: String,
        trainId: String,
        serviceDate: String
    ): PgPlatformAssignmentDto {
        platformCalls.incrementAndGet()
        return platformResponder(stationId, trainId, serviceDate)
    }

    override suspend fun getStationBoard(stationCode: String, serviceDate: String): List<PgStationArrivalDto> {
        boardCalls.incrementAndGet()
        return boardResponder(stationCode, serviceDate)
    }

    override suspend fun getActiveRuns(trainId: String?): List<PgTrainRunDto> = emptyList()
    override suspend fun verifySession(bearerToken: String): PgUserDto = throw UnsupportedOperationException()
    override suspend fun checkInJourney(bearerToken: String, idempotencyKey: String, journey: PgJourneyDto): PgJourneyDto = throw UnsupportedOperationException()
    override suspend fun checkInPlatform(bearerToken: String, idempotencyKey: String, membership: PgPlatformMembershipDto): PgPlatformMembershipDto = throw UnsupportedOperationException()
    override suspend fun getTrainFeed(bearerToken: String, trainId: String, serviceDate: String, boardingSeq: Int, destinationSeq: Int, coach: String?, includePast: Boolean, cursor: String?, limit: Int): CursorPageDto<PgPostDto> = throw UnsupportedOperationException()
    override suspend fun getPlatformFeed(bearerToken: String, stationId: String, platform: String, includePast: Boolean, cursor: String?, limit: Int): CursorPageDto<PgPostDto> = throw UnsupportedOperationException()
    override suspend fun getStationWideFeed(bearerToken: String, stationId: String, cursor: String?, limit: Int): CursorPageDto<PgPostDto> = throw UnsupportedOperationException()
    override suspend fun getPostById(bearerToken: String, postId: String): PgPostDto = throw UnsupportedOperationException()
    override suspend fun createPost(bearerToken: String, idempotencyKey: String, post: PgPostDto): PgPostDto = throw UnsupportedOperationException()
    override suspend fun getReplies(bearerToken: String, postId: String, cursor: String?): CursorPageDto<PgReplyDto> = throw UnsupportedOperationException()
    override suspend fun addReply(bearerToken: String, idempotencyKey: String, postId: String, reply: PgReplyDto): PgReplyDto = throw UnsupportedOperationException()
    override suspend fun likePost(bearerToken: String, idempotencyKey: String, postId: String): PgPostLikeDto = throw UnsupportedOperationException()
    override suspend fun unlikePost(bearerToken: String, postId: String) = Unit
    override suspend fun getPostLikers(bearerToken: String, postId: String, cursor: String?, limit: Int): CursorPageDto<PgUserDto> = throw UnsupportedOperationException()
    override suspend fun createRepost(bearerToken: String, idempotencyKey: String, postId: String, repost: PgPostRepostDto): PgPostRepostDto = throw UnsupportedOperationException()
    override suspend fun removeRepost(bearerToken: String, postId: String) = Unit
    override suspend fun trackShareAction(bearerToken: String, idempotencyKey: String, postId: String, share: PgPostShareDto): PgPostShareDto = throw UnsupportedOperationException()
    override suspend fun searchAccessiblePosts(bearerToken: String, query: String, category: String?, cursor: String?): CursorPageDto<PgPostDto> = throw UnsupportedOperationException()
    override suspend fun requestTranslation(bearerToken: String, postId: String, postVersion: Long, targetLanguage: String, providerVersion: String): PgTranslationDto = throw UnsupportedOperationException()
    override suspend fun getStations(query: String?): List<PgStationDto> = emptyList()
    override suspend fun getTrainStops(trainId: String): List<PgTrainStopDto> = emptyList()
    override suspend fun submitReport(bearerToken: String, idempotencyKey: String, report: PgReportDto): PgReportDto = throw UnsupportedOperationException()
    override suspend fun deleteAccount(bearerToken: String) = Unit

    companion object {
        fun failingSlowly(delayMs: Long = 20L): FakeRailwayBackendApi = FakeRailwayBackendApi(
            runningStatusResponder = {
                delay(delayMs)
                throw IOException("Upstream timeout")
            },
            platformResponder = { _, _, _ ->
                delay(delayMs)
                throw IOException("Upstream timeout")
            },
            boardResponder = { _, _ ->
                delay(delayMs)
                throw IOException("Upstream timeout")
            }
        )
    }
}
