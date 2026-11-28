package com.example.data.remote

import com.squareup.moshi.Json

/**
 * Relational PostgreSQL / Cloud Run DTO contracts aligned with the backend proxy & schema:
 * users, stations, trains, train_stops, journeys, platform_assignments, platform_memberships,
 * posts, media_assets, replies, reactions, saved_posts, translations, reports, notifications.
 * Serialized via Moshi KotlinJsonAdapterFactory (`moshi-kotlin`).
 */

data class CursorPageDto<T>(
    val items: List<T>,
    @param:Json(name = "next_cursor") val nextCursor: String? = null,
    @param:Json(name = "has_more") val hasMore: Boolean = false
)

data class PgUserDto(
    val id: String,
    val name: String,
    @param:Json(name = "photo_url") val photoUrl: String? = null,
    val language: String,
    @param:Json(name = "created_at") val createdAt: String
)

data class PgStationDto(
    val id: String,
    val code: String,
    val name: String,
    val latitude: Double,
    val longitude: Double
)

data class PgTrainDto(
    val id: String,
    val number: String,
    val name: String,
    @param:Json(name = "train_type") val trainType: String
)

data class PgTrainStopDto(
    @param:Json(name = "train_id") val trainId: String,
    @param:Json(name = "station_id") val stationId: String,
    @param:Json(name = "stop_sequence") val stopSequence: Int,
    @param:Json(name = "arrival_ist") val arrivalIst: String?,
    @param:Json(name = "departure_ist") val departureIst: String?,
    @param:Json(name = "day_offset") val dayOffset: Int = 0
)

data class PgTrainRunDto(
    @param:Json(name = "train_run_id") val trainRunId: String,
    @param:Json(name = "train_id") val trainId: String,
    @param:Json(name = "service_date") val serviceDate: String,
    @param:Json(name = "direction_code") val directionCode: String,
    val status: String
)

data class PgTrainRunningStatusDto(
    @param:Json(name = "train_run_id") val trainRunId: String,
    @param:Json(name = "train_id") val trainId: String,
    @param:Json(name = "service_date") val serviceDate: String,
    @param:Json(name = "current_station_code") val currentStationCode: String?,
    @param:Json(name = "delay_minutes") val delayMinutes: Int?,
    val summary: String,
    val source: String,
    @param:Json(name = "observed_at") val observedAt: String,
    @param:Json(name = "last_updated_at") val lastUpdatedAt: String,
    @param:Json(name = "expires_at") val expiresAt: String,
    val status: String,
    @param:Json(name = "provider_trip_id") val providerTripId: String? = null,
    @param:Json(name = "destination_code") val destinationCode: String? = null,
    @param:Json(name = "next_station_code") val nextStationCode: String? = null,
    @param:Json(name = "is_verified_arrival") val isVerifiedArrival: Boolean = false,
    @param:Json(name = "is_cancelled") val isCancelled: Boolean = false,
    @param:Json(name = "is_diverted") val isDiverted: Boolean = false,
    @param:Json(name = "confidence_label") val confidenceLabel: String? = null,
    @param:Json(name = "data_classification") val dataClassification: String? = null
)

data class PgStationArrivalDto(
    @param:Json(name = "station_code") val stationCode: String,
    @param:Json(name = "train_id") val trainId: String,
    @param:Json(name = "train_name") val trainName: String,
    @param:Json(name = "expected_platform") val expectedPlatform: String?,
    @param:Json(name = "delay_minutes") val delayMinutes: Int?,
    val source: String,
    @param:Json(name = "observed_at") val observedAt: String,
    @param:Json(name = "last_updated_at") val lastUpdatedAt: String,
    @param:Json(name = "expires_at") val expiresAt: String,
    val status: String,
    @param:Json(name = "scheduled_arrival_ist") val scheduledArrivalIst: String? = null,
    @param:Json(name = "scheduled_departure_ist") val scheduledDepartureIst: String? = null,
    @param:Json(name = "day_offset") val dayOffset: Int = 0,
    @param:Json(name = "data_classification") val dataClassification: String? = null
)

data class PgJourneyDto(
    val id: String,
    @param:Json(name = "user_id") val userId: String,
    @param:Json(name = "train_id") val trainId: String,
    @param:Json(name = "train_run_id") val trainRunId: String? = null,
    @param:Json(name = "service_date") val serviceDate: String,
    @param:Json(name = "boarding_sequence") val boardingSequence: Int,
    @param:Json(name = "destination_sequence") val destinationSequence: Int,
    val coach: String?,
    val status: String
)

data class PgPlatformAssignmentDto(
    @param:Json(name = "station_id") val stationId: String,
    @param:Json(name = "train_id") val trainId: String,
    @param:Json(name = "train_run_id") val trainRunId: String? = null,
    @param:Json(name = "service_date") val serviceDate: String,
    val platform: String?,
    @param:Json(name = "delay_minutes") val delayMinutes: Int? = null,
    val summary: String? = null,
    val source: String,
    @param:Json(name = "observed_at") val observedAt: String? = null,
    @param:Json(name = "last_updated_at") val lastUpdatedAt: String,
    @param:Json(name = "expires_at") val expiresAt: String,
    val status: String,
    @param:Json(name = "provider_trip_id") val providerTripId: String? = null,
    @param:Json(name = "confidence_label") val confidenceLabel: String? = null,
    @param:Json(name = "data_classification") val dataClassification: String? = null
)

data class PgPlatformMembershipDto(
    val id: String,
    @param:Json(name = "user_id") val userId: String,
    @param:Json(name = "station_id") val stationId: String,
    val platform: String,
    @param:Json(name = "valid_from") val validFrom: String,
    @param:Json(name = "valid_until") val validUntil: String
)

data class PgMediaAssetDto(
    val id: String,
    @param:Json(name = "storage_ref") val storageRef: String,
    @param:Json(name = "size_bytes") val sizeBytes: Long,
    @param:Json(name = "mime_type") val mimeType: String,
    @param:Json(name = "processing_status") val processingStatus: String
)

data class PgPostDto(
    val id: String,
    @param:Json(name = "author_id") val authorId: String,
    @param:Json(name = "audience_scope") val audienceScope: String,
    @param:Json(name = "train_id") val trainId: String?,
    @param:Json(name = "service_date") val serviceDate: String?,
    @param:Json(name = "boarding_sequence") val boardingSequence: Int?,
    @param:Json(name = "destination_sequence") val destinationSequence: Int?,
    @param:Json(name = "station_id") val stationId: String?,
    val platform: String?,
    val category: String,
    val transcript: String?,
    @param:Json(name = "text_content") val textContent: String? = null,
    val language: String?,
    @param:Json(name = "event_at") val eventAt: String,
    @param:Json(name = "created_at") val createdAt: String,
    @param:Json(name = "expires_at") val expiresAt: String,
    @param:Json(name = "moderation_status") val moderationStatus: String,
    @param:Json(name = "media_assets") val mediaAssets: List<PgMediaAssetDto> = emptyList()
)

data class PgReplyDto(
    val id: String,
    @param:Json(name = "post_id") val postId: String,
    @param:Json(name = "parent_reply_id") val parentReplyId: String? = null,
    @param:Json(name = "author_id") val authorId: String,
    @param:Json(name = "text_content") val textContent: String?,
    @param:Json(name = "audio_ref") val audioRef: String?,
    val transcript: String? = null,
    @param:Json(name = "created_at") val createdAt: String
)

data class PgPostLikeDto(
    @param:Json(name = "post_id") val postId: String,
    @param:Json(name = "user_id") val userId: String,
    @param:Json(name = "created_at") val createdAt: String
)

data class PgPostRepostDto(
    @param:Json(name = "repost_id") val repostId: String,
    @param:Json(name = "original_post_id") val originalPostId: String,
    @param:Json(name = "user_id") val userId: String,
    val commentary: String? = null,
    @param:Json(name = "created_at") val createdAt: String
)

data class PgPostShareDto(
    @param:Json(name = "share_id") val shareId: String,
    @param:Json(name = "post_id") val postId: String,
    @param:Json(name = "user_id") val userId: String,
    @param:Json(name = "action_type") val actionType: String,
    @param:Json(name = "created_at") val createdAt: String
)

data class PgReactionDto(
    @param:Json(name = "post_id") val postId: String,
    @param:Json(name = "user_id") val userId: String,
    val reaction: String
)

data class PgSavedPostDto(
    @param:Json(name = "user_id") val userId: String,
    @param:Json(name = "post_id") val postId: String
)

data class PgTranslationDto(
    @param:Json(name = "translation_id") val translationId: String? = null,
    @param:Json(name = "post_id") val postId: String,
    @param:Json(name = "post_version") val postVersion: Long = 1L,
    @param:Json(name = "source_language") val sourceLanguage: String? = null,
    @param:Json(name = "target_language") val targetLanguage: String,
    @param:Json(name = "translated_text") val translatedText: String,
    @param:Json(name = "translated_audio_ref") val translatedAudioRef: String? = null,
    @param:Json(name = "provider_version") val providerVersion: String = "gemini-3.8-flash-v1"
)

data class PgReportDto(
    val id: String,
    @param:Json(name = "reporter_id") val reporterId: String,
    @param:Json(name = "post_id") val postId: String,
    val reason: String,
    @param:Json(name = "review_status") val reviewStatus: String
)

data class PgNotificationDto(
    val id: String,
    @param:Json(name = "recipient_id") val recipientId: String,
    @param:Json(name = "actor_id") val actorId: String? = null,
    @param:Json(name = "post_id") val postId: String? = null,
    @param:Json(name = "event_type") val eventType: String,
    @param:Json(name = "created_at") val createdAt: String? = null,
    @param:Json(name = "read_at") val readAt: String? = null,
    @param:Json(name = "delivery_status") val deliveryStatus: String = "DELIVERED"
)
