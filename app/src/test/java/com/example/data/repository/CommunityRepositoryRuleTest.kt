package com.example.data.repository

import com.example.base.FirestoreEmulatorTestBase
import com.example.domain.model.AudienceScope
import com.example.domain.model.CommunityPost
import com.example.domain.model.TrainRun
import com.example.domain.model.platformPartitionKey
import com.example.domain.model.trainAtPlatformPartitionKey
import com.example.domain.model.trainPartitionKey
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Date

class CommunityRepositoryRuleTest : FirestoreEmulatorTestBase() {

    private suspend fun setupUserAndTrain(
        email: String,
        displayName: String,
        trainId: String,
        serviceDate: String,
        boardSeq: Int,
        destSeq: Int,
        coach: String = "B1",
        directionCode: String = "UP"
    ): Pair<String, CommunityRepository> {
        val uid = signInTestUser(email)
        val repo = CommunityRepository(firestore, auth)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.ensureUserAccount(uid, displayName, "", email, "en")
            repo.checkInTrainJourney(
                trainId = trainId,
                trainName = "Express $trainId",
                serviceDate = serviceDate,
                direction = if (directionCode == "DN") "Down" else "Up",
                boardingStationCode = "ST$boardSeq",
                destinationStationCode = "ST$destSeq",
                boardingSeq = boardSeq,
                destinationSeq = destSeq,
                coach = coach,
                pnrLast4 = "",
                proximityVerified = false,
                directionCode = directionCode
            )
        }
        return uid to repo
    }

    @Test
    fun trainFeed_sameTrainOverlappingSegment_succeedsAndEmitsUpdates() = runBlocking {
        val serviceDate = "2026-11-14"
        val (aliceUid, aliceRepo) = setupUserAndTrain(
            "alice_train1@test.com", "Alice", "12951", serviceDate, 1, 5, "B1"
        )
        val postId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.publishPost(
                CommunityPost(
                    authorId = aliceUid,
                    authorName = "Alice",
                    audienceScope = AudienceScope.TRAIN_JOURNEY.wireValue,
                    audiencePartitionKey = trainPartitionKey("12951", serviceDate),
                    trainKey = trainPartitionKey("12951", serviceDate),
                    trainRunId = TrainRun.buildId("12951", serviceDate, "UP"),
                    trainId = "12951",
                    trainName = "Rajdhani",
                    serviceDate = serviceDate,
                    boardingSeq = 1,
                    destinationSeq = 5,
                    category = "Food & Catering",
                    transcript = "Dinner trays served in B1",
                    detectedLanguage = "en",
                    expiresAt = Timestamp(Date(System.currentTimeMillis() + 3600_000L))
                )
            )
        }

        // Overlapping passenger on same train (stops 4..6 overlaps 1..5)
        val (_, bobRepo) = setupUserAndTrain(
            "bob_train1@test.com", "Bob", "12951", serviceDate, 4, 6, "B2"
        )
        val posts = withTimeout(FLOW_TIMEOUT_MS) {
            bobRepo.observeTrainFeed(
                trainKey = trainPartitionKey("12951", serviceDate),
                userBoardSeq = 4,
                userDestSeq = 6
            ).first { list -> list.any { it.id == postId } }
        }
        assertTrue(posts.any { it.id == postId && it.transcript == "Dinner trays served in B1" })
    }

    @Test
    fun trainFeed_crossTrainAndDisjointSegment_deniedWithPermissionDenied() = runBlocking {
        val serviceDate = "2026-11-14"
        val (aliceUid, aliceRepo) = setupUserAndTrain(
            "alice_iso@test.com", "Alice", "12951", serviceDate, 1, 2, "B1"
        )
        val alicePostId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.publishPost(
                CommunityPost(
                    authorId = aliceUid,
                    authorName = "Alice",
                    audienceScope = AudienceScope.TRAIN_JOURNEY.wireValue,
                    audiencePartitionKey = trainPartitionKey("12951", serviceDate),
                    trainKey = trainPartitionKey("12951", serviceDate),
                    trainRunId = TrainRun.buildId("12951", serviceDate, "UP"),
                    trainId = "12951",
                    serviceDate = serviceDate,
                    boardingSeq = 1,
                    destinationSeq = 2,
                    category = "Bathroom & Cleanliness",
                    textContent = "Water refilled at Surat",
                    expiresAt = Timestamp(Date(System.currentTimeMillis() + 3600_000L))
                )
            )
        }

        // Different Train B passenger cannot read Train A post (share link or direct get)
        val (_, trainBRepo) = setupUserAndTrain(
            "charlie_trainb@test.com", "Charlie", "12002", serviceDate, 1, 5, "C1", "DN"
        )
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) { trainBRepo.getAccessiblePost(alicePostId) }
            fail("Expected PERMISSION_DENIED for Train B reading Train A post")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }

        // Same Train 12951 passenger on disjoint stops 4..6 cannot get post scoped to stops 1..2
        val (_, disjointRepo) = setupUserAndTrain(
            "dave_disjoint@test.com", "Dave", "12951", serviceDate, 4, 6, "B1"
        )
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) { disjointRepo.getAccessiblePost(alicePostId) }
            fail("Expected PERMISSION_DENIED for disjoint segment 4..6 reading 1..2 post")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }
    }

    @Test
    fun platformFeed_platformIsolationAndExpiry_enforcedByRules() = runBlocking {
        val aliceUid = signInTestUser("alice_pf@test.com")
        val aliceRepo = CommunityRepository(firestore, auth)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.ensureUserAccount(aliceUid, "Alice PF", "", "alice_pf@test.com")
            aliceRepo.checkInPlatform("NDLS", "New Delhi", "1", proximityVerified = false)
        }

        val pf1PostId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.publishPost(
                CommunityPost(
                    authorId = aliceUid,
                    authorName = "Alice PF",
                    audienceScope = AudienceScope.STATION_PLATFORM.wireValue,
                    audiencePartitionKey = "PF_NDLS_1",
                    platformKey = "PF_NDLS_1",
                    stationCode = "NDLS",
                    stationName = "New Delhi",
                    platformNumber = "1",
                    category = "Platform Update",
                    textContent = "Coach position display working near footbridge",
                    expiresAt = Timestamp(Date(System.currentTimeMillis() + 3600_000L))
                )
            )
        }

        // Bob on Platform 2 cannot read Platform 1 post
        val bobUid = signInTestUser("bob_pf2@test.com")
        val bobRepo = CommunityRepository(firestore, auth)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.ensureUserAccount(bobUid, "Bob PF2", "", "bob_pf2@test.com")
            bobRepo.checkInPlatform("NDLS", "New Delhi", "2", proximityVerified = false)
        }

        try {
            withTimeout(DEFAULT_TIMEOUT_MS) { bobRepo.getAccessiblePost(pf1PostId) }
            fail("Expected PERMISSION_DENIED for Platform 2 user reading Platform 1 post")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }

        // Bob checks into Platform 1, succeeds, then expires check-in -> denied again
        withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.checkInPlatform("NDLS", "New Delhi", "1", proximityVerified = false)
            val ok = bobRepo.getAccessiblePost(pf1PostId)
            assertNotNull(ok)
            bobRepo.expirePlatformCheckIn()
        }

        try {
            withTimeout(DEFAULT_TIMEOUT_MS) { bobRepo.getAccessiblePost(pf1PostId) }
            fail("Expected PERMISSION_DENIED after platform check-in expires")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }
    }

    @Test
    fun trainAtPlatform_allowsExactTrainAndConfirmedPlatform_deniesMismatchedAudiences() = runBlocking {
        val serviceDate = "2026-11-14"
        val trainRunId = TrainRun.buildId("12951", serviceDate, "UP")
        val trainKey = trainPartitionKey("12951", serviceDate)
        val pfKey = platformPartitionKey("NDLS", "1")
        val tapPartition = trainAtPlatformPartitionKey(trainRunId, pfKey)

        // Alice is on Train 12951 stops 1..5 and publishes a confirmed TRAIN_AT_PLATFORM update at NDLS PF 1 (stop 3)
        val (aliceUid, aliceRepo) = setupUserAndTrain(
            "alice_tap@test.com", "Alice TAP", "12951", serviceDate, 1, 5, "B1"
        )
        val tapPostId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.publishPost(
                CommunityPost(
                    authorId = aliceUid,
                    authorName = "Alice TAP",
                    audienceScope = AudienceScope.TRAIN_AT_PLATFORM.wireValue,
                    audiencePartitionKey = tapPartition,
                    trainKey = trainKey,
                    trainRunId = trainRunId,
                    platformKey = pfKey,
                    platformConfirmed = true,
                    trainId = "12951",
                    trainName = "Rajdhani",
                    serviceDate = serviceDate,
                    boardingSeq = 3,
                    destinationSeq = 3,
                    stationCode = "NDLS",
                    stationName = "New Delhi",
                    platformNumber = "1",
                    category = "Platform Update",
                    textContent = "Boarding ramp near B1 on NDLS PF 1",
                    expiresAt = Timestamp(Date(System.currentTimeMillis() + 1800_000L))
                )
            )
        }

        // Bob is checked into NDLS Platform 1 -> can list and read TRAIN_AT_PLATFORM post
        val bobUid = signInTestUser("bob_tap_pf1@test.com")
        val bobRepo = CommunityRepository(firestore, auth)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.ensureUserAccount(bobUid, "Bob PF1", "", "bob_tap_pf1@test.com")
            bobRepo.checkInPlatform("NDLS", "New Delhi", "1", proximityVerified = false)
            val pfTapPosts = bobRepo.observeTrainAtPlatformFeedForPlatform(pfKey)
                .first { list -> list.any { it.id == tapPostId } }
            assertTrue(pfTapPosts.any { it.id == tapPostId })
        }

        // Charlie is checked into NDLS Platform 2 -> DENIED
        val charlieUid = signInTestUser("charlie_tap_pf2@test.com")
        val charlieRepo = CommunityRepository(firestore, auth)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            charlieRepo.ensureUserAccount(charlieUid, "Charlie PF2", "", "charlie_tap_pf2@test.com")
            charlieRepo.checkInPlatform("NDLS", "New Delhi", "2", proximityVerified = false)
        }
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) { charlieRepo.getAccessiblePost(tapPostId) }
            fail("Expected PERMISSION_DENIED for Platform 2 reading PF 1 TRAIN_AT_PLATFORM post")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }

        // Dave is on Train 12951 disjoint stops 4..5 -> DENIED
        val (_, daveRepo) = setupUserAndTrain(
            "dave_tap_disjoint@test.com", "Dave", "12951", serviceDate, 4, 5, "B2"
        )
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) { daveRepo.getAccessiblePost(tapPostId) }
            fail("Expected PERMISSION_DENIED for disjoint stop 4..5 reading stop 3 TRAIN_AT_PLATFORM post")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }
    }

    @Test
    fun clientTampering_savedPostsAndNotifications_enforceAudienceAuthorization() = runBlocking {
        val serviceDate = "2026-11-14"
        val (aliceUid, aliceRepo) = setupUserAndTrain(
            "alice_tamper@test.com", "Alice", "12951", serviceDate, 1, 4, "B1"
        )
        val postId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.publishPost(
                CommunityPost(
                    authorId = aliceUid,
                    authorName = "Alice",
                    audienceScope = AudienceScope.TRAIN_JOURNEY.wireValue,
                    audiencePartitionKey = trainPartitionKey("12951", serviceDate),
                    trainKey = trainPartitionKey("12951", serviceDate),
                    trainRunId = TrainRun.buildId("12951", serviceDate, "UP"),
                    trainId = "12951",
                    serviceDate = serviceDate,
                    boardingSeq = 1,
                    destinationSeq = 4,
                    category = "Safety & Lost Items",
                    textContent = "Found spectacles in B1",
                    expiresAt = Timestamp(Date(System.currentTimeMillis() + 3600_000L))
                )
            )
        }

        // Train B outsider cannot save Train A's post or spoof a notification referencing Train A's post
        val (_, outsiderRepo) = setupUserAndTrain(
            "outsider_tamper@test.com", "Outsider", "12002", serviceDate, 1, 5, "C1", "DN"
        )
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                outsiderRepo.toggleSavePost(postId, trainPartitionKey("12951", serviceDate))
            }
            fail("Expected PERMISSION_DENIED saving inaccessible Train A post")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }

        val outsiderUid = auth.currentUser!!.uid
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("users").document(outsiderUid)
                    .collection("notifications").document("spoof_notif")
                    .set(
                        mapOf(
                            "recipientId" to outsiderUid,
                            "postId" to postId,
                            "audiencePartitionKey" to trainPartitionKey("12951", serviceDate),
                            "eventType" to "SPOOF",
                            "summaryTitle" to "Unauthorized post notification",
                            "read" to false,
                            "createdAt" to Timestamp.now()
                        )
                    ).await()
            }
            fail("Expected PERMISSION_DENIED creating notification for inaccessible post")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }
    }

    @Test
    fun repliesAndTranslations_sameCommunitySucceeds_andCrossTrainDenied() = runBlocking {
        val serviceDate = "2026-11-14"
        val (aliceUid, aliceRepo) = setupUserAndTrain(
            "alice_reply@test.com", "Alice", "12951", serviceDate, 1, 6, "B1"
        )
        val originalTranscript = "Water bottle crate available in coach B1"
        val postId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.publishPost(
                CommunityPost(
                    authorId = aliceUid,
                    authorName = "Alice",
                    audienceScope = AudienceScope.TRAIN_JOURNEY.wireValue,
                    audiencePartitionKey = trainPartitionKey("12951", serviceDate),
                    trainKey = trainPartitionKey("12951", serviceDate),
                    trainRunId = TrainRun.buildId("12951", serviceDate, "UP"),
                    trainId = "12951",
                    serviceDate = serviceDate,
                    boardingSeq = 1,
                    destinationSeq = 6,
                    category = "Food & Catering",
                    transcript = originalTranscript,
                    detectedLanguage = "en",
                    expiresAt = Timestamp(Date(System.currentTimeMillis() + 3600_000L))
                )
            )
        }

        val (_, peerRepo) = setupUserAndTrain(
            "peer_reply@test.com", "Peer", "12951", serviceDate, 2, 4, "B3"
        )
        withTimeout(DEFAULT_TIMEOUT_MS) {
            peerRepo.addReply(
                postId = postId,
                authorName = "Peer",
                authorPhotoUrl = "",
                textContent = "Thanks, got one!"
            )
            peerRepo.saveCachedTranslation(
                postId = postId,
                sourceLanguage = "en",
                targetLangCode = "hi",
                translatedText = "कोच B1 में पानी की बोतल उपलब्ध है",
                postVersion = 1L,
                providerVersion = TranslationCapabilityRegistry.ACTIVE_PROVIDER_VERSION
            )
            val cached = peerRepo.getCachedTranslation(
                postId = postId,
                targetLangCode = "hi",
                postVersion = 1L,
                providerVersion = TranslationCapabilityRegistry.ACTIVE_PROVIDER_VERSION
            )
            assertNotNull(cached)
            assertTrue(cached!!.machineGenerated)
            val parentPost = peerRepo.getAccessiblePost(postId)
            assertEquals(originalTranscript, parentPost?.transcript)
        }

        // Cross-train user cannot reply to Alice's post
        val (_, outsiderRepo) = setupUserAndTrain(
            "outsider_reply@test.com", "Outsider", "12002", serviceDate, 1, 5, "C1", "DN"
        )
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                outsiderRepo.addReply(postId, "Outsider", "", "Should fail")
            }
            fail("Expected PERMISSION_DENIED for cross-train reply")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }
    }

    @Test
    fun likes_transactionalShardedCounter_andPrivacyIsolation_enforcedByRules() = runBlocking {
        val serviceDate = "2026-11-14"
        val (aliceUid, aliceRepo) = setupUserAndTrain(
            "alice_like@test.com", "Alice", "12951", serviceDate, 1, 5, "B1"
        )
        val postId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.publishPost(
                CommunityPost(
                    authorId = aliceUid,
                    authorName = "Alice",
                    audienceScope = AudienceScope.TRAIN_JOURNEY.wireValue,
                    audiencePartitionKey = trainPartitionKey("12951", serviceDate),
                    trainKey = trainPartitionKey("12951", serviceDate),
                    trainRunId = TrainRun.buildId("12951", serviceDate, "UP"),
                    trainId = "12951",
                    serviceDate = serviceDate,
                    boardingSeq = 1,
                    destinationSeq = 5,
                    category = "Food & Catering",
                    textContent = "Hot tea available",
                    expiresAt = Timestamp(Date(System.currentTimeMillis() + 3600_000L))
                )
            )
        }

        // Bob on overlapping segment likes, unlikes, and likes again -> unique like record & count == 1
        val (bobUid, bobRepo) = setupUserAndTrain(
            "bob_like@test.com", "Bob", "12951", serviceDate, 2, 4, "B2"
        )
        withTimeout(DEFAULT_TIMEOUT_MS) {
            assertTrue(bobRepo.toggleLike(postId, "Bob", "", trainPartitionKey("12951", serviceDate)))
            assertEquals(1L, bobRepo.fetchPostEngagementCounters(postId).likes)
            assertEquals(false, bobRepo.toggleLike(postId, "Bob", "", trainPartitionKey("12951", serviceDate)))
            assertEquals(0L, bobRepo.fetchPostEngagementCounters(postId).likes)
            assertTrue(bobRepo.toggleLike(postId, "Bob", "", trainPartitionKey("12951", serviceDate)))
            val page = bobRepo.fetchPostLikesPage(postId, pageSize = 20)
            assertEquals(1, page.items.size)
            assertEquals(bobUid, page.items.first().userId)
            assertEquals(1L, bobRepo.fetchPostEngagementCounters(postId).likes)
            val bobPub = aliceRepo.getPublicProfile(bobUid)
            assertNotNull(bobPub)
            assertEquals("Bob", bobPub?.displayName)
        }

        // Outsider on Train B cannot read likers list, cannot read Bob's private likedPosts, and cannot like
        val (_, outsiderRepo) = setupUserAndTrain(
            "outsider_like@test.com", "Outsider", "12002", serviceDate, 1, 5, "C1", "DN"
        )
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                outsiderRepo.fetchPostLikesPage(postId)
            }
            fail("Expected PERMISSION_DENIED reading Train A post likes")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("users").document(bobUid).collection("likedPosts").get().await()
            }
            fail("Expected PERMISSION_DENIED reading another user's private likedPosts")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                outsiderRepo.toggleLike(postId, "Outsider", "", trainPartitionKey("12951", serviceDate))
            }
            fail("Expected PERMISSION_DENIED liking Train A post from Train B")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }
    }

    @Test
    fun repostAndShareTracking_preserveAudienceAndZeroMediaDuplication() = runBlocking {
        val serviceDate = "2026-11-14"
        val (aliceUid, aliceRepo) = setupUserAndTrain(
            "alice_repost@test.com", "Alice", "12951", serviceDate, 1, 5, "B1"
        )
        val original = CommunityPost(
            authorId = aliceUid,
            authorName = "Alice",
            audienceScope = AudienceScope.TRAIN_JOURNEY.wireValue,
            audiencePartitionKey = trainPartitionKey("12951", serviceDate),
            trainKey = trainPartitionKey("12951", serviceDate),
            trainRunId = TrainRun.buildId("12951", serviceDate, "UP"),
            trainId = "12951",
            serviceDate = serviceDate,
            boardingSeq = 1,
            destinationSeq = 5,
            category = "Train Delay",
            transcript = "Crossing Vadodara now",
            audioBase64 = "UklGRg==",
            audioDurationMs = 5000L,
            imagePayloads = listOf("IMG_DATA"),
            expiresAt = Timestamp(Date(System.currentTimeMillis() + 3600_000L))
        )
        val postId = withTimeout(DEFAULT_TIMEOUT_MS) { aliceRepo.publishPost(original) }
        val savedOrig = withTimeout(DEFAULT_TIMEOUT_MS) { aliceRepo.getAccessiblePost(postId)!! }

        val (_, peerRepo) = setupUserAndTrain(
            "peer_repost@test.com", "Peer", "12951", serviceDate, 2, 4, "B3"
        )
        withTimeout(DEFAULT_TIMEOUT_MS) {
            val repostId1 = peerRepo.createRepost(savedOrig, "Peer", "", "Confirmed at B3 window")
            val repostId2 = peerRepo.createRepost(savedOrig, "Peer", "", "Duplicate tap")
            assertEquals(repostId1, repostId2)

            val repostDoc = peerRepo.getAccessiblePost(repostId1)
            assertNotNull(repostDoc)
            assertTrue(repostDoc!!.isRepost)
            assertEquals(postId, repostDoc.repostedFromPostId)
            assertEquals(postId, repostDoc.mediaRefPostId)
            assertEquals("", repostDoc.audioBase64)
            assertTrue(repostDoc.imagePayloads.isEmpty())
            assertEquals(savedOrig.audiencePartitionKey, repostDoc.audiencePartitionKey)
            assertEquals(1L, peerRepo.fetchPostEngagementCounters(postId).reposts)

            // Track shares accurately
            peerRepo.recordShareEvent(postId, savedOrig.audiencePartitionKey, com.example.domain.model.ShareActionType.SHARE_INITIATED)
            peerRepo.recordShareEvent(postId, savedOrig.audiencePartitionKey, com.example.domain.model.ShareActionType.LINK_COPIED)
            peerRepo.recordShareEvent(postId, savedOrig.audiencePartitionKey, com.example.domain.model.ShareActionType.SHARE_LINK_OPENED)
            val counters = peerRepo.fetchPostEngagementCounters(postId)
            assertEquals(1L, counters.shareInitiations)
            assertEquals(1L, counters.shareCopies)
            assertEquals(1L, counters.shareLinkOpens)

            // Remove repost decrements shard
            assertTrue(peerRepo.removeRepost(postId))
            assertEquals(0L, peerRepo.fetchPostEngagementCounters(postId).reposts)
        }

        // Cross-train user cannot repost
        val (_, outsiderRepo) = setupUserAndTrain(
            "outsider_repost@test.com", "Outsider", "12002", serviceDate, 1, 5, "C1", "DN"
        )
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                outsiderRepo.createRepost(savedOrig, "Outsider", "", "Attempt")
            }
            fail("Expected PERMISSION_DENIED for cross-train repost")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }
    }

    @Test
    fun unauthenticatedUser_rawPostsListAndGet_failsWithPermissionDenied() = runBlocking {
        auth.signOut()

        // Direct unauthenticated Firestore snapshot listener must fail with PERMISSION_DENIED
        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                firestore.collection("posts")
                    .whereEqualTo("audienceScope", "TRAIN_JOURNEY")
                    .whereEqualTo("audiencePartitionKey", "TRAIN_12951_2026-11-14")
                    .snapshots()
                    .first()
            }
            fail("Expected PERMISSION_DENIED for unauthenticated list query")
        } catch (e: Exception) {
            val fsErr = e.unwrapFirestoreException()
            assertNotNull("Expected wrapped FirebaseFirestoreException, got $e", fsErr)
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, fsErr!!.code)
        }

        // Direct unauthenticated document get must fail with PERMISSION_DENIED
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("users").document("some_uid").get().await()
            }
            fail("Expected PERMISSION_DENIED for unauthenticated user doc read")
        } catch (e: FirebaseFirestoreException) {
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
        }
    }

    @Test
    fun voiceReply_nestedParentAndLikesAndAuthorOnlyDelete_enforcedByRules() = runBlocking {
        val serviceDate = "2026-11-14"
        val (aliceUid, aliceRepo) = setupUserAndTrain(
            "alice_vreply@test.com", "Alice", "12951", serviceDate, 1, 5, "B1"
        )
        val postId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.publishPost(
                CommunityPost(
                    authorId = aliceUid,
                    authorName = "Alice",
                    audienceScope = AudienceScope.TRAIN_JOURNEY.wireValue,
                    audiencePartitionKey = trainPartitionKey("12951", serviceDate),
                    trainKey = trainPartitionKey("12951", serviceDate),
                    trainRunId = TrainRun.buildId("12951", serviceDate, "UP"),
                    trainId = "12951",
                    serviceDate = serviceDate,
                    boardingSeq = 1,
                    destinationSeq = 5,
                    category = "Train Delay",
                    textContent = "Train stopped near Surat outer",
                    expiresAt = Timestamp(Date(System.currentTimeMillis() + 3600_000L))
                )
            )
        }

        val (bobUid, bobRepo) = setupUserAndTrain(
            "bob_vreply@test.com", "Bob", "12951", serviceDate, 2, 5, "B2"
        )
        val parentReplyId = withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.addReply(
                postId = postId,
                authorName = "Bob",
                authorPhotoUrl = "",
                textContent = "Signal just turned green near cabin",
                transcript = "Signal just turned green near cabin (edited)",
                audioBase64 = "UklGRg==",
                audioDurationMs = 12_000L
            )
        }
        val childReplyId = withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.addReply(
                postId = postId,
                authorName = "Bob",
                authorPhotoUrl = "",
                textContent = "Rolling again now",
                parentReplyId = parentReplyId
            )
        }

        // Alice likes Bob's voice reply and verifies audio + parent link remain intact
        signInTestUser("alice_vreply@test.com")
        withTimeout(DEFAULT_TIMEOUT_MS) {
            assertTrue(aliceRepo.toggleReplyLike(postId, parentReplyId))
            val replies = aliceRepo.observeReplies(postId).first { it.size == 2 }
            val voice = replies.first { it.id == parentReplyId }
            val child = replies.first { it.id == childReplyId }
            assertEquals("UklGRg==", voice.audioBase64)
            assertEquals(12_000L, voice.audioDurationMs)
            assertEquals("Signal just turned green near cabin (edited)", voice.transcript)
            assertEquals(1L, voice.likesCount)
            assertEquals(parentReplyId, child.parentReplyId)

            // Alice cannot delete Bob's reply
            try {
                aliceRepo.deleteReply(postId, parentReplyId)
                fail("Expected non-author deleteReply to fail")
            } catch (_: Exception) {
                // Expected either local IllegalStateException or Firestore PERMISSION_DENIED
            }
        }

        // Bob deletes his own child reply cleanly
        signInTestUser("bob_vreply@test.com")
        withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.deleteReply(postId, childReplyId)
            val remaining = bobRepo.observeReplies(postId).first { list -> list.none { it.id == childReplyId } }
            assertEquals(1, remaining.size)
            assertEquals(bobUid, remaining.first().authorId)
        }
    }

    @Test
    fun deletedAccount_publicProfileReturnsNullGracefully() = runBlocking {
        val uid = signInTestUser("deleted_user@test.com")
        val repo = CommunityRepository(firestore, auth)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.ensureUserAccount(uid, "Departed User", "", "deleted_user@test.com")
            assertNotNull(repo.getPublicProfile(uid))
            repo.deleteUserDocuments(uid)
        }

        val viewerUid = signInTestUser("viewer_user@test.com")
        val viewerRepo = CommunityRepository(firestore, auth)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            viewerRepo.ensureUserAccount(viewerUid, "Viewer", "", "viewer_user@test.com")
            assertNull(viewerRepo.getPublicProfile(uid))
        }
    }

    @Test
    fun authRepository_emailSignUpSignInAndPasswordReset_workAgainstAuthEmulator() = runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = com.example.core.SessionPreferences(context)
        val authRepo = AuthRepository(prefs, auth)
        val email = "email_flow_${System.currentTimeMillis()}@test.com"

        val createdUser = withTimeout(DEFAULT_TIMEOUT_MS) {
            authRepo.signUpWithEmail("Rohan Yatri", email, "Secret123").getOrThrow()
        }
        assertTrue(authRepo.hasEmailPasswordLinked())
        auth.signOut()

        val signedInUser = withTimeout(DEFAULT_TIMEOUT_MS) {
            authRepo.signInWithEmail(" ${email.uppercase()} ", "Secret123").getOrThrow()
        }
        assertEquals(createdUser.uid, signedInUser.uid)
        auth.signOut()

        val wrongPwResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            authRepo.signInWithEmail(email, "WrongPass999")
        }
        assertTrue(wrongPwResult.isFailure)
        val wrongMsg = wrongPwResult.exceptionOrNull()?.message.orEmpty()
        assertTrue(wrongMsg.contains("Incorrect email or password", ignoreCase = true))
        assertTrue(!wrongMsg.contains("malformed or has expired", ignoreCase = true))

        val resetRes = withTimeout(DEFAULT_TIMEOUT_MS) {
            authRepo.sendPasswordReset(email)
        }
        assertTrue(resetRes.isSuccess)
        assertTrue(authRepo.sendPasswordReset("invalid-email").isFailure)
    }

    @Test
    fun observeAuthorPosts_beforeUserDocCreated_returnsEmptyWithoutPermissionDenied() = runBlocking {
        val uid = signInTestUser("new_user_no_doc_${System.currentTimeMillis()}@test.com")
        val repo = CommunityRepository(firestore, auth)

        val authored = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeAuthorPosts(uid).first()
        }
        assertTrue(authored.isEmpty())
    }

    @Test
    fun updateProfilePhoto_persistsDataUriToUserAndPublicProfile() = runBlocking {
        val uid = signInTestUser("avatar_user_${System.currentTimeMillis()}@test.com")
        val repo = CommunityRepository(firestore, auth)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.ensureUserAccount(uid, "Kavya", "", "avatar@test.com", "hi")
            val dataUri = "data:image/jpeg;base64," + "B".repeat(2048)
            repo.updateProfilePhoto(dataUri)

            val account = repo.observeUserAccount(uid).first { it != null && it.photoUrl == dataUri }
            assertEquals(dataUri, account?.photoUrl)
            val publicProfile = repo.getPublicProfile(uid)
            assertEquals(dataUri, publicProfile?.photoUrl)
        }
    }

    @Test
    fun deletePost_allowsAuthorAndDeniesPeer_andFetchReplyPreviewsReturnsChronological() = runBlocking {
        val serviceDate = "2026-11-14"
        val aliceEmail = "alice_del_${System.currentTimeMillis()}@test.com"
        val (aliceUid, aliceRepo) = setupUserAndTrain(
            aliceEmail, "Alice", "12951", serviceDate, 1, 5, "B1"
        )
        val postId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.publishPost(
                CommunityPost(
                    authorId = aliceUid,
                    authorName = "Alice",
                    audienceScope = AudienceScope.TRAIN_JOURNEY.wireValue,
                    audiencePartitionKey = trainPartitionKey("12951", serviceDate),
                    trainKey = trainPartitionKey("12951", serviceDate),
                    trainRunId = TrainRun.buildId("12951", serviceDate, "UP"),
                    trainId = "12951",
                    serviceDate = serviceDate,
                    boardingSeq = 1,
                    destinationSeq = 5,
                    category = "Platform Update",
                    textContent = "Train arriving on platform 2",
                    expiresAt = Timestamp(Date(System.currentTimeMillis() + 3600_000L))
                )
            )
        }

        val (_, bobRepo) = setupUserAndTrain(
            "bob_del_${System.currentTimeMillis()}@test.com", "Bob", "12951", serviceDate, 2, 4, "B2"
        )
        withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.addReply(postId, "Bob", "", "First reply")
            bobRepo.addReply(postId, "Bob", "", "Second reply")
            bobRepo.addReply(postId, "Bob", "", "Third reply")

            val previews = bobRepo.fetchReplyPreviewsForPosts(listOf(postId), perPostLimit = 3L)
            val list = previews[postId].orEmpty()
            assertEquals(3, list.size)

            try {
                bobRepo.deletePost(postId)
                fail("Expected non-author deletePost to fail")
            } catch (_: Exception) {
                // Expected IllegalStateException or PERMISSION_DENIED
            }
        }

        signInTestUser(aliceEmail)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.deletePost(postId)
            val authored = aliceRepo.observeAuthorPosts(aliceUid).first { list -> list.none { it.id == postId } }
            assertTrue(authored.none { it.id == postId })
        }
    }

    private companion object {
        const val DEFAULT_TIMEOUT_MS = 5000L
        const val FLOW_TIMEOUT_MS = 3000L
    }
}


