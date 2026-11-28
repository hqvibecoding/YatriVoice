package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.TimeUtils
import com.example.core.handleFirestoreError
import com.example.core.unwrapFirestoreException
import com.example.domain.model.AudienceScope
import com.example.domain.model.CommunityPost
import com.example.domain.model.JourneyCheckIn
import com.example.domain.model.LikedPostEntry
import com.example.domain.model.PlatformMembership
import com.example.domain.model.PostLike
import com.example.domain.model.PostReply
import com.example.domain.model.PostStatus
import com.example.domain.model.PostTranslation
import com.example.domain.model.PublicProfile
import com.example.domain.model.SavedPost
import com.example.domain.model.ShareActionType
import com.example.domain.model.TrainRun
import com.example.domain.model.UserAccount
import com.example.domain.model.UserNotification
import com.example.domain.model.computeRouteLegs
import com.example.domain.model.computeSegmentBuckets
import com.example.domain.model.platformPartitionKey
import com.example.domain.model.stationWidePartitionKey
import com.example.domain.model.trainPartitionKey
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs

data class PaginatedResult<T>(
    val items: List<T>,
    val nextCursor: DocumentSnapshot? = null,
    val hasMore: Boolean = false
)

data class ShareMetricsSummary(
    val initiations: Long = 0L,
    val copies: Long = 0L,
    val linkOpens: Long = 0L
) {
    val totalTrackedStarts: Long get() = initiations + copies
}

data class PostEngagementCounters(
    val likes: Long = 0L,
    val reposts: Long = 0L,
    val shareInitiations: Long = 0L,
    val shareCopies: Long = 0L,
    val shareLinkOpens: Long = 0L
)

class CommunityRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    // Per-operation mutexes prevent duplicate concurrent writes from rapid double-taps
    private val operationLocks = ConcurrentHashMap<String, Mutex>()

    private fun lockFor(key: String): Mutex =
        operationLocks.computeIfAbsent(key) { Mutex() }

    private fun shardIndexFor(seed: String): String =
        (abs(seed.hashCode()) % SHARD_COUNT).toString()

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing Firestore.")
    }

    suspend fun ensureUserAccount(
        uid: String,
        displayName: String,
        photoUrl: String,
        email: String,
        preferredLanguage: String = "en"
    ): UserAccount {
        val userRef = db.collection("users").document(uid)
        val publicRef = db.collection("publicProfiles").document(uid)
        val existingSnap = try {
            userRef.get().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, userRef.path)
            throw e
        }

        val safeName = displayName.trim().ifBlank { "Rail Passenger" }.take(80)
        val safePhoto = photoUrl.trim().take(180_000)
        if (!existingSnap.exists()) {
            val payload = mapOf(
                "userId" to uid,
                "displayName" to safeName,
                "photoUrl" to safePhoto,
                "email" to email.take(200),
                "preferredLanguage" to preferredLanguage,
                "darkTheme" to true,
                "notificationsOptIn" to true,
                "shareLocationProximity" to false,
                "likedPostsPrivate" to true,
                "savedPostsPrivate" to true,
                "blockedUserIds" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val publicPayload = mapOf(
                "userId" to uid,
                "displayName" to safeName,
                "photoUrl" to safePhoto,
                "preferredLanguage" to preferredLanguage,
                "savedPostsPrivate" to true,
                "publicSavedPostIds" to emptyList<String>(),
                "visitedDestinations" to emptyList<String>(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            try {
                db.runBatch { batch ->
                    batch.set(userRef, payload)
                    batch.set(publicRef, publicPayload)
                }.await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.CREATE, userRef.path)
                throw e
            }
        } else {
            val existingName = existingSnap.getString("displayName").orEmpty().trim()
            val existingPhoto = existingSnap.getString("photoUrl").orEmpty().trim()
            val needsNameSync = (existingName.isBlank() || existingName == "Rail Passenger") &&
                safeName.isNotBlank() && safeName != "Rail Passenger"
            val needsPhotoSync = existingPhoto.isBlank() && safePhoto.isNotBlank()
            if (needsNameSync || needsPhotoSync) {
                val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                val pubUpdates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                if (needsNameSync) {
                    updates["displayName"] = safeName
                    pubUpdates["displayName"] = safeName
                }
                if (needsPhotoSync) {
                    updates["photoUrl"] = safePhoto
                    pubUpdates["photoUrl"] = safePhoto
                }
                runCatching {
                    db.runBatch { batch ->
                        batch.set(userRef, updates, SetOptions.merge())
                        batch.set(publicRef, pubUpdates, SetOptions.merge())
                    }.await()
                }
            }
        }
        return userRef.get().await()
            .toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: UserAccount(id = uid, userId = uid, displayName = safeName, photoUrl = safePhoto, preferredLanguage = preferredLanguage)
    }

    fun observeUserAccount(uid: String): Flow<UserAccount?> = flow {
        val docRef = db.collection("users").document(uid)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserAccount::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = error.unwrapFirestoreException()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun getPublicProfile(userId: String): PublicProfile? {
        requireUserId()
        if (userId.isBlank()) return null
        val ref = db.collection("publicProfiles").document(userId)
        return try {
            val snap = ref.get().await()
            if (!snap.exists()) null
            else snap.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    suspend fun updateProfilePreferences(
        displayName: String? = null,
        preferredLanguage: String? = null,
        darkTheme: Boolean? = null,
        notificationsOptIn: Boolean? = null,
        shareLocationProximity: Boolean? = null,
        likedPostsPrivate: Boolean? = null,
        savedPostsPrivate: Boolean? = null
    ) {
        val uid = requireUserId()
        val userRef = db.collection("users").document(uid)
        val updates = mutableMapOf<String, Any>(
            "updatedAt" to FieldValue.serverTimestamp()
        )
        displayName?.let { updates["displayName"] = it.trim().ifBlank { "Rail Passenger" }.take(80) }
        preferredLanguage?.let { updates["preferredLanguage"] = it }
        darkTheme?.let { updates["darkTheme"] = it }
        notificationsOptIn?.let { updates["notificationsOptIn"] = it }
        shareLocationProximity?.let { updates["shareLocationProximity"] = it }
        likedPostsPrivate?.let { updates["likedPostsPrivate"] = it }
        savedPostsPrivate?.let { updates["savedPostsPrivate"] = it }

        try {
            userRef.set(updates, SetOptions.merge()).await()
            if (displayName != null || preferredLanguage != null || savedPostsPrivate != null) {
                val pubUpdates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                displayName?.let { pubUpdates["displayName"] = it.trim().ifBlank { "Rail Passenger" }.take(80) }
                preferredLanguage?.let { pubUpdates["preferredLanguage"] = it }
                if (savedPostsPrivate != null) {
                    pubUpdates["savedPostsPrivate"] = savedPostsPrivate
                    pubUpdates["publicSavedPostIds"] = if (savedPostsPrivate) {
                        emptyList<String>()
                    } else {
                        runCatching {
                            userRef.collection("savedPosts")
                                .orderBy("savedAt", Query.Direction.DESCENDING)
                                .limit(30)
                                .get()
                                .await()
                                .documents
                                .mapNotNull { it.getString("postId")?.takeIf(String::isNotBlank) }
                                .distinct()
                        }.getOrDefault(emptyList())
                    }
                }
                db.collection("publicProfiles").document(uid).set(pubUpdates, SetOptions.merge()).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            throw e
        }
    }

    suspend fun updateProfilePhoto(photoUrl: String) {
        val uid = requireUserId()
        val safePhoto = photoUrl.trim().take(180_000)
        val userRef = db.collection("users").document(uid)
        val publicRef = db.collection("publicProfiles").document(uid)
        val updates = mapOf(
            "photoUrl" to safePhoto,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            db.runBatch { batch ->
                batch.set(userRef, updates, SetOptions.merge())
                batch.set(publicRef, updates, SetOptions.merge())
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            throw e
        }
    }

    suspend fun checkInTrainJourney(
        trainId: String,
        trainName: String,
        serviceDate: String,
        direction: String,
        boardingStationCode: String,
        destinationStationCode: String,
        boardingSeq: Int,
        destinationSeq: Int,
        coach: String,
        pnrLast4: String,
        proximityVerified: Boolean,
        preferredLanguage: String? = null,
        directionCode: String = if (direction.contains("Down", ignoreCase = true)) "DN" else "UP"
    ): String {
        val uid = requireUserId()
        val trainKey = trainPartitionKey(trainId, serviceDate)
        val normalizedDirCode = if (directionCode.equals("DN", ignoreCase = true)) "DN" else "UP"
        val trainRunId = TrainRun.buildId(trainId, serviceDate, normalizedDirCode)
        val buckets = computeSegmentBuckets(boardingSeq, destinationSeq)
        val journeyId = UUID.randomUUID().toString()

        val journeyPayload = mutableMapOf<String, Any>(
            "userId" to uid,
            "trainId" to trainId,
            "trainRunId" to trainRunId,
            "trainName" to trainName.take(120),
            "serviceDate" to serviceDate,
            "direction" to direction.take(40),
            "boardingStationCode" to boardingStationCode,
            "destinationStationCode" to destinationStationCode,
            "boardingSeq" to boardingSeq,
            "destinationSeq" to destinationSeq,
            "coach" to coach.trim().uppercase().take(16),
            "pnrLast4" to pnrLast4.trim().take(10),
            "pnrVerified" to (pnrLast4.trim().length >= 4),
            "proximityVerified" to proximityVerified,
            "status" to "ACTIVE",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        val userUpdate = mutableMapOf<String, Any>(
            "activeTrainKey" to trainKey,
            "activeTrainRunId" to trainRunId,
            "activeTrainId" to trainId,
            "activeServiceDate" to serviceDate,
            "activeDirectionCode" to normalizedDirCode,
            "activeBoardingSeq" to boardingSeq,
            "activeDestinationSeq" to destinationSeq,
            "activeTrainBuckets" to buckets,
            "activeCoach" to coach.trim().uppercase().take(16),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        preferredLanguage?.let { userUpdate["preferredLanguage"] = it }

        val journeyRef = db.collection("journeys").document(journeyId)
        val userRef = db.collection("users").document(uid)
        val publicRef = db.collection("publicProfiles").document(uid)
        val destinationSummary = "$trainId • $boardingStationCode → $destinationStationCode".take(120)
        try {
            db.runBatch { batch ->
                batch.set(journeyRef, journeyPayload)
                batch.set(userRef, userUpdate, SetOptions.merge())
            }.await()
            runCatching {
                publicRef.set(
                    mapOf(
                        "visitedDestinations" to FieldValue.arrayUnion(destinationSummary),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
            }
            return journeyId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, journeyRef.path)
            throw e
        }
    }

    suspend fun checkInPlatform(
        stationCode: String,
        stationName: String,
        platformNumber: String,
        proximityVerified: Boolean,
        durationMinutes: Long = 180L
    ): String {
        val uid = requireUserId()
        val membershipId = UUID.randomUUID().toString()
        val pfKey = platformPartitionKey(stationCode, platformNumber)
        val expiresAt = Timestamp(Date(System.currentTimeMillis() + durationMinutes * 60_000L))

        val membershipPayload = mapOf(
            "userId" to uid,
            "stationCode" to stationCode.uppercase(),
            "stationName" to stationName.take(120),
            "platformNumber" to platformNumber.trim().uppercase(),
            "proximityVerified" to proximityVerified,
            "status" to "ACTIVE",
            "validFrom" to FieldValue.serverTimestamp(),
            "expiresAt" to expiresAt
        )

        val codeUpper = stationCode.trim().uppercase()
        val pfNumUpper = platformNumber.trim().uppercase()
        val swKey = stationWidePartitionKey(codeUpper)

        val userUpdate = mapOf(
            "activePlatformKey" to pfKey,
            "activeStationWideKey" to swKey,
            "activeStationCode" to codeUpper,
            "activePlatformNumber" to pfNumUpper,
            "activePlatformExpiresAt" to expiresAt,
            "activePlatformProximityVerified" to proximityVerified,
            "updatedAt" to FieldValue.serverTimestamp()
        )

        val memRef = db.collection("platformMemberships").document(membershipId)
        val userRef = db.collection("users").document(uid)
        val publicRef = db.collection("publicProfiles").document(uid)
        val platformSummary = "$codeUpper Platform $pfNumUpper".take(120)
        try {
            db.runBatch { batch ->
                batch.set(memRef, membershipPayload)
                batch.set(userRef, userUpdate, SetOptions.merge())
            }.await()
            runCatching {
                publicRef.set(
                    mapOf(
                        "visitedDestinations" to FieldValue.arrayUnion(platformSummary),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
            }
            return membershipId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, memRef.path)
            throw e
        }
    }

    suspend fun checkInStationWide(
        stationCode: String,
        stationName: String,
        proximityVerified: Boolean = false
    ) {
        val uid = requireUserId()
        val codeUpper = stationCode.trim().uppercase()
        val swKey = stationWidePartitionKey(codeUpper)
        val userRef = db.collection("users").document(uid)
        val publicRef = db.collection("publicProfiles").document(uid)
        try {
            userRef.set(
                mapOf(
                    "activeStationWideKey" to swKey,
                    "activeStationCode" to codeUpper,
                    "activePlatformProximityVerified" to proximityVerified,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
            runCatching {
                publicRef.set(
                    mapOf(
                        "visitedDestinations" to FieldValue.arrayUnion("$codeUpper Station (${stationName.take(60)})".take(120)),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            throw e
        }
    }

    suspend fun leaveStationWide() {
        val uid = requireUserId()
        val userRef = db.collection("users").document(uid)
        try {
            userRef.set(
                mapOf(
                    "activeStationWideKey" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            throw e
        }
    }

    suspend fun expirePlatformCheckIn() {
        val uid = requireUserId()
        val userRef = db.collection("users").document(uid)
        val expiredTs = Timestamp(Date(System.currentTimeMillis() - 1000L))
        try {
            userRef.set(
                mapOf(
                    "activePlatformKey" to "",
                    "activePlatformNumber" to "",
                    "activePlatformExpiresAt" to expiredTs,
                    "activePlatformProximityVerified" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            throw e
        }
    }

    /**
     * Completes or ends the active train journey check-in while keeping all past posts and history intact.
     */
    suspend fun completeActiveTrainJourney() {
        val uid = requireUserId()
        val userRef = db.collection("users").document(uid)
        try {
            userRef.set(
                mapOf(
                    "activeTrainKey" to "",
                    "activeTrainRunId" to "",
                    "activeTrainId" to "",
                    "activeServiceDate" to "",
                    "activeBoardingSeq" to 0,
                    "activeDestinationSeq" to 0,
                    "activeTrainBuckets" to emptyList<Int>(),
                    "activeCoach" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()

            val activeJourneys = runCatching {
                db.collection("journeys")
                    .whereEqualTo("userId", uid)
                    .whereEqualTo("status", "ACTIVE")
                    .limit(5)
                    .get()
                    .await()
            }.getOrNull()
            if (activeJourneys != null && !activeJourneys.isEmpty) {
                db.runBatch { batch ->
                    activeJourneys.documents.forEach { doc ->
                        batch.update(
                            doc.reference,
                            mapOf(
                                "status" to "COMPLETED",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }.await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            throw e
        }
    }

    /**
     * Fetches accessible posts authored by [targetUserId] within the viewer's active community scope
     * (or all own posts when viewing self) without exposing private accounts or violating rules.
     */
    suspend fun fetchAccessibleAuthorPosts(
        targetUserId: String,
        viewerAccount: UserAccount
    ): List<CommunityPost> {
        val uid = requireUserId()
        val results = mutableListOf<CommunityPost>()
        if (targetUserId == uid) {
            runCatching {
                db.collection("posts")
                    .whereEqualTo("authorId", uid)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(40)
                    .get()
                    .await()
                    .toObjects(CommunityPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrNull()?.let { results.addAll(it) }
            return results.distinctBy { it.id }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }

        if (viewerAccount.hasActiveTrain()) {
            val viewerLegs = computeRouteLegs(viewerAccount.activeBoardingSeq, viewerAccount.activeDestinationSeq)
            val legChunks = if (viewerLegs.isNotEmpty()) viewerLegs.chunked(30) else listOf(emptyList())
            legChunks.forEach { legChunk ->
                runCatching {
                    var q = db.collection("posts")
                        .whereEqualTo("audienceScope", AudienceScope.TRAIN_JOURNEY.wireValue)
                        .whereEqualTo("audiencePartitionKey", viewerAccount.activeTrainKey)
                    if (legChunk.isNotEmpty()) {
                        q = q.whereArrayContainsAny("legIds", legChunk)
                    }
                    q.orderBy("createdAt", Query.Direction.DESCENDING)
                        .limit(60)
                        .get()
                        .await()
                        .toObjects(CommunityPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter {
                            it.authorId == targetUserId &&
                                it.overlapsSegment(viewerAccount.activeBoardingSeq, viewerAccount.activeDestinationSeq)
                        }
                }.getOrNull()?.let { results.addAll(it) }
            }

            if (viewerAccount.activeCoach.isNotBlank()) {
                legChunks.forEach { legChunk ->
                    runCatching {
                        var q = db.collection("posts")
                            .whereEqualTo("audienceScope", AudienceScope.COACH.wireValue)
                            .whereEqualTo("audiencePartitionKey", viewerAccount.activeTrainKey)
                            .whereEqualTo("coach", viewerAccount.activeCoach)
                        if (legChunk.isNotEmpty()) {
                            q = q.whereArrayContainsAny("legIds", legChunk)
                        }
                        q.orderBy("createdAt", Query.Direction.DESCENDING)
                            .limit(40)
                            .get()
                            .await()
                            .toObjects(CommunityPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .filter {
                                it.authorId == targetUserId &&
                                    it.overlapsSegment(viewerAccount.activeBoardingSeq, viewerAccount.activeDestinationSeq)
                            }
                    }.getOrNull()?.let { results.addAll(it) }
                }
            }
        }

        if (viewerAccount.hasActivePlatform()) {
            runCatching {
                db.collection("posts")
                    .whereEqualTo("audienceScope", AudienceScope.STATION_PLATFORM.wireValue)
                    .whereEqualTo("audiencePartitionKey", viewerAccount.activePlatformKey)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(60)
                    .get()
                    .await()
                    .toObjects(CommunityPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.authorId == targetUserId }
            }.getOrNull()?.let { results.addAll(it) }
        }

        if (viewerAccount.hasActiveStationWide()) {
            val swKey = viewerAccount.activeStationWideKey.ifBlank {
                stationWidePartitionKey(viewerAccount.activeStationCode)
            }
            runCatching {
                db.collection("posts")
                    .whereEqualTo("audienceScope", AudienceScope.STATION_WIDE.wireValue)
                    .whereEqualTo("audiencePartitionKey", swKey)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(60)
                    .get()
                    .await()
                    .toObjects(CommunityPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.authorId == targetUserId }
            }.getOrNull()?.let { results.addAll(it) }
        }

        return results.distinctBy { it.id }
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }

    fun observeTrainFeed(
        trainKey: String,
        userBoardSeq: Int,
        userDestSeq: Int,
        coachFilter: String? = null,
        limit: Long = 60L
    ): Flow<List<CommunityPost>> = flow {
        val uid = requireUserId()
        val scope = if (!coachFilter.isNullOrBlank()) {
            AudienceScope.COACH.wireValue
        } else {
            AudienceScope.TRAIN_JOURNEY.wireValue
        }

        val legs = computeRouteLegs(userBoardSeq, userDestSeq)
        val legChunks = if (legs.isNotEmpty()) legs.chunked(30) else listOf(emptyList())

        val chunkFlows = legChunks.map { legChunk ->
            var query: Query = db.collection("posts")
                .whereEqualTo("audienceScope", scope)
                .whereEqualTo("audiencePartitionKey", trainKey)
            if (!coachFilter.isNullOrBlank()) {
                query = query.whereEqualTo("coach", coachFilter.trim().uppercase())
            }
            if (legChunk.isNotEmpty()) {
                query = query.whereArrayContainsAny("legIds", legChunk)
            }
            query = query
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limit)

            query.snapshots().map { snapshot ->
                snapshot.toObjects(
                    CommunityPost::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).filter { post -> post.overlapsSegment(userBoardSeq, userDestSeq) }
            }
        }

        emitAll(
            combine(chunkFlows) { lists ->
                lists.flatMap { it }
                    .distinctBy { it.id }
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }.catch { error ->
                val fsErr = error.unwrapFirestoreException()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "posts")
                }
                throw error
            }
        )
    }

    fun observeStationWideFeed(
        stationWideKey: String,
        limit: Long = 60L
    ): Flow<List<CommunityPost>> = flow {
        val uid = requireUserId()
        val query = db.collection("posts")
            .whereEqualTo("audienceScope", AudienceScope.STATION_WIDE.wireValue)
            .whereEqualTo("audiencePartitionKey", stationWideKey)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit)

        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CommunityPost::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = error.unwrapFirestoreException()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, "posts")
                    }
                    throw error
                }
        )
    }

    fun observePlatformFeed(
        platformKey: String,
        limit: Long = 60L
    ): Flow<List<CommunityPost>> = flow {
        val uid = requireUserId()
        val query = db.collection("posts")
            .whereEqualTo("audienceScope", AudienceScope.STATION_PLATFORM.wireValue)
            .whereEqualTo("audiencePartitionKey", platformKey)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit)

        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CommunityPost::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = error.unwrapFirestoreException()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, "posts")
                    }
                    throw error
                }
        )
    }

    fun observeTrainAtPlatformFeedForTrain(
        trainRunId: String,
        userBoardSeq: Int,
        userDestSeq: Int,
        limit: Long = 20L
    ): Flow<List<CommunityPost>> = flow {
        val uid = requireUserId()
        val query = db.collection("posts")
            .whereEqualTo("audienceScope", AudienceScope.TRAIN_AT_PLATFORM.wireValue)
            .whereEqualTo("trainRunId", trainRunId)
            .whereEqualTo("platformConfirmed", true)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit)

        emitAll(
            query.snapshots()
                .map { snapshot ->
                    val now = System.currentTimeMillis()
                    snapshot.toObjects(
                        CommunityPost::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                        .filter { !it.isExpired(now) && it.overlapsSegment(userBoardSeq, userDestSeq) }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = error.unwrapFirestoreException()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, "posts")
                    }
                    throw error
                }
        )
    }

    fun observeTrainAtPlatformFeedForPlatform(
        platformKey: String,
        limit: Long = 20L
    ): Flow<List<CommunityPost>> = flow {
        val uid = requireUserId()
        val query = db.collection("posts")
            .whereEqualTo("audienceScope", AudienceScope.TRAIN_AT_PLATFORM.wireValue)
            .whereEqualTo("platformKey", platformKey)
            .whereEqualTo("platformConfirmed", true)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit)

        emitAll(
            query.snapshots()
                .map { snapshot ->
                    val now = System.currentTimeMillis()
                    snapshot.toObjects(
                        CommunityPost::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                        .filter { !it.isExpired(now) }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = error.unwrapFirestoreException()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, "posts")
                    }
                    throw error
                }
        )
    }

    fun observeAuthorPosts(uid: String, limit: Long = 40L): Flow<List<CommunityPost>> = flow {
        val query = db.collection("posts")
            .whereEqualTo("authorId", uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit)

        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CommunityPost::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = error.unwrapFirestoreException()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, "posts")
                    }
                    throw error
                }
        )
    }

    suspend fun publishPost(post: CommunityPost): String {
        val uid = requireUserId()
        val estimatedMediaBytes = post.audioBase64.length +
            post.imagePayloads.sumOf { it.length } +
            post.authorPhotoUrl.length +
            post.textContent.length +
            post.transcript.length
        require(estimatedMediaBytes <= 850_000) {
            "Post media exceeds the 850 KB safe cloud limit. Remove a photo or record a shorter clip."
        }
        val postId = UUID.randomUUID().toString()
        val postRef = db.collection("posts").document(postId)
        val expiryMs = TimeUtils.expiryMillisForCategory(post.category)
        val expiresAt = post.expiresAt ?: Timestamp(Date(System.currentTimeMillis() + expiryMs))
        val normalizedPost = post.copy(
            authorId = uid,
            expiresAt = expiresAt,
            status = PostStatus.ACTIVE.wireValue,
            moderationStatus = "APPROVED",
            postVersion = 1L
        )

        try {
            postRef.set(normalizedPost.toCreateMap()).await()
            return postId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, postRef.path)
            throw e
        }
    }

    suspend fun deletePost(postId: String) {
        val uid = requireUserId()
        val postRef = db.collection("posts").document(postId)
        try {
            val snap = postRef.get().await()
            if (!snap.exists()) return
            if (snap.getString("authorId") != uid) {
                throw IllegalStateException("Only the post author can delete this post.")
            }
            val isRepost = snap.getBoolean("isRepost") == true
            val origPostId = snap.getString("repostedFromPostId").orEmpty()

            val userRef = db.collection("users").document(uid)
            db.runBatch { batch ->
                batch.delete(postRef)
                batch.delete(userRef.collection("savedPosts").document(postId))
                batch.delete(userRef.collection("likedPosts").document(postId))
            }.await()

            if (isRepost && origPostId.isNotBlank()) {
                runCatching {
                    val origRef = db.collection("posts").document(origPostId)
                    val repostIndexRef = origRef.collection("reposts").document(uid)
                    val shardRef = origRef.collection("repostShards").document(shardIndexFor(uid))
                    db.runTransaction { txn ->
                        val indexSnap = txn.get(repostIndexRef)
                        if (indexSnap.exists() && indexSnap.getString("repostId") == postId) {
                            val currentCount = txn.get(shardRef).getLong("count") ?: 0L
                            txn.delete(repostIndexRef)
                            txn.set(shardRef, mapOf("count" to (currentCount - 1L).coerceAtLeast(0L)))
                        }
                    }.await()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, postRef.path)
            throw e
        }
    }

    suspend fun getAccessiblePost(postId: String): CommunityPost? {
        requireUserId()
        val docRef = db.collection("posts").document(postId)
        return try {
            val snap = docRef.get().await()
            if (!snap.exists()) null
            else snap.toObject(CommunityPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            throw e
        }
    }

    suspend fun fetchAccessiblePostsByIds(postIds: List<String>): List<CommunityPost> = coroutineScope {
        if (postIds.isEmpty()) return@coroutineScope emptyList()
        requireUserId()
        postIds.distinct().take(40).map { id ->
            async {
                runCatching {
                    val snap = db.collection("posts").document(id).get().await()
                    if (snap.exists()) {
                        snap.toObject(CommunityPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }.getOrNull()
            }
        }.awaitAll().filterNotNull()
    }

    // --- Live Sharded Like System ---

    /**
     * Transactional, idempotent per-(postId, userId) like toggle writing ONLY to:
     * - /posts/{postId}/likes/{uid}
     * - /users/{uid}/likedPosts/{postId}
     * - /posts/{postId}/likeShards/{0..9}
     * Never writes to the hot /posts/{postId} document or stores all liker UIDs on it.
     */
    suspend fun toggleLike(
        postId: String,
        displayName: String,
        photoUrl: String,
        audiencePartitionKey: String
    ): Boolean {
        val uid = requireUserId()
        return lockFor("like_${postId}_$uid").withLock {
            val postRef = db.collection("posts").document(postId)
            val likeRef = postRef.collection("likes").document(uid)
            val likedEntryRef = db.collection("users").document(uid).collection("likedPosts").document(postId)
            val shardRef = postRef.collection("likeShards").document(shardIndexFor(uid))
            val safeName = displayName.trim().ifBlank { "Rail Passenger" }.take(80)

            try {
                db.runTransaction { txn ->
                    val existingLike = txn.get(likeRef)
                    val shardSnap = txn.get(shardRef)
                    val currentCount = shardSnap.getLong("count") ?: 0L

                    if (existingLike.exists()) {
                        txn.delete(likeRef)
                        txn.delete(likedEntryRef)
                        txn.set(shardRef, mapOf("count" to (currentCount - 1L).coerceAtLeast(0L)))
                        false
                    } else {
                        txn.set(
                            likeRef,
                            mapOf(
                                "postId" to postId,
                                "userId" to uid,
                                "displayName" to safeName,
                                "photoUrl" to photoUrl.take(180_000),
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                        txn.set(
                            likedEntryRef,
                            mapOf(
                                "userId" to uid,
                                "postId" to postId,
                                "audiencePartitionKey" to audiencePartitionKey,
                                "likedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        txn.set(shardRef, mapOf("count" to currentCount + 1L))
                        true
                    }
                }.await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, likeRef.path)
                throw e
            }
        }
    }

    fun observeUserLikedPosts(uid: String): Flow<List<LikedPostEntry>> = flow {
        val colRef = db.collection("users").document(uid).collection("likedPosts")
            .orderBy("likedAt", Query.Direction.DESCENDING)
            .limit(100)
        emitAll(
            colRef.snapshots()
                .map { snap ->
                    snap.toObjects(LikedPostEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.likedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = error.unwrapFirestoreException()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, "users/$uid/likedPosts")
                    }
                    throw error
                }
        )
    }

    suspend fun fetchPostLikesPage(
        postId: String,
        cursor: DocumentSnapshot? = null,
        pageSize: Int = 20
    ): PaginatedResult<PostLike> {
        requireUserId()
        val colRef = db.collection("posts").document(postId).collection("likes")
        var query = colRef
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(pageSize.toLong() + 1L)
        if (cursor != null) {
            query = query.startAfter(cursor)
        }
        return try {
            val snap = query.get().await()
            val docs = snap.documents
            val hasMore = docs.size > pageSize
            val pageDocs = if (hasMore) docs.take(pageSize) else docs
            val items = pageDocs.mapNotNull {
                it.toObject(PostLike::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            PaginatedResult(
                items = items,
                nextCursor = pageDocs.lastOrNull(),
                hasMore = hasMore
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, colRef.path)
            throw e
        }
    }

    suspend fun fetchPostEngagementCounters(postId: String): PostEngagementCounters = coroutineScope {
        requireUserId()
        val postRef = db.collection("posts").document(postId)
        val likeTask = async { runCatching { postRef.collection("likeShards").get().await() }.getOrNull() }
        val repostTask = async { runCatching { postRef.collection("repostShards").get().await() }.getOrNull() }
        val shareTask = async { runCatching { postRef.collection("shareShards").get().await() }.getOrNull() }

        val likeDocs = likeTask.await()?.documents.orEmpty()
        val repostDocs = repostTask.await()?.documents.orEmpty()
        val shareDocs = shareTask.await()?.documents.orEmpty()

        PostEngagementCounters(
            likes = likeDocs.sumOf { it.getLong("count") ?: 0L },
            reposts = repostDocs.sumOf { it.getLong("count") ?: 0L },
            shareInitiations = shareDocs.sumOf { it.getLong("initiations") ?: 0L },
            shareCopies = shareDocs.sumOf { it.getLong("copies") ?: 0L },
            shareLinkOpens = shareDocs.sumOf { it.getLong("linkOpens") ?: 0L }
        )
    }

    suspend fun fetchEngagementForPosts(postIds: List<String>): Map<String, PostEngagementCounters> = coroutineScope {
        if (postIds.isEmpty()) return@coroutineScope emptyMap()
        requireUserId()
        postIds.distinct().take(35).map { id ->
            async { id to runCatching { fetchPostEngagementCounters(id) }.getOrNull() }
        }.awaitAll().mapNotNull { (id, counters) -> counters?.let { id to it } }.toMap()
    }

    fun observePostEngagement(postId: String): Flow<PostEngagementCounters> = flow {
        val uid = requireUserId()
        val postRef = db.collection("posts").document(postId)
        emitAll(
            combine(
                postRef.collection("likeShards").snapshots()
                    .map<com.google.firebase.firestore.QuerySnapshot, com.google.firebase.firestore.QuerySnapshot?> { it }
                    .catch { if (auth.currentUser?.uid == uid) emit(null) else throw it },
                postRef.collection("repostShards").snapshots()
                    .map<com.google.firebase.firestore.QuerySnapshot, com.google.firebase.firestore.QuerySnapshot?> { it }
                    .catch { if (auth.currentUser?.uid == uid) emit(null) else throw it },
                postRef.collection("shareShards").snapshots()
                    .map<com.google.firebase.firestore.QuerySnapshot, com.google.firebase.firestore.QuerySnapshot?> { it }
                    .catch { if (auth.currentUser?.uid == uid) emit(null) else throw it }
            ) { likeSnap, repostSnap, shareSnap ->
                val shareDocs = shareSnap?.documents.orEmpty()
                PostEngagementCounters(
                    likes = likeSnap?.documents?.sumOf { it.getLong("count") ?: 0L } ?: 0L,
                    reposts = repostSnap?.documents?.sumOf { it.getLong("count") ?: 0L } ?: 0L,
                    shareInitiations = shareDocs.sumOf { it.getLong("initiations") ?: 0L },
                    shareCopies = shareDocs.sumOf { it.getLong("copies") ?: 0L },
                    shareLinkOpens = shareDocs.sumOf { it.getLong("linkOpens") ?: 0L }
                )
            }
        )
    }

    // --- Repost & Quote Repost System ---

    /**
     * Atomically creates a unique repost or quote repost preserving exact audience scope & partition.
     * References original media without duplicating audioBase64 or imagePayloads.
     */
    suspend fun createRepost(
        originalPost: CommunityPost,
        userDisplayName: String,
        userPhotoUrl: String,
        commentary: String = ""
    ): String {
        val uid = requireUserId()
        return lockFor("repost_${originalPost.id}_$uid").withLock {
            val origRef = db.collection("posts").document(originalPost.id)
            val repostIndexRef = origRef.collection("reposts").document(uid)
            val shardRef = origRef.collection("repostShards").document(shardIndexFor(uid))
            val newRepostId = UUID.randomUUID().toString()
            val newRepostRef = db.collection("posts").document(newRepostId)
            val safeName = userDisplayName.trim().ifBlank { "Rail Passenger" }.take(80)
            val mediaRefId = originalPost.mediaRefPostId.ifBlank { originalPost.id }

            val repostPost = originalPost.copy(
                id = "",
                authorId = uid,
                authorName = safeName,
                authorPhotoUrl = userPhotoUrl.take(180_000),
                audioBase64 = "",
                imagePayloads = emptyList(),
                likesCount = 0L,
                repliesCount = 0L,
                repostsCount = 0L,
                shareInitiationsCount = 0L,
                shareLinkOpensCount = 0L,
                confirmedActiveCount = 0L,
                confirmedResolvedCount = 0L,
                isRepost = true,
                repostedFromPostId = originalPost.id,
                repostedFromAuthorId = originalPost.authorId,
                repostedFromAuthorName = originalPost.authorName,
                repostedFromAuthorPhotoUrl = originalPost.authorPhotoUrl,
                repostedFromCreatedAt = originalPost.createdAt ?: Timestamp.now(),
                repostCommentary = commentary.trim().take(1000),
                mediaRefPostId = mediaRefId,
                postVersion = 1L,
                status = PostStatus.ACTIVE.wireValue,
                moderationStatus = "APPROVED",
                eventAt = originalPost.eventAt ?: Timestamp.now(),
                expiresAt = originalPost.expiresAt ?: Timestamp(Date(System.currentTimeMillis() + TimeUtils.expiryMillisForCategory(originalPost.category)))
            )

            try {
                val createdId = db.runTransaction { txn ->
                    val existingIndex = txn.get(repostIndexRef)
                    if (existingIndex.exists()) {
                        return@runTransaction existingIndex.getString("repostId") ?: newRepostId
                    }
                    val shardSnap = txn.get(shardRef)
                    val currentCount = shardSnap.getLong("count") ?: 0L

                    txn.set(newRepostRef, repostPost.toCreateMap())
                    txn.set(
                        repostIndexRef,
                        mapOf(
                            "repostId" to newRepostId,
                            "originalPostId" to originalPost.id,
                            "userId" to uid,
                            "commentary" to commentary.trim().take(1000),
                            "audiencePartitionKey" to originalPost.audiencePartitionKey,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    txn.set(shardRef, mapOf("count" to currentCount + 1L))
                    newRepostId
                }.await()
                createdId
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.CREATE, newRepostRef.path)
                throw e
            }
        }
    }

    suspend fun removeRepost(originalPostId: String): Boolean {
        val uid = requireUserId()
        return lockFor("repost_${originalPostId}_$uid").withLock {
            val origRef = db.collection("posts").document(originalPostId)
            val repostIndexRef = origRef.collection("reposts").document(uid)
            val shardRef = origRef.collection("repostShards").document(shardIndexFor(uid))

            try {
                db.runTransaction { txn ->
                    val indexSnap = txn.get(repostIndexRef)
                    if (!indexSnap.exists()) return@runTransaction false
                    val repostId = indexSnap.getString("repostId").orEmpty()
                    val shardSnap = txn.get(shardRef)
                    val currentCount = shardSnap.getLong("count") ?: 0L

                    txn.delete(repostIndexRef)
                    if (repostId.isNotBlank()) {
                        txn.delete(db.collection("posts").document(repostId))
                    }
                    txn.set(shardRef, mapOf("count" to (currentCount - 1L).coerceAtLeast(0L)))
                    true
                }.await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.DELETE, repostIndexRef.path)
                throw e
            }
        }
    }

    suspend fun fetchUserRepostedOriginalIds(postIds: List<String>): Set<String> = coroutineScope {
        val uid = requireUserId()
        if (postIds.isEmpty()) return@coroutineScope emptySet()
        postIds.distinct().take(35).map { id ->
            async {
                runCatching {
                    val snap = db.collection("posts").document(id).collection("reposts").document(uid).get().await()
                    if (snap.exists()) id else null
                }.getOrNull()
            }
        }.awaitAll().filterNotNull().toSet()
    }

    // --- Controlled Share Tracking ---

    suspend fun recordShareEvent(
        postId: String,
        audiencePartitionKey: String,
        actionType: ShareActionType,
        idempotencyKey: String = UUID.randomUUID().toString()
    ) {
        val uid = requireUserId()
        val safeId = idempotencyKey.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(100)
        val postRef = db.collection("posts").document(postId)
        val shareRef = postRef.collection("shares").document(safeId)
        val shardRef = postRef.collection("shareShards").document(shardIndexFor(safeId))

        try {
            db.runTransaction { txn ->
                if (txn.get(shareRef).exists()) return@runTransaction
                val shardSnap = txn.get(shardRef)
                val initCount = shardSnap.getLong("initiations") ?: 0L
                val copyCount = shardSnap.getLong("copies") ?: 0L
                val openCount = shardSnap.getLong("linkOpens") ?: 0L

                txn.set(
                    shareRef,
                    mapOf(
                        "shareId" to safeId,
                        "postId" to postId,
                        "userId" to uid,
                        "actionType" to actionType.wireValue,
                        "audiencePartitionKey" to audiencePartitionKey,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                val updatedShard = when (actionType) {
                    ShareActionType.SHARE_INITIATED -> mapOf(
                        "initiations" to initCount + 1L,
                        "copies" to copyCount,
                        "linkOpens" to openCount
                    )
                    ShareActionType.LINK_COPIED -> mapOf(
                        "initiations" to initCount,
                        "copies" to copyCount + 1L,
                        "linkOpens" to openCount
                    )
                    ShareActionType.SHARE_LINK_OPENED -> mapOf(
                        "initiations" to initCount,
                        "copies" to copyCount,
                        "linkOpens" to openCount + 1L
                    )
                }
                txn.set(shardRef, updatedShard)
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, shareRef.path)
        }
    }

    // --- Threaded Replies (Text & Voice) ---

    fun observeReplies(postId: String): Flow<List<PostReply>> = flow {
        val uid = requireUserId()
        val colRef = db.collection("posts").document(postId).collection("replies")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limit(120)
        emitAll(
            colRef.snapshots()
                .map { snap ->
                    snap.toObjects(PostReply::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = error.unwrapFirestoreException()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, "posts/$postId/replies")
                    }
                    throw error
                }
        )
    }

    suspend fun fetchUserLikedReplyIds(postId: String, replyIds: List<String>): Set<String> = coroutineScope {
        val uid = requireUserId()
        if (replyIds.isEmpty()) return@coroutineScope emptySet()
        replyIds.distinct().take(50).map { rid ->
            async {
                runCatching {
                    val snap = db.collection("posts").document(postId)
                        .collection("replies").document(rid)
                        .collection("likes").document(uid).get().await()
                    if (snap.exists()) rid else null
                }.getOrNull()
            }
        }.awaitAll().filterNotNull().toSet()
    }

    suspend fun fetchReplyPreviewsForPosts(
        postIds: List<String>,
        perPostLimit: Long = 3L
    ): Map<String, List<PostReply>> = coroutineScope {
        if (postIds.isEmpty()) return@coroutineScope emptyMap()
        requireUserId()
        postIds.distinct().take(35).map { pid ->
            async {
                val list = runCatching {
                    db.collection("posts").document(pid).collection("replies")
                        .orderBy("createdAt", Query.Direction.ASCENDING)
                        .limit(perPostLimit)
                        .get()
                        .await()
                        .toObjects(PostReply::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }.getOrDefault(emptyList())
                pid to list
            }
        }.awaitAll().toMap()
    }

    suspend fun addReply(
        postId: String,
        authorName: String,
        authorPhotoUrl: String,
        textContent: String,
        transcript: String = "",
        audioBase64: String = "",
        audioDurationMs: Long = 0L,
        imagePayloads: List<String> = emptyList(),
        parentReplyId: String = "",
        postAuthorId: String? = null,
        audiencePartitionKey: String = "",
        idempotencyReplyId: String = UUID.randomUUID().toString()
    ): String {
        val uid = requireUserId()
        val safeImages = imagePayloads.take(3)
        val estimatedReplySize = authorPhotoUrl.length +
            audioBase64.length +
            safeImages.sumOf { it.length } +
            textContent.length +
            transcript.length
        require(estimatedReplySize <= 650_000) {
            "Reply media exceeds safe upload limit. Remove an image or shorten the voice clip."
        }
        val postRef = db.collection("posts").document(postId)
        val replyRef = postRef.collection("replies").document(idempotencyReplyId)

        val replyPayload = mutableMapOf<String, Any>(
            "postId" to postId,
            "parentReplyId" to parentReplyId.take(128),
            "authorId" to uid,
            "authorName" to authorName.ifBlank { "Passenger" }.take(80),
            "authorPhotoUrl" to authorPhotoUrl.take(180_000),
            "textContent" to textContent.take(4000),
            "transcript" to transcript.take(2000),
            "audioDurationMs" to audioDurationMs,
            "likesCount" to 0L,
            "createdAt" to FieldValue.serverTimestamp()
        )
        if (audioBase64.isNotBlank()) {
            replyPayload["audioBase64"] = audioBase64
        }
        if (safeImages.isNotEmpty()) {
            replyPayload["imagePayloads"] = safeImages
        }

        try {
            db.runTransaction { txn ->
                if (txn.get(replyRef).exists()) return@runTransaction idempotencyReplyId
                val postSnap = txn.get(postRef)
                val currentReplies = postSnap.getLong("repliesCount") ?: 0L
                txn.set(replyRef, replyPayload)
                txn.update(
                    postRef,
                    mapOf(
                        "repliesCount" to currentReplies + 1L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                idempotencyReplyId
            }.await()
            return idempotencyReplyId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, replyRef.path)
            throw e
        }
    }

    suspend fun toggleReplyLike(postId: String, replyId: String): Boolean {
        val uid = requireUserId()
        return lockFor("reply_like_${postId}_${replyId}_$uid").withLock {
            val replyRef = db.collection("posts").document(postId).collection("replies").document(replyId)
            val likeRef = replyRef.collection("likes").document(uid)
            try {
                db.runTransaction { txn ->
                    val existing = txn.get(likeRef)
                    val replySnap = txn.get(replyRef)
                    val currentCount = replySnap.getLong("likesCount") ?: 0L
                    if (existing.exists()) {
                        txn.delete(likeRef)
                        txn.update(replyRef, "likesCount", (currentCount - 1L).coerceAtLeast(0L))
                        false
                    } else {
                        txn.set(
                            likeRef,
                            mapOf(
                                "userId" to uid,
                                "replyId" to replyId,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                        txn.update(replyRef, "likesCount", currentCount + 1L)
                        true
                    }
                }.await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, likeRef.path)
                throw e
            }
        }
    }

    suspend fun deleteReply(postId: String, replyId: String) {
        val uid = requireUserId()
        val postRef = db.collection("posts").document(postId)
        val replyRef = postRef.collection("replies").document(replyId)
        try {
            db.runTransaction { txn ->
                val replySnap = txn.get(replyRef)
                if (!replySnap.exists()) return@runTransaction
                if (replySnap.getString("authorId") != uid) {
                    throw IllegalStateException("Only the reply author can delete this reply.")
                }
                val postSnap = txn.get(postRef)
                val currentReplies = postSnap.getLong("repliesCount") ?: 0L
                txn.delete(replyRef)
                txn.update(
                    postRef,
                    mapOf(
                        "repliesCount" to (currentReplies - 1L).coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, replyRef.path)
            throw e
        }
    }

    suspend fun fetchUserRepliesAcrossPosts(uid: String, candidatePostIds: List<String>): List<PostReply> = coroutineScope {
        if (candidatePostIds.isEmpty()) return@coroutineScope emptyList()
        requireUserId()
        candidatePostIds.distinct().take(120).chunked(30).flatMap { batch ->
            batch.map { pid ->
                async {
                    runCatching {
                        db.collection("posts").document(pid).collection("replies")
                            .whereEqualTo("authorId", uid)
                            .limit(20)
                            .get()
                            .await()
                            .toObjects(PostReply::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }.distinctBy { "${it.postId}_${it.id}" }
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
    }

    // --- Legacy & Confirmation Helpers ---

    suspend fun submitConfirmation(postId: String, vote: String) {
        val uid = requireUserId()
        require(vote == "STILL_ACTIVE" || vote == "RESOLVED")
        val postRef = db.collection("posts").document(postId)
        val confirmRef = postRef.collection("confirmations").document(uid)

        try {
            val prev = confirmRef.get().await()
            if (prev.exists() && prev.getString("vote") == vote) return

            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (vote == "STILL_ACTIVE") {
                updates["confirmedActiveCount"] = FieldValue.increment(1L)
                if (prev.exists() && prev.getString("vote") == "RESOLVED") {
                    updates["confirmedResolvedCount"] = FieldValue.increment(-1L)
                }
            } else {
                updates["confirmedResolvedCount"] = FieldValue.increment(1L)
                if (prev.exists() && prev.getString("vote") == "STILL_ACTIVE") {
                    updates["confirmedActiveCount"] = FieldValue.increment(-1L)
                }
            }

            db.runBatch { batch ->
                batch.set(
                    confirmRef,
                    mapOf(
                        "userId" to uid,
                        "postId" to postId,
                        "vote" to vote,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(postRef, updates)
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, confirmRef.path)
            throw e
        }
    }

    suspend fun toggleSavePost(postId: String, audiencePartitionKey: String): Boolean {
        val uid = requireUserId()
        val userRef = db.collection("users").document(uid)
        val saveRef = userRef.collection("savedPosts").document(postId)
        val publicRef = db.collection("publicProfiles").document(uid)
        return try {
            val existing = saveRef.get().await()
            val savedNow = if (existing.exists()) {
                saveRef.delete().await()
                false
            } else {
                saveRef.set(
                    mapOf(
                        "userId" to uid,
                        "postId" to postId,
                        "audiencePartitionKey" to audiencePartitionKey,
                        "savedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                true
            }
            runCatching {
                val userSnap = userRef.get().await()
                val isPrivate = userSnap.getBoolean("savedPostsPrivate") ?: true
                if (!isPrivate) {
                    val arrayOp = if (savedNow) FieldValue.arrayUnion(postId) else FieldValue.arrayRemove(postId)
                    publicRef.set(
                        mapOf(
                            "savedPostsPrivate" to false,
                            "publicSavedPostIds" to arrayOp,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).await()
                }
            }
            savedNow
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, saveRef.path)
            throw e
        }
    }

    fun observeSavedPosts(uid: String): Flow<List<SavedPost>> = flow {
        val colRef = db.collection("users").document(uid).collection("savedPosts")
            .orderBy("savedAt", Query.Direction.DESCENDING)
            .limit(100)
        emitAll(
            colRef.snapshots()
                .map { snap -> snap.toObjects(SavedPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = error.unwrapFirestoreException()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, "users/$uid/savedPosts")
                    }
                    throw error
                }
        )
    }

    // --- Versioned On-Demand Translation Caching ---

    suspend fun getCachedTranslation(
        postId: String,
        targetLangCode: String,
        postVersion: Long = 1L,
        providerVersion: String = TranslationCapabilityRegistry.currentCapability().providerVersion
    ): PostTranslation? {
        requireUserId()
        val docKey = TranslationCapabilityRegistry.buildDocKey(postVersion, targetLangCode, providerVersion)
        val docRef = db.collection("posts").document(postId)
            .collection("translations").document(docKey)
        return try {
            val snap = docRef.get().await()
            if (snap.exists()) snap.toObject(PostTranslation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            null
        }
    }

    suspend fun saveCachedTranslation(
        postId: String,
        sourceLanguage: String,
        targetLangCode: String,
        translatedText: String,
        postVersion: Long = 1L,
        providerVersion: String = TranslationCapabilityRegistry.currentCapability().providerVersion,
        translatedAudioRef: String = ""
    ) {
        requireUserId()
        val docKey = TranslationCapabilityRegistry.buildDocKey(postVersion, targetLangCode, providerVersion)
        val docRef = db.collection("posts").document(postId)
            .collection("translations").document(docKey)
        try {
            docRef.set(
                mapOf(
                    "postId" to postId,
                    "postVersion" to postVersion,
                    "sourceLanguage" to sourceLanguage.take(64),
                    "targetLanguage" to targetLangCode,
                    "translatedText" to translatedText.take(5000),
                    "translatedAudioRef" to translatedAudioRef.take(256),
                    "providerVersion" to providerVersion.take(64),
                    "machineGenerated" to true,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
        }
    }

    // --- Moderation & Blocking ---

    suspend fun submitReport(postId: String, reason: String) {
        val uid = requireUserId()
        val reportId = UUID.randomUUID().toString()
        val reportRef = db.collection("reports").document(reportId)
        try {
            reportRef.set(
                mapOf(
                    "reporterId" to uid,
                    "postId" to postId,
                    "reason" to reason.trim().ifBlank { "Inappropriate content" }.take(500),
                    "reviewStatus" to "PENDING",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, reportRef.path)
            throw e
        }
    }

    suspend fun blockUser(blockedUid: String) {
        val uid = requireUserId()
        if (blockedUid == uid) return
        val userRef = db.collection("users").document(uid)
        try {
            userRef.update(
                mapOf(
                    "blockedUserIds" to FieldValue.arrayUnion(blockedUid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            throw e
        }
    }

    // --- Privacy-Safe Notifications ---

    fun observeNotifications(uid: String): Flow<List<UserNotification>> = flow {
        val colRef = db.collection("users").document(uid).collection("notifications")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(50)
        emitAll(
            colRef.snapshots()
                .map { snap ->
                    snap.toObjects(UserNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = error.unwrapFirestoreException()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, "users/$uid/notifications")
                    }
                    throw error
                }
        )
    }

    suspend fun createPrivacySafeNotification(
        recipientId: String,
        actorId: String = "",
        postId: String,
        audiencePartitionKey: String,
        eventType: String,
        summaryTitle: String
    ) {
        val uid = requireUserId()
        if (recipientId != uid) return
        val notifId = UUID.randomUUID().toString()
        val notifRef = db.collection("users").document(uid).collection("notifications").document(notifId)
        try {
            notifRef.set(
                mapOf(
                    "recipientId" to uid,
                    "actorId" to actorId,
                    "postId" to postId,
                    "audiencePartitionKey" to audiencePartitionKey,
                    "eventType" to eventType.take(40),
                    "summaryTitle" to summaryTitle.take(140),
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, notifRef.path)
        }
    }

    suspend fun markNotificationRead(notificationId: String) {
        val uid = requireUserId()
        val notifRef = db.collection("users").document(uid).collection("notifications").document(notificationId)
        try {
            notifRef.update(
                mapOf(
                    "read" to true,
                    "readAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, notifRef.path)
        }
    }

    suspend fun observeUserJourneys(uid: String): List<JourneyCheckIn> {
        val query = db.collection("journeys")
            .whereEqualTo("userId", uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(25)
        return try {
            query.get().await()
                .toObjects(JourneyCheckIn::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "journeys")
            emptyList()
        }
    }

    suspend fun deleteUserDocuments(uid: String) {
        try {
            db.runBatch { batch ->
                batch.delete(db.collection("users").document(uid))
                batch.delete(db.collection("publicProfiles").document(uid))
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid")
            throw e
        }
    }

    companion object {
        const val SHARD_COUNT = 10
    }
}
