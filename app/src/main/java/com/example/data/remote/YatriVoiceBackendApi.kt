package com.example.data.remote

import kotlinx.coroutines.delay
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException

/**
 * Retrofit contract for external Cloud Run + Managed PostgreSQL + Redis backend services.
 * Supports Bearer Firebase ID token verification, cursor-based pagination, signed upload URLs,
 * and idempotency keys for at-least-once safe mutations.
 */
interface YatriVoiceBackendApi {

    @POST("v1/auth/verify")
    suspend fun verifySession(
        @Header("Authorization") bearerToken: String
    ): PgUserDto

    @POST("v1/journeys")
    suspend fun checkInJourney(
        @Header("Authorization") bearerToken: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body journey: PgJourneyDto
    ): PgJourneyDto

    @POST("v1/platform-memberships")
    suspend fun checkInPlatform(
        @Header("Authorization") bearerToken: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body membership: PgPlatformMembershipDto
    ): PgPlatformMembershipDto

    @GET("v1/feeds/train")
    suspend fun getTrainFeed(
        @Header("Authorization") bearerToken: String,
        @Query("train_id") trainId: String,
        @Query("service_date") serviceDate: String,
        @Query("boarding_seq") boardingSeq: Int,
        @Query("destination_seq") destinationSeq: Int,
        @Query("coach") coach: String?,
        @Query("include_past") includePast: Boolean,
        @Query("cursor") cursor: String?,
        @Query("limit") limit: Int = 20
    ): CursorPageDto<PgPostDto>

    @GET("v1/feeds/platform")
    suspend fun getPlatformFeed(
        @Header("Authorization") bearerToken: String,
        @Query("station_id") stationId: String,
        @Query("platform") platform: String,
        @Query("include_past") includePast: Boolean,
        @Query("cursor") cursor: String?,
        @Query("limit") limit: Int = 20
    ): CursorPageDto<PgPostDto>

    @GET("v1/feeds/station-wide")
    suspend fun getStationWideFeed(
        @Header("Authorization") bearerToken: String,
        @Query("station_id") stationId: String,
        @Query("cursor") cursor: String?,
        @Query("limit") limit: Int = 20
    ): CursorPageDto<PgPostDto>

    @GET("v1/posts/{postId}")
    suspend fun getPostById(
        @Header("Authorization") bearerToken: String,
        @Path("postId") postId: String
    ): PgPostDto

    @POST("v1/posts")
    suspend fun createPost(
        @Header("Authorization") bearerToken: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body post: PgPostDto
    ): PgPostDto

    @GET("v1/posts/{postId}/replies")
    suspend fun getReplies(
        @Header("Authorization") bearerToken: String,
        @Path("postId") postId: String,
        @Query("cursor") cursor: String?
    ): CursorPageDto<PgReplyDto>

    @POST("v1/posts/{postId}/replies")
    suspend fun addReply(
        @Header("Authorization") bearerToken: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Path("postId") postId: String,
        @Body reply: PgReplyDto
    ): PgReplyDto

    @POST("v1/posts/{postId}/likes")
    suspend fun likePost(
        @Header("Authorization") bearerToken: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Path("postId") postId: String
    ): PgPostLikeDto

    @DELETE("v1/posts/{postId}/likes/me")
    suspend fun unlikePost(
        @Header("Authorization") bearerToken: String,
        @Path("postId") postId: String
    )

    @GET("v1/posts/{postId}/likes")
    suspend fun getPostLikers(
        @Header("Authorization") bearerToken: String,
        @Path("postId") postId: String,
        @Query("cursor") cursor: String?,
        @Query("limit") limit: Int = 20
    ): CursorPageDto<PgUserDto>

    @POST("v1/posts/{postId}/reposts")
    suspend fun createRepost(
        @Header("Authorization") bearerToken: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Path("postId") postId: String,
        @Body repost: PgPostRepostDto
    ): PgPostRepostDto

    @DELETE("v1/posts/{postId}/reposts/me")
    suspend fun removeRepost(
        @Header("Authorization") bearerToken: String,
        @Path("postId") postId: String
    )

    @POST("v1/posts/{postId}/shares")
    suspend fun trackShareAction(
        @Header("Authorization") bearerToken: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Path("postId") postId: String,
        @Body share: PgPostShareDto
    ): PgPostShareDto

    @GET("v1/search")
    suspend fun searchAccessiblePosts(
        @Header("Authorization") bearerToken: String,
        @Query("q") query: String,
        @Query("category") category: String?,
        @Query("cursor") cursor: String?
    ): CursorPageDto<PgPostDto>

    @POST("v1/posts/{postId}/translations")
    suspend fun requestTranslation(
        @Header("Authorization") bearerToken: String,
        @Path("postId") postId: String,
        @Query("post_version") postVersion: Long,
        @Query("target_language") targetLanguage: String,
        @Query("provider_version") providerVersion: String
    ): PgTranslationDto

    @GET("v1/railway/stations")
    suspend fun getStations(@Query("q") query: String?): List<PgStationDto>

    @GET("v1/railway/trains/{trainId}/stops")
    suspend fun getTrainStops(@Path("trainId") trainId: String): List<PgTrainStopDto>

    @GET("v1/railway/platform-assignment")
    suspend fun getPlatformAssignment(
        @Query("station_id") stationId: String,
        @Query("train_id") trainId: String,
        @Query("service_date") serviceDate: String
    ): PgPlatformAssignmentDto

    @GET("v1/railway/train-runs/{trainRunId}/status")
    suspend fun getTrainRunningStatus(
        @Path("trainRunId") trainRunId: String
    ): PgTrainRunningStatusDto

    @GET("v1/railway/stations/{stationCode}/board")
    suspend fun getStationBoard(
        @Path("stationCode") stationCode: String,
        @Query("service_date") serviceDate: String
    ): List<PgStationArrivalDto>

    @GET("v1/railway/runs")
    suspend fun getActiveRuns(
        @Query("train_id") trainId: String? = null
    ): List<PgTrainRunDto>

    @POST("v1/reports")
    suspend fun submitReport(
        @Header("Authorization") bearerToken: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body report: PgReportDto
    ): PgReportDto

    @DELETE("v1/users/me")
    suspend fun deleteAccount(
        @Header("Authorization") bearerToken: String
    )
}

/**
 * Exponential backoff retry utility for transient Cloud Run / PostgreSQL network failures.
 */
suspend fun <T> withExponentialBackoff(
    maxRetries: Int = 3,
    initialDelayMs: Long = 350L,
    factor: Double = 2.0,
    block: suspend () -> T
): T {
    var currentDelay = initialDelayMs
    var lastError: Throwable? = null
    repeat(maxRetries) { attempt ->
        try {
            return block()
        } catch (e: IOException) {
            lastError = e
            if (attempt < maxRetries - 1) {
                delay(currentDelay)
                currentDelay = (currentDelay * factor).toLong()
            }
        }
    }
    throw lastError ?: IllegalStateException("Retry exhausted")
}
