package com.example.domain.model

import com.example.core.TimeUtils
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

fun computeSegmentBuckets(boardingSeq: Int, destinationSeq: Int): List<Int> {
    if (boardingSeq <= 0 || destinationSeq < boardingSeq) return listOf(0)
    val startBucket = (boardingSeq - 1) / 5
    val endBucket = (destinationSeq - 1) / 5
    return (startBucket..endBucket).take(30)
}

/**
 * Exact directed travel legs traversed by a segment [boardingSeq -> destinationSeq].
 * Leg k represents the directed edge between stop k and stop (k + 1).
 * Two journeys satisfy strict overlap (b1 < d2 && b2 < d1) iff their leg sets intersect.
 */
fun computeRouteLegs(boardingSeq: Int, destinationSeq: Int): List<Int> {
    if (boardingSeq <= 0 || destinationSeq <= boardingSeq) return emptyList()
    return (boardingSeq until destinationSeq).take(200)
}

fun trainPartitionKey(trainId: String, serviceDate: String): String =
    "TRAIN_${trainId.trim()}_${serviceDate.trim()}"

fun platformPartitionKey(stationCode: String, platformNumber: String): String =
    "PF_${stationCode.trim().uppercase()}_${platformNumber.trim().uppercase()}"

fun stationWidePartitionKey(stationCode: String): String =
    "SW_${stationCode.trim().uppercase()}"

fun trainAtPlatformPartitionKey(trainRunId: String, platformKey: String): String =
    "TAP_${trainRunId.trim()}_${platformKey.trim()}"

@IgnoreExtraProperties
data class MediaAsset(
    val id: String = "",
    val mimeType: String = "",
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val processingStatus: String = "READY"
)

@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val email: String = "",
    val preferredLanguage: String = "en",
    val darkTheme: Boolean = true,
    val activeTrainKey: String = "",
    val activeTrainRunId: String = "",
    val activeTrainId: String = "",
    val activeServiceDate: String = "",
    val activeDirectionCode: String = "UP",
    val activeBoardingSeq: Int = 0,
    val activeDestinationSeq: Int = 0,
    val activeTrainBuckets: List<Int> = emptyList(),
    val activeCoach: String = "",
    val activePlatformKey: String = "",
    val activeStationWideKey: String = "",
    val activeStationCode: String = "",
    val activePlatformNumber: String = "",
    val activePlatformExpiresAt: Timestamp? = null,
    val activePlatformProximityVerified: Boolean = false,
    val notificationsOptIn: Boolean = true,
    val shareLocationProximity: Boolean = false,
    val likedPostsPrivate: Boolean = true,
    val savedPostsPrivate: Boolean = true,
    val blockedUserIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun hasActiveTrain(): Boolean =
        activeTrainKey.isNotBlank() && activeBoardingSeq >= 1 && activeDestinationSeq > activeBoardingSeq

    fun hasActivePlatform(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val exp = activePlatformExpiresAt?.toDate()?.time ?: 0L
        return activePlatformKey.isNotBlank() && exp > nowMillis
    }

    fun hasActiveStationWide(): Boolean =
        activeStationWideKey.isNotBlank() || activeStationCode.isNotBlank()
}

@IgnoreExtraProperties
data class PublicProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val preferredLanguage: String = "en",
    val savedPostsPrivate: Boolean = true,
    val publicSavedPostIds: List<String> = emptyList(),
    val visitedDestinations: List<String> = emptyList(),
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class JourneyCheckIn(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trainId: String = "",
    val trainRunId: String = "",
    val trainName: String = "",
    val serviceDate: String = "",
    val direction: String = "",
    val boardingStationCode: String = "",
    val destinationStationCode: String = "",
    val boardingSeq: Int = 1,
    val destinationSeq: Int = 2,
    val coach: String = "",
    val pnrLast4: String = "",
    val pnrVerified: Boolean = false,
    val proximityVerified: Boolean = false,
    val status: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class PlatformMembership(
    @DocumentId val id: String = "",
    val userId: String = "",
    val stationCode: String = "",
    val stationName: String = "",
    val platformNumber: String = "",
    val proximityVerified: Boolean = false,
    val status: String = "ACTIVE",
    val validFrom: Timestamp? = null,
    val expiresAt: Timestamp? = null
)

@IgnoreExtraProperties
data class CommunityPost(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorPhotoUrl: String = "",
    val audienceScope: String = AudienceScope.TRAIN_JOURNEY.wireValue,
    val audiencePartitionKey: String = "",
    val trainKey: String = "",
    val trainRunId: String = "",
    val platformKey: String = "",
    val platformConfirmed: Boolean = false,
    val trainId: String = "",
    val trainName: String = "",
    val serviceDate: String = "",
    val boardingSeq: Int = 0,
    val destinationSeq: Int = 0,
    val segmentBuckets: List<Int> = emptyList(),
    val legIds: List<Int> = emptyList(),
    val coach: String = "",
    val stationCode: String = "",
    val stationName: String = "",
    val platformNumber: String = "",
    val category: String = "General Discussion",
    val textContent: String = "",
    val transcript: String = "",
    val detectedLanguage: String = "en",
    val audioBase64: String = "",
    val audioDurationMs: Long = 0L,
    val imagePayloads: List<String> = emptyList(),
    val mediaAssets: List<MediaAsset> = emptyList(),
    val postVersion: Long = 1L,
    val likesCount: Long = 0L,
    val repliesCount: Long = 0L,
    val repostsCount: Long = 0L,
    val shareInitiationsCount: Long = 0L,
    val shareLinkOpensCount: Long = 0L,
    val confirmedActiveCount: Long = 0L,
    val confirmedResolvedCount: Long = 0L,
    @get:PropertyName("isRepost")
    @field:PropertyName("isRepost")
    val isRepost: Boolean = false,
    val repostedFromPostId: String = "",
    val repostedFromAuthorId: String = "",
    val repostedFromAuthorName: String = "",
    val repostedFromAuthorPhotoUrl: String = "",
    val repostedFromCreatedAt: Timestamp? = null,
    val repostCommentary: String = "",
    val mediaRefPostId: String = "",
    val status: String = PostStatus.ACTIVE.wireValue,
    val moderationStatus: String = "APPROVED",
    val eventAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val expMs = expiresAt?.toDate()?.time ?: Long.MAX_VALUE
        return status == PostStatus.EXPIRED.wireValue || expMs <= nowMillis
    }

    fun isArchivedOrPreviousDay(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (isExpired(nowMillis)) return true
        val referenceTs = eventAt ?: createdAt
        return !TimeUtils.isSameIstDay(referenceTs, Date(nowMillis))
    }

    fun isVoicePost(): Boolean =
        !isRepost && (
            audioBase64.isNotBlank() ||
                audioDurationMs > 0L ||
                mediaAssets.any { it.mimeType.startsWith("audio", ignoreCase = true) }
            )

    fun overlapsSegment(userBoardSeq: Int, userDestSeq: Int): Boolean {
        if (audienceScope == AudienceScope.STATION_PLATFORM.wireValue ||
            audienceScope == AudienceScope.STATION_WIDE.wireValue
        ) {
            return true
        }
        if (audienceScope == AudienceScope.TRAIN_AT_PLATFORM.wireValue) {
            if (boardingSeq <= 0 || destinationSeq <= 0) return false
            return boardingSeq <= userDestSeq && destinationSeq >= userBoardSeq
        }
        // Strict travel overlap only for TRAIN_JOURNEY & COACH:
        // Trips touching only at a single endpoint (e.g. A->B [1..2] vs B->C [2..4]) must NOT overlap.
        if (boardingSeq <= 0 || destinationSeq <= boardingSeq || userDestSeq <= userBoardSeq) return false
        return boardingSeq < userDestSeq && userBoardSeq < destinationSeq
    }

    fun toCreateMap(): Map<String, Any> {
        val resolvedLegs = legIds.ifEmpty {
            if (audienceScope == AudienceScope.TRAIN_JOURNEY.wireValue || audienceScope == AudienceScope.COACH.wireValue) {
                computeRouteLegs(boardingSeq, destinationSeq)
            } else {
                emptyList()
            }
        }
        val resolvedBuckets = segmentBuckets.ifEmpty {
            if (boardingSeq > 0 && destinationSeq >= boardingSeq) {
                computeSegmentBuckets(boardingSeq, destinationSeq)
            } else {
                emptyList()
            }
        }
        val map = mutableMapOf<String, Any>(
            "authorId" to authorId,
            "authorName" to authorName,
            "authorPhotoUrl" to authorPhotoUrl,
            "audienceScope" to audienceScope,
            "audiencePartitionKey" to audiencePartitionKey,
            "category" to category,
            "textContent" to textContent,
            "transcript" to transcript,
            "detectedLanguage" to detectedLanguage,
            "audioDurationMs" to audioDurationMs,
            "imagePayloads" to imagePayloads,
            "postVersion" to postVersion,
            "likesCount" to likesCount,
            "repliesCount" to repliesCount,
            "repostsCount" to repostsCount,
            "shareInitiationsCount" to shareInitiationsCount,
            "shareLinkOpensCount" to shareLinkOpensCount,
            "confirmedActiveCount" to confirmedActiveCount,
            "confirmedResolvedCount" to confirmedResolvedCount,
            "isRepost" to isRepost,
            "status" to status,
            "moderationStatus" to moderationStatus,
            "eventAt" to (eventAt ?: FieldValue.serverTimestamp()),
            "createdAt" to FieldValue.serverTimestamp(),
            "expiresAt" to (expiresAt ?: Timestamp.now()),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (trainKey.isNotBlank()) map["trainKey"] = trainKey
        if (trainRunId.isNotBlank()) map["trainRunId"] = trainRunId
        if (platformKey.isNotBlank()) map["platformKey"] = platformKey
        if (audienceScope == AudienceScope.TRAIN_AT_PLATFORM.wireValue || platformConfirmed) {
            map["platformConfirmed"] = platformConfirmed
        }
        if (trainId.isNotBlank()) map["trainId"] = trainId
        if (trainName.isNotBlank()) map["trainName"] = trainName
        if (serviceDate.isNotBlank()) map["serviceDate"] = serviceDate
        if (boardingSeq > 0) map["boardingSeq"] = boardingSeq
        if (destinationSeq > 0) map["destinationSeq"] = destinationSeq
        if (resolvedBuckets.isNotEmpty()) map["segmentBuckets"] = resolvedBuckets
        if (resolvedLegs.isNotEmpty()) map["legIds"] = resolvedLegs
        if (coach.isNotBlank()) map["coach"] = coach
        if (stationCode.isNotBlank()) map["stationCode"] = stationCode
        if (stationName.isNotBlank()) map["stationName"] = stationName
        if (platformNumber.isNotBlank()) map["platformNumber"] = platformNumber
        if (audioBase64.isNotBlank()) map["audioBase64"] = audioBase64
        if (isRepost) {
            map["repostedFromPostId"] = repostedFromPostId
            map["repostedFromAuthorId"] = repostedFromAuthorId
            map["repostedFromAuthorName"] = repostedFromAuthorName
            map["repostedFromAuthorPhotoUrl"] = repostedFromAuthorPhotoUrl
            repostedFromCreatedAt?.let { map["repostedFromCreatedAt"] = it }
            if (repostCommentary.isNotBlank()) map["repostCommentary"] = repostCommentary
            if (mediaRefPostId.isNotBlank()) map["mediaRefPostId"] = mediaRefPostId
        }
        if (mediaAssets.isNotEmpty()) {
            map["mediaAssets"] = mediaAssets.map { asset ->
                mapOf(
                    "id" to asset.id,
                    "mimeType" to asset.mimeType,
                    "durationMs" to asset.durationMs,
                    "sizeBytes" to asset.sizeBytes,
                    "processingStatus" to asset.processingStatus
                )
            }
        }
        return map
    }
}

@IgnoreExtraProperties
data class PostLike(
    @DocumentId val id: String = "",
    val postId: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class LikedPostEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val postId: String = "",
    val audiencePartitionKey: String = "",
    @ServerTimestamp val likedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class PostRepost(
    @DocumentId val id: String = "",
    val repostId: String = "",
    val originalPostId: String = "",
    val userId: String = "",
    val commentary: String = "",
    val audiencePartitionKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class ShareActionType(val wireValue: String) {
    SHARE_INITIATED("SHARE_INITIATED"),
    LINK_COPIED("LINK_COPIED"),
    SHARE_LINK_OPENED("SHARE_LINK_OPENED")
}

@IgnoreExtraProperties
data class PostShare(
    @DocumentId val id: String = "",
    val shareId: String = "",
    val postId: String = "",
    val userId: String = "",
    val actionType: String = ShareActionType.SHARE_INITIATED.wireValue,
    val audiencePartitionKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class EngagementShard(
    @DocumentId val id: String = "",
    val count: Long = 0L
)

@IgnoreExtraProperties
data class PostReply(
    @DocumentId val id: String = "",
    val postId: String = "",
    val parentReplyId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorPhotoUrl: String = "",
    val textContent: String = "",
    val transcript: String = "",
    val audioBase64: String = "",
    val audioDurationMs: Long = 0L,
    val imagePayloads: List<String> = emptyList(),
    val likesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class PostTranslation(
    @DocumentId val id: String = "",
    val postId: String = "",
    val postVersion: Long = 1L,
    val targetLanguage: String = "",
    val sourceLanguage: String = "",
    val translatedText: String = "",
    val translatedAudioRef: String = "",
    val providerVersion: String = "gemini-3.8-flash-v1",
    val machineGenerated: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class SavedPost(
    @DocumentId val id: String = "",
    val userId: String = "",
    val postId: String = "",
    val audiencePartitionKey: String = "",
    @ServerTimestamp val savedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class UserNotification(
    @DocumentId val id: String = "",
    val recipientId: String = "",
    val actorId: String = "",
    val postId: String = "",
    val audiencePartitionKey: String = "",
    val eventType: String = "",
    val summaryTitle: String = "",
    val read: Boolean = false,
    val readAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)
