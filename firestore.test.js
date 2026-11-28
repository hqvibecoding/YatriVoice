const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const TRAIN_A_USER = "user_train_a";
const TRAIN_A_OVERLAP_USER = "user_train_a_overlap";
const TRAIN_A_TOUCHING_USER = "user_train_a_touching";
const TRAIN_A_DISJOINT_USER = "user_train_a_disjoint";
const TRAIN_B_USER = "user_train_b";
const PF1_USER = "user_pf1";
const PF2_USER = "user_pf2";
const SW_SBC_USER = "user_sw_sbc";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowTs(offsetMs = 0) {
  return new Date(Date.now() + offsetMs);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

async function seedUsersAndPosts() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const past = nowTs(-60000);
    const future = nowTs(3600000);
    const expired = nowTs(-10000);

    await db.collection("users").doc(TRAIN_A_USER).set({
      userId: TRAIN_A_USER,
      displayName: "Aarav",
      preferredLanguage: "hi",
      email: "aarav@example.com",
      activeTrainKey: "TRAIN_12951_2026-11-14",
      activeTrainRunId: "TRN_12951_2026-11-14_UP",
      activeTrainId: "12951",
      activeServiceDate: "2026-11-14",
      activeDirectionCode: "UP",
      activeBoardingSeq: 1,
      activeDestinationSeq: 4,
      activeTrainBuckets: [0],
      activeCoach: "B1",
      createdAt: past,
      updatedAt: past,
    });

    await db.collection("publicProfiles").doc(TRAIN_A_USER).set({
      userId: TRAIN_A_USER,
      displayName: "Aarav",
      preferredLanguage: "hi",
      photoUrl: "",
      updatedAt: past,
    });

    await db.collection("users").doc(TRAIN_A_OVERLAP_USER).set({
      userId: TRAIN_A_OVERLAP_USER,
      displayName: "Meera",
      preferredLanguage: "en",
      activeTrainKey: "TRAIN_12951_2026-11-14",
      activeTrainRunId: "TRN_12951_2026-11-14_UP",
      activeTrainId: "12951",
      activeServiceDate: "2026-11-14",
      activeDirectionCode: "UP",
      activeBoardingSeq: 3,
      activeDestinationSeq: 6,
      activeTrainBuckets: [0, 1],
      activeCoach: "B2",
      createdAt: past,
      updatedAt: past,
    });

    await db.collection("users").doc(TRAIN_A_TOUCHING_USER).set({
      userId: TRAIN_A_TOUCHING_USER,
      displayName: "Neha",
      preferredLanguage: "hi",
      activeTrainKey: "TRAIN_12951_2026-11-14",
      activeTrainRunId: "TRN_12951_2026-11-14_UP",
      activeTrainId: "12951",
      activeServiceDate: "2026-11-14",
      activeDirectionCode: "UP",
      activeBoardingSeq: 4,
      activeDestinationSeq: 6,
      activeTrainBuckets: [0, 1],
      activeCoach: "B1",
      createdAt: past,
      updatedAt: past,
    });

    await db.collection("users").doc(TRAIN_A_DISJOINT_USER).set({
      userId: TRAIN_A_DISJOINT_USER,
      displayName: "Kabir",
      preferredLanguage: "en",
      activeTrainKey: "TRAIN_12951_2026-11-14",
      activeTrainRunId: "TRN_12951_2026-11-14_UP",
      activeTrainId: "12951",
      activeServiceDate: "2026-11-14",
      activeDirectionCode: "UP",
      activeBoardingSeq: 6,
      activeDestinationSeq: 8,
      activeTrainBuckets: [1],
      activeCoach: "B1",
      createdAt: past,
      updatedAt: past,
    });

    await db.collection("users").doc(TRAIN_B_USER).set({
      userId: TRAIN_B_USER,
      displayName: "Rohan",
      preferredLanguage: "ta",
      activeTrainKey: "TRAIN_12002_2026-11-14",
      activeTrainRunId: "TRN_12002_2026-11-14_DN",
      activeTrainId: "12002",
      activeServiceDate: "2026-11-14",
      activeDirectionCode: "DN",
      activeBoardingSeq: 1,
      activeDestinationSeq: 5,
      activeTrainBuckets: [0],
      activeCoach: "C1",
      createdAt: past,
      updatedAt: past,
    });

    await db.collection("users").doc(PF1_USER).set({
      userId: PF1_USER,
      displayName: "Priya",
      preferredLanguage: "mr",
      activePlatformKey: "PF_NDLS_1",
      activeStationWideKey: "SW_NDLS",
      activeStationCode: "NDLS",
      activePlatformNumber: "1",
      activePlatformExpiresAt: future,
      createdAt: past,
      updatedAt: past,
    });

    await db.collection("users").doc(PF2_USER).set({
      userId: PF2_USER,
      displayName: "Vikram",
      preferredLanguage: "bn",
      activePlatformKey: "PF_NDLS_2",
      activeStationWideKey: "SW_NDLS",
      activeStationCode: "NDLS",
      activePlatformNumber: "2",
      activePlatformExpiresAt: future,
      createdAt: past,
      updatedAt: past,
    });

    await db.collection("users").doc(SW_SBC_USER).set({
      userId: SW_SBC_USER,
      displayName: "Karthik",
      preferredLanguage: "kn",
      activeStationWideKey: "SW_SBC",
      activeStationCode: "SBC",
      createdAt: past,
      updatedAt: past,
    });

    await db.collection("posts").doc("post_train_a").set({
      authorId: TRAIN_A_USER,
      authorName: "Aarav",
      audienceScope: "TRAIN_JOURNEY",
      audiencePartitionKey: "TRAIN_12951_2026-11-14",
      trainKey: "TRAIN_12951_2026-11-14",
      trainRunId: "TRN_12951_2026-11-14_UP",
      trainId: "12951",
      serviceDate: "2026-11-14",
      boardingSeq: 1,
      destinationSeq: 4,
      segmentBuckets: [0],
      legIds: [1, 2, 3],
      category: "Bathroom & Cleanliness",
      transcript: "Coach B1 washroom water refilled",
      status: "ACTIVE",
      moderationStatus: "APPROVED",
      eventAt: past,
      createdAt: past,
      expiresAt: future,
      updatedAt: past,
    });

    await db.collection("posts").doc("post_coach_b1").set({
      authorId: TRAIN_A_USER,
      authorName: "Aarav",
      audienceScope: "COACH",
      audiencePartitionKey: "TRAIN_12951_2026-11-14",
      trainKey: "TRAIN_12951_2026-11-14",
      trainRunId: "TRN_12951_2026-11-14_UP",
      trainId: "12951",
      serviceDate: "2026-11-14",
      boardingSeq: 1,
      destinationSeq: 4,
      segmentBuckets: [0],
      legIds: [1, 2, 3],
      coach: "B1",
      category: "Passenger Help",
      transcript: "Charging socket near berth 24 works",
      status: "ACTIVE",
      moderationStatus: "APPROVED",
      eventAt: past,
      createdAt: past,
      expiresAt: future,
      updatedAt: past,
    });

    await db.collection("posts").doc("post_sw_ndls").set({
      authorId: PF1_USER,
      authorName: "Priya",
      audienceScope: "STATION_WIDE",
      audiencePartitionKey: "SW_NDLS",
      stationCode: "NDLS",
      stationName: "New Delhi",
      category: "Passenger Help",
      textContent: "Cloakroom near Ajmeri Gate entrance open",
      status: "ACTIVE",
      moderationStatus: "APPROVED",
      eventAt: past,
      createdAt: past,
      expiresAt: future,
      updatedAt: past,
    });

    await db.collection("posts").doc("post_pf1").set({
      authorId: PF1_USER,
      authorName: "Priya",
      audienceScope: "STATION_PLATFORM",
      audiencePartitionKey: "PF_NDLS_1",
      platformKey: "PF_NDLS_1",
      stationCode: "NDLS",
      platformNumber: "1",
      category: "Platform Update",
      transcript: "Water booth open near foot overbridge",
      status: "ACTIVE",
      moderationStatus: "APPROVED",
      eventAt: past,
      createdAt: past,
      expiresAt: future,
      updatedAt: past,
    });

    await db.collection("posts").doc("post_tap_12951_ndls_pf1").set({
      authorId: PF1_USER,
      authorName: "Priya",
      audienceScope: "TRAIN_AT_PLATFORM",
      audiencePartitionKey: "TAP_TRN_12951_2026-11-14_UP_PF_NDLS_1",
      trainKey: "TRAIN_12951_2026-11-14",
      trainRunId: "TRN_12951_2026-11-14_UP",
      platformKey: "PF_NDLS_1",
      platformConfirmed: true,
      trainId: "12951",
      serviceDate: "2026-11-14",
      boardingSeq: 3,
      destinationSeq: 3,
      stationCode: "NDLS",
      platformNumber: "1",
      category: "Platform Update",
      transcript: "12951 Rajdhani arriving at NDLS Platform 1 coach B1 near stairs",
      status: "ACTIVE",
      moderationStatus: "APPROVED",
      eventAt: past,
      createdAt: past,
      expiresAt: future,
      updatedAt: past,
    });

    await db.collection("posts").doc("post_pf2_expired").set({
      authorId: PF2_USER,
      authorName: "Vikram",
      audienceScope: "STATION_PLATFORM",
      audiencePartitionKey: "PF_NDLS_2",
      platformKey: "PF_NDLS_2",
      stationCode: "NDLS",
      platformNumber: "2",
      category: "Crowding",
      transcript: "Platform 2 escalator maintenance",
      status: "ACTIVE",
      moderationStatus: "APPROVED",
      eventAt: past,
      createdAt: past,
      expiresAt: expired,
      updatedAt: past,
    });
  });
}

test("Unauthenticated user: cannot read posts or users", async () => {
  await seedUsersAndPosts();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("posts").doc("post_train_a").get());
  await assertFails(unauthDb.collection("users").doc(TRAIN_A_USER).get());
});

test("Train A vs Train B isolation: Train B passenger cannot read or list Train A posts", async () => {
  await seedUsersAndPosts();
  const trainBDb = testEnv.authenticatedContext(TRAIN_B_USER).firestore();
  await assertFails(trainBDb.collection("posts").doc("post_train_a").get());
  await assertFails(
    trainBDb
      .collection("posts")
      .where("audienceScope", "==", "TRAIN_JOURNEY")
      .where("audiencePartitionKey", "==", "TRAIN_12951_2026-11-14")
      .get()
  );
});

test("Strict overlap vs endpoint-touching vs disjoint segment: A->B (1..4) overlaps 3..6, denies touching B->C (4..6) and disjoint (6..8)", async () => {
  await seedUsersAndPosts();
  const overlapDb = testEnv.authenticatedContext(TRAIN_A_OVERLAP_USER).firestore();
  const touchingDb = testEnv.authenticatedContext(TRAIN_A_TOUCHING_USER).firestore();
  const disjointDb = testEnv.authenticatedContext(TRAIN_A_DISJOINT_USER).firestore();

  await assertSucceeds(overlapDb.collection("posts").doc("post_train_a").get());
  await assertSucceeds(
    overlapDb
      .collection("posts")
      .where("audienceScope", "==", "TRAIN_JOURNEY")
      .where("audiencePartitionKey", "==", "TRAIN_12951_2026-11-14")
      .where("legIds", "array-contains-any", [3, 4, 5])
      .get()
  );
  // Touching only at stop 4 (post 1..4 vs user 4..6) must be denied on doc get, subcollections, and replies
  await assertFails(touchingDb.collection("posts").doc("post_train_a").get());
  await assertFails(touchingDb.collection("posts").doc("post_train_a").collection("replies").get());
  await assertFails(touchingDb.collection("posts").doc("post_coach_b1").get());
  await assertFails(disjointDb.collection("posts").doc("post_train_a").get());
  // Coach B1 post denied for B2 user even on same overlapping segment
  await assertFails(overlapDb.collection("posts").doc("post_coach_b1").get());
});

test("STATION_WIDE concourse isolation: same-station users can read/list/post SW_NDLS, other-station SBC denied", async () => {
  await seedUsersAndPosts();
  const pf2Db = testEnv.authenticatedContext(PF2_USER).firestore(); // SW_NDLS
  const sbcDb = testEnv.authenticatedContext(SW_SBC_USER).firestore(); // SW_SBC
  const past = nowTs(-1000);
  const future = nowTs(3600000);

  await assertSucceeds(pf2Db.collection("posts").doc("post_sw_ndls").get());
  await assertSucceeds(
    pf2Db
      .collection("posts")
      .where("audienceScope", "==", "STATION_WIDE")
      .where("audiencePartitionKey", "==", "SW_NDLS")
      .get()
  );
  await assertFails(sbcDb.collection("posts").doc("post_sw_ndls").get());
  await assertFails(
    sbcDb
      .collection("posts")
      .where("audienceScope", "==", "STATION_WIDE")
      .where("audiencePartitionKey", "==", "SW_NDLS")
      .get()
  );
  // SBC user can publish to SW_SBC but cannot spoof SW_NDLS
  await assertSucceeds(
    sbcDb.collection("posts").doc("post_sw_sbc_new").set({
      authorId: SW_SBC_USER,
      authorName: "Karthik",
      audienceScope: "STATION_WIDE",
      audiencePartitionKey: "SW_SBC",
      stationCode: "SBC",
      stationName: "KSR Bengaluru City Junction",
      category: "Passenger Help",
      textContent: "Metro subway gate open at SBC",
      status: "ACTIVE",
      moderationStatus: "APPROVED",
      eventAt: past,
      createdAt: past,
      expiresAt: future,
      updatedAt: past,
    })
  );
  await assertFails(
    sbcDb.collection("posts").doc("post_sw_spoof_ndls").set({
      authorId: SW_SBC_USER,
      authorName: "Karthik",
      audienceScope: "STATION_WIDE",
      audiencePartitionKey: "SW_NDLS",
      stationCode: "NDLS",
      category: "Passenger Help",
      textContent: "Spoof",
      status: "ACTIVE",
      moderationStatus: "APPROVED",
      eventAt: past,
      createdAt: past,
      expiresAt: future,
      updatedAt: past,
    })
  );
});

test("Platform 1 vs Platform 2 isolation: Platform 2 user cannot read or list Platform 1 posts", async () => {
  await seedUsersAndPosts();
  const pf1Db = testEnv.authenticatedContext(PF1_USER).firestore();
  const pf2Db = testEnv.authenticatedContext(PF2_USER).firestore();

  await assertSucceeds(
    pf1Db
      .collection("posts")
      .where("audienceScope", "==", "STATION_PLATFORM")
      .where("audiencePartitionKey", "==", "PF_NDLS_1")
      .get()
  );
  await assertFails(pf2Db.collection("posts").doc("post_pf1").get());
  await assertFails(
    pf2Db
      .collection("posts")
      .where("audienceScope", "==", "STATION_PLATFORM")
      .where("audiencePartitionKey", "==", "PF_NDLS_1")
      .get()
  );
});

test("Expired platform membership blocks reading platform and TRAIN_AT_PLATFORM feeds", async () => {
  await seedUsersAndPosts();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(PF1_USER).update({
      activePlatformExpiresAt: nowTs(-5000),
    });
  });

  const pf1Db = testEnv.authenticatedContext(PF1_USER).firestore();
  await assertFails(
    pf1Db
      .collection("posts")
      .where("audienceScope", "==", "STATION_PLATFORM")
      .where("audiencePartitionKey", "==", "PF_NDLS_1")
      .get()
  );
  await assertFails(
    pf1Db
      .collection("posts")
      .where("audienceScope", "==", "TRAIN_AT_PLATFORM")
      .where("platformKey", "==", "PF_NDLS_1")
      .where("platformConfirmed", "==", true)
      .get()
  );
});

test("TRAIN_AT_PLATFORM: allows exact train run + stop and exact active platform, denies wrong platform/train/disjoint stop", async () => {
  await seedUsersAndPosts();
  const trainOverlapDb = testEnv.authenticatedContext(TRAIN_A_OVERLAP_USER).firestore();
  const trainDisjointDb = testEnv.authenticatedContext(TRAIN_A_DISJOINT_USER).firestore();
  const trainBDb = testEnv.authenticatedContext(TRAIN_B_USER).firestore();
  const pf1Db = testEnv.authenticatedContext(PF1_USER).firestore();
  const pf2Db = testEnv.authenticatedContext(PF2_USER).firestore();

  // Eligible train passenger covering stop 3 AND PF1 user can read
  await assertSucceeds(trainOverlapDb.collection("posts").doc("post_tap_12951_ndls_pf1").get());
  await assertSucceeds(pf1Db.collection("posts").doc("post_tap_12951_ndls_pf1").get());
  await assertSucceeds(
    trainOverlapDb
      .collection("posts")
      .where("audienceScope", "==", "TRAIN_AT_PLATFORM")
      .where("trainRunId", "==", "TRN_12951_2026-11-14_UP")
      .where("platformConfirmed", "==", true)
      .get()
  );
  await assertSucceeds(
    pf1Db
      .collection("posts")
      .where("audienceScope", "==", "TRAIN_AT_PLATFORM")
      .where("platformKey", "==", "PF_NDLS_1")
      .where("platformConfirmed", "==", true)
      .get()
  );

  // Disjoint segment on same train (6..8 does not include stop 3), Train B, and PF2 denied
  await assertFails(trainDisjointDb.collection("posts").doc("post_tap_12951_ndls_pf1").get());
  await assertFails(trainBDb.collection("posts").doc("post_tap_12951_ndls_pf1").get());
  await assertFails(pf2Db.collection("posts").doc("post_tap_12951_ndls_pf1").get());
});

test("Anti-tampering: rejects client spoofing of audience keys, GPS coordinates, member UIDs, and unauthorized saved/notification links", async () => {
  await seedUsersAndPosts();
  const trainBDb = testEnv.authenticatedContext(TRAIN_B_USER).firestore();
  const pf1Db = testEnv.authenticatedContext(PF1_USER).firestore();
  const past = nowTs(-1000);
  const future = nowTs(3600000);

  // 1. Train B user cannot create a post targeting Train A partition
  await assertFails(
    trainBDb.collection("posts").doc("spoof_post").set({
      authorId: TRAIN_B_USER,
      authorName: "Rohan",
      audienceScope: "TRAIN_JOURNEY",
      audiencePartitionKey: "TRAIN_12951_2026-11-14",
      trainId: "12951",
      serviceDate: "2026-11-14",
      boardingSeq: 1,
      destinationSeq: 4,
      category: "Platform Update",
      textContent: "Spoof",
      status: "ACTIVE",
      moderationStatus: "APPROVED",
      eventAt: past,
      createdAt: past,
      expiresAt: future,
      updatedAt: past,
    })
  );

  // 2. Reject post containing GPS coordinates or memberUids array
  await assertFails(
    pf1Db.collection("posts").doc("gps_leak_post").set({
      authorId: PF1_USER,
      authorName: "Priya",
      audienceScope: "STATION_PLATFORM",
      audiencePartitionKey: "PF_NDLS_1",
      stationCode: "NDLS",
      platformNumber: "1",
      latitude: 28.64,
      longitude: 77.21,
      category: "Platform Update",
      textContent: "Should reject GPS",
      status: "ACTIVE",
      moderationStatus: "APPROVED",
      eventAt: past,
      createdAt: past,
      expiresAt: future,
      updatedAt: past,
    })
  );

  // 3. Reject bookmarking / notifying an inaccessible Train A post by Train B user
  await assertFails(
    trainBDb.collection("users").doc(TRAIN_B_USER).collection("savedPosts").doc("post_train_a").set({
      userId: TRAIN_B_USER,
      postId: "post_train_a",
      audiencePartitionKey: "TRAIN_12951_2026-11-14",
      savedAt: past,
    })
  );
  await assertFails(
    trainBDb.collection("users").doc(TRAIN_B_USER).collection("notifications").doc("n1").set({
      recipientId: TRAIN_B_USER,
      postId: "post_train_a",
      audiencePartitionKey: "TRAIN_12951_2026-11-14",
      eventType: "REPLY_POSTED",
      summaryTitle: "Spoof notification",
      read: false,
      createdAt: past,
    })
  );

  // 4. Reject client tampering with activeTrainKey != TRAIN_<id>_<date>
  await assertFails(
    trainBDb.collection("users").doc(TRAIN_B_USER).update({
      activeTrainKey: "TRAIN_12951_2026-11-14",
      updatedAt: past,
    })
  );
});

test("PII & Shadow Update protection: non-owner cannot read private user doc, replies respect parent post scope", async () => {
  await seedUsersAndPosts();
  const trainBDb = testEnv.authenticatedContext(TRAIN_B_USER).firestore();
  await assertFails(trainBDb.collection("users").doc(TRAIN_A_USER).get());
  await assertFails(
    trainBDb.collection("posts").doc("post_train_a").collection("replies").get()
  );

  // Author can query own authored posts
  const trainADb = testEnv.authenticatedContext(TRAIN_A_USER).firestore();
  await assertSucceeds(
    trainADb.collection("posts").where("authorId", "==", TRAIN_A_USER).get()
  );
});

test("Post create & update: TRAIN_AT_PLATFORM create works, author edit & peer like update succeed without expression limit, tampering rejected", async () => {
  await seedUsersAndPosts();
  const pf1Db = testEnv.authenticatedContext(PF1_USER).firestore();
  const overlapDb = testEnv.authenticatedContext(TRAIN_A_OVERLAP_USER).firestore();
  const trainBDb = testEnv.authenticatedContext(TRAIN_B_USER).firestore();
  const past = nowTs(-1000);
  const future = nowTs(3600000);

  // Eligible PF1 user can create a confirmed TRAIN_AT_PLATFORM post
  await assertSucceeds(
    pf1Db.collection("posts").doc("post_tap_create").set({
      authorId: PF1_USER,
      authorName: "Priya",
      audienceScope: "TRAIN_AT_PLATFORM",
      audiencePartitionKey: "TAP_TRN_12951_2026-11-14_UP_PF_NDLS_1",
      trainKey: "TRAIN_12951_2026-11-14",
      trainRunId: "TRN_12951_2026-11-14_UP",
      platformKey: "PF_NDLS_1",
      platformConfirmed: true,
      trainId: "12951",
      serviceDate: "2026-11-14",
      boardingSeq: 3,
      destinationSeq: 3,
      stationCode: "NDLS",
      platformNumber: "1",
      category: "Platform Update",
      textContent: "Train 12951 spotted entering PF 1",
      status: "ACTIVE",
      moderationStatus: "APPROVED",
      eventAt: past,
      createdAt: past,
      expiresAt: future,
      updatedAt: past,
    })
  );

  // Eligible Train A passenger can also create a confirmed TRAIN_AT_PLATFORM post
  const trainADb = testEnv.authenticatedContext(TRAIN_A_USER).firestore();
  await assertSucceeds(
    trainADb.collection("posts").doc("post_tap_create_train").set({
      authorId: TRAIN_A_USER,
      authorName: "Aarav",
      audienceScope: "TRAIN_AT_PLATFORM",
      audiencePartitionKey: "TAP_TRN_12951_2026-11-14_UP_PF_NDLS_1",
      trainKey: "TRAIN_12951_2026-11-14",
      trainRunId: "TRN_12951_2026-11-14_UP",
      platformKey: "PF_NDLS_1",
      platformConfirmed: true,
      trainId: "12951",
      serviceDate: "2026-11-14",
      boardingSeq: 3,
      destinationSeq: 3,
      stationCode: "NDLS",
      platformNumber: "1",
      category: "Platform Update",
      textContent: "Pulling into NDLS PF 1 now",
      status: "ACTIVE",
      moderationStatus: "APPROVED",
      eventAt: past,
      createdAt: past,
      expiresAt: future,
      updatedAt: past,
    })
  );

  // Author can update textContent & updatedAt
  await assertSucceeds(
    pf1Db.collection("posts").doc("post_tap_create").update({
      textContent: "Train 12951 arrived at PF 1",
      updatedAt: past,
    })
  );

  // Eligible peer on same train stop can increment likesCount
  await assertSucceeds(
    overlapDb.collection("posts").doc("post_tap_create").update({
      likesCount: 1,
      updatedAt: past,
    })
  );

  // Out-of-scope Train B user cannot update likesCount
  await assertFails(
    trainBDb.collection("posts").doc("post_tap_create").update({
      likesCount: 99,
      updatedAt: past,
    })
  );

  // Author cannot alter audiencePartitionKey on update
  await assertFails(
    pf1Db.collection("posts").doc("post_tap_create").update({
      audiencePartitionKey: "PF_NDLS_2",
      updatedAt: past,
    })
  );
});

test("Likes & LikedPosts: unique per user, sharded counter bounds, likedPosts private, cross-train denied", async () => {
  await seedUsersAndPosts();
  const overlapDb = testEnv.authenticatedContext(TRAIN_A_OVERLAP_USER).firestore();
  const trainBDb = testEnv.authenticatedContext(TRAIN_B_USER).firestore();
  const past = nowTs(-1000);

  // Authorized user can create unique like + private likedPosts + shard 0
  await assertSucceeds(
    overlapDb.collection("posts").doc("post_train_a").collection("likes").doc(TRAIN_A_OVERLAP_USER).set({
      postId: "post_train_a",
      userId: TRAIN_A_OVERLAP_USER,
      displayName: "Meera",
      photoUrl: "",
      createdAt: past,
    })
  );
  await assertSucceeds(
    overlapDb.collection("users").doc(TRAIN_A_OVERLAP_USER).collection("likedPosts").doc("post_train_a").set({
      userId: TRAIN_A_OVERLAP_USER,
      postId: "post_train_a",
      audiencePartitionKey: "TRAIN_12951_2026-11-14",
      likedAt: past,
    })
  );
  await assertSucceeds(
    overlapDb.collection("posts").doc("post_train_a").collection("likeShards").doc("0").set({
      count: 1,
    })
  );

  // Updates to existing like doc denied (prevents duplicate/tampering)
  await assertFails(
    overlapDb.collection("posts").doc("post_train_a").collection("likes").doc(TRAIN_A_OVERLAP_USER).update({
      displayName: "Spoof",
    })
  );

  // Out-of-scope Train B user cannot read likes list, read Meera's private likedPosts, or like Train A post
  await assertFails(trainBDb.collection("posts").doc("post_train_a").collection("likes").get());
  await assertFails(trainBDb.collection("users").doc(TRAIN_A_OVERLAP_USER).collection("likedPosts").get());
  await assertFails(
    trainBDb.collection("posts").doc("post_train_a").collection("likes").doc(TRAIN_B_USER).set({
      postId: "post_train_a",
      userId: TRAIN_B_USER,
      displayName: "Rohan",
      createdAt: past,
    })
  );

  // Arbitrary shard spike (> +1) denied
  await assertFails(
    overlapDb.collection("posts").doc("post_train_a").collection("likeShards").doc("1").set({
      count: 50,
    })
  );
});

test("Reposts & Quotes: zero audience expansion, zero media duplication, unique per (userId, originalPostId)", async () => {
  await seedUsersAndPosts();
  const overlapDb = testEnv.authenticatedContext(TRAIN_A_OVERLAP_USER).firestore();
  const trainBDb = testEnv.authenticatedContext(TRAIN_B_USER).firestore();
  const pf1Db = testEnv.authenticatedContext(PF1_USER).firestore();
  const past = nowTs(-1000);
  const future = nowTs(3600000);

  // Valid quote repost by overlapping Train A passenger preserving exact TRAIN_JOURNEY partition
  await assertSucceeds(
    overlapDb.collection("posts").doc("repost_train_a_1").set({
      authorId: TRAIN_A_OVERLAP_USER,
      authorName: "Meera",
      audienceScope: "TRAIN_JOURNEY",
      audiencePartitionKey: "TRAIN_12951_2026-11-14",
      trainKey: "TRAIN_12951_2026-11-14",
      trainRunId: "TRN_12951_2026-11-14_UP",
      trainId: "12951",
      serviceDate: "2026-11-14",
      boardingSeq: 1,
      destinationSeq: 4,
      category: "Bathroom & Cleanliness",
      transcript: "Coach B1 washroom water refilled",
      isRepost: true,
      repostedFromPostId: "post_train_a",
      repostedFromAuthorId: TRAIN_A_USER,
      repostedFromAuthorName: "Aarav",
      repostCommentary: "Confirmed in B2 too",
      mediaRefPostId: "post_train_a",
      status: "ACTIVE",
      moderationStatus: "APPROVED",
      eventAt: past,
      createdAt: past,
      expiresAt: future,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    overlapDb.collection("posts").doc("post_train_a").collection("reposts").doc(TRAIN_A_OVERLAP_USER).set({
      repostId: "repost_train_a_1",
      originalPostId: "post_train_a",
      userId: TRAIN_A_OVERLAP_USER,
      commentary: "Confirmed in B2 too",
      createdAt: past,
    })
  );
  await assertSucceeds(
    overlapDb.collection("posts").doc("post_train_a").collection("repostShards").doc("0").set({
      count: 1,
    })
  );

  // Valid TRAIN_AT_PLATFORM repost works without hitting 1000-expression AST cap
  await assertSucceeds(
    pf1Db.collection("posts").doc("repost_tap_1").set({
      authorId: PF1_USER,
      authorName: "Priya",
      audienceScope: "TRAIN_AT_PLATFORM",
      audiencePartitionKey: "TAP_TRN_12951_2026-11-14_UP_PF_NDLS_1",
      trainKey: "TRAIN_12951_2026-11-14",
      trainRunId: "TRN_12951_2026-11-14_UP",
      platformKey: "PF_NDLS_1",
      platformConfirmed: true,
      trainId: "12951",
      serviceDate: "2026-11-14",
      boardingSeq: 3,
      destinationSeq: 3,
      stationCode: "NDLS",
      platformNumber: "1",
      category: "Platform Update",
      transcript: "12951 Rajdhani arriving at NDLS Platform 1 coach B1 near stairs",
      isRepost: true,
      repostedFromPostId: "post_tap_12951_ndls_pf1",
      repostedFromAuthorId: PF1_USER,
      repostedFromAuthorName: "Priya",
      mediaRefPostId: "post_tap_12951_ndls_pf1",
      status: "ACTIVE",
      moderationStatus: "APPROVED",
      eventAt: past,
      createdAt: past,
      expiresAt: future,
      updatedAt: past,
    })
  );

  // Reject repost trying to expand scope from Train A into Train B
  await assertFails(
    trainBDb.collection("posts").doc("repost_expand_fail").set({
      authorId: TRAIN_B_USER,
      authorName: "Rohan",
      audienceScope: "TRAIN_JOURNEY",
      audiencePartitionKey: "TRAIN_12002_2026-11-14",
      trainKey: "TRAIN_12002_2026-11-14",
      trainRunId: "TRN_12002_2026-11-14_DN",
      trainId: "12002",
      serviceDate: "2026-11-14",
      boardingSeq: 1,
      destinationSeq: 5,
      category: "Bathroom & Cleanliness",
      isRepost: true,
      repostedFromPostId: "post_train_a",
      repostedFromAuthorId: TRAIN_A_USER,
      repostedFromAuthorName: "Aarav",
      status: "ACTIVE",
      moderationStatus: "APPROVED",
      eventAt: past,
      createdAt: past,
      expiresAt: future,
      updatedAt: past,
    })
  );

  // Reject repost duplicating audio payload
  await assertFails(
    overlapDb.collection("posts").doc("repost_dup_audio").set({
      authorId: TRAIN_A_OVERLAP_USER,
      authorName: "Meera",
      audienceScope: "TRAIN_JOURNEY",
      audiencePartitionKey: "TRAIN_12951_2026-11-14",
      trainKey: "TRAIN_12951_2026-11-14",
      trainRunId: "TRN_12951_2026-11-14_UP",
      trainId: "12951",
      serviceDate: "2026-11-14",
      boardingSeq: 1,
      destinationSeq: 4,
      category: "Bathroom & Cleanliness",
      audioBase64: "AAAA",
      isRepost: true,
      repostedFromPostId: "post_train_a",
      repostedFromAuthorId: TRAIN_A_USER,
      repostedFromAuthorName: "Aarav",
      status: "ACTIVE",
      moderationStatus: "APPROVED",
      eventAt: past,
      createdAt: past,
      expiresAt: future,
      updatedAt: past,
    })
  );
});

test("Shares, nested replies, reply likes, and versioned translations obey audience rules", async () => {
  await seedUsersAndPosts();
  const overlapDb = testEnv.authenticatedContext(TRAIN_A_OVERLAP_USER).firestore();
  const trainADb = testEnv.authenticatedContext(TRAIN_A_USER).firestore();
  const trainBDb = testEnv.authenticatedContext(TRAIN_B_USER).firestore();
  const past = nowTs(-1000);

  // Share initiation & shard update allowed for authorized member, denied for Train B
  await assertSucceeds(
    overlapDb.collection("posts").doc("post_train_a").collection("shares").doc("share_1").set({
      shareId: "share_1",
      postId: "post_train_a",
      userId: TRAIN_A_OVERLAP_USER,
      actionType: "SHARE_INITIATED",
      createdAt: past,
    })
  );
  await assertSucceeds(
    overlapDb.collection("posts").doc("post_train_a").collection("shareShards").doc("0").set({
      initiations: 1,
      copies: 0,
      linkOpens: 0,
    })
  );
  await assertFails(
    trainBDb.collection("posts").doc("post_train_a").collection("shares").doc("share_spoof").set({
      shareId: "share_spoof",
      postId: "post_train_a",
      userId: TRAIN_B_USER,
      actionType: "SHARE_INITIATED",
      createdAt: past,
    })
  );

  // Nested reply + reply like + author-only reply delete
  await assertSucceeds(
    overlapDb.collection("posts").doc("post_train_a").collection("replies").doc("r1").set({
      postId: "post_train_a",
      parentReplyId: "",
      authorId: TRAIN_A_OVERLAP_USER,
      authorName: "Meera",
      transcript: "Checking B2 now",
      audioDurationMs: 12000,
      likesCount: 0,
      createdAt: past,
    })
  );
  await assertSucceeds(
    trainADb.collection("posts").doc("post_train_a").collection("replies").doc("r2").set({
      postId: "post_train_a",
      parentReplyId: "r1",
      authorId: TRAIN_A_USER,
      authorName: "Aarav",
      textContent: "Thanks Meera!",
      likesCount: 0,
      createdAt: past,
    })
  );
  await assertSucceeds(
    trainADb.collection("posts").doc("post_train_a").collection("replies").doc("r1").collection("likes").doc(TRAIN_A_USER).set({
      userId: TRAIN_A_USER,
      replyId: "r1",
      createdAt: past,
    })
  );
  // Train A user cannot delete Meera's reply, Meera can delete own reply
  await assertFails(trainADb.collection("posts").doc("post_train_a").collection("replies").doc("r1").delete());
  await assertSucceeds(overlapDb.collection("posts").doc("post_train_a").collection("replies").doc("r1").delete());

  // Versioned translation cached under valid key
  await assertSucceeds(
    overlapDb.collection("posts").doc("post_train_a").collection("translations").doc("v1_hi_gemini-3_8-flash-v1").set({
      postId: "post_train_a",
      postVersion: 1,
      targetLanguage: "hi",
      sourceLanguage: "en",
      translatedText: "कोच B1 के वॉशरूम में पानी भर दिया गया है",
      translatedAudioRef: "tts:hi-IN",
      providerVersion: "gemini-3.8-flash-v1",
      machineGenerated: true,
      createdAt: past,
    })
  );
});

test("New user without /users doc can query own authorId posts without PERMISSION_DENIED", async () => {
  await seedUsersAndPosts();
  const brandNewUid = "brand_new_user_no_doc";
  const newUserDb = testEnv.authenticatedContext(brandNewUid).firestore();
  const snap = await assertSucceeds(
    newUserDb.collection("posts").where("authorId", "==", brandNewUid).limit(40).get()
  );
  if (!snap.empty) {
    throw new Error("Expected empty snapshot for brand new user's authored posts");
  }
});

test("COACH list query: matching coach succeeds, mismatched coach denied", async () => {
  await seedUsersAndPosts();
  const trainADb = testEnv.authenticatedContext(TRAIN_A_USER).firestore(); // coach B1
  const overlapDb = testEnv.authenticatedContext(TRAIN_A_OVERLAP_USER).firestore(); // coach B2

  await assertSucceeds(
    trainADb
      .collection("posts")
      .where("audienceScope", "==", "COACH")
      .where("audiencePartitionKey", "==", "TRAIN_12951_2026-11-14")
      .where("coach", "==", "B1")
      .get()
  );

  await assertFails(
    overlapDb
      .collection("posts")
      .where("audienceScope", "==", "COACH")
      .where("audiencePartitionKey", "==", "TRAIN_12951_2026-11-14")
      .where("coach", "==", "B1")
      .get()
  );
});

test("Author-only post deletion and base64 avatar photoUrl update", async () => {
  await seedUsersAndPosts();
  const trainADb = testEnv.authenticatedContext(TRAIN_A_USER).firestore();
  const overlapDb = testEnv.authenticatedContext(TRAIN_A_OVERLAP_USER).firestore();
  const past = nowTs(-1000);

  // Non-author cannot delete Aarav's post
  await assertFails(overlapDb.collection("posts").doc("post_train_a").delete());

  // Author can delete own post
  await assertSucceeds(trainADb.collection("posts").doc("post_train_a").delete());

  // User can save a data-URI profile photo > 1024 chars and <= 200000 chars
  const dataUriAvatar = "data:image/jpeg;base64," + "A".repeat(4096);
  await assertSucceeds(
    trainADb.collection("users").doc(TRAIN_A_USER).update({
      photoUrl: dataUriAvatar,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    trainADb.collection("publicProfiles").doc(TRAIN_A_USER).update({
      photoUrl: dataUriAvatar,
      updatedAt: past,
    })
  );

  // Oversized photoUrl (> 200000 chars) is rejected
  const oversizedAvatar = "data:image/jpeg;base64," + "A".repeat(205000);
  await assertFails(
    trainADb.collection("users").doc(TRAIN_A_USER).update({
      photoUrl: oversizedAvatar,
      updatedAt: past,
    })
  );
});

test("Long-form text posts (>2000 chars) and replies with up to 3 imagePayloads succeed; >3 images rejected", async () => {
  await seedUsersAndPosts();
  const trainADb = testEnv.authenticatedContext(TRAIN_A_USER).firestore();
  const overlapDb = testEnv.authenticatedContext(TRAIN_A_OVERLAP_USER).firestore();
  const past = nowTs(-1000);
  const future = nowTs(3600000);

  // Long-form text post (5000 chars) succeeds
  await assertSucceeds(
    trainADb.collection("posts").doc("long_text_post_1").set({
      authorId: TRAIN_A_USER,
      authorName: "Aarav",
      audienceScope: "TRAIN_JOURNEY",
      audiencePartitionKey: "TRAIN_12951_2026-11-14",
      trainKey: "TRAIN_12951_2026-11-14",
      trainRunId: "TRN_12951_2026-11-14_UP",
      trainId: "12951",
      serviceDate: "2026-11-14",
      boardingSeq: 1,
      destinationSeq: 4,
      segmentBuckets: [0],
      category: "Coach Condition",
      textContent: "A".repeat(5000),
      transcript: "",
      status: "ACTIVE",
      moderationStatus: "APPROVED",
      eventAt: past,
      createdAt: past,
      expiresAt: future,
      updatedAt: past,
    })
  );

  // Reply with up to 3 images succeeds
  await assertSucceeds(
    overlapDb.collection("posts").doc("post_train_a").collection("replies").doc("r_img_ok").set({
      postId: "post_train_a",
      parentReplyId: "",
      authorId: TRAIN_A_OVERLAP_USER,
      authorName: "Meera",
      textContent: "Photo of clean washroom",
      imagePayloads: ["img1", "img2", "img3"],
      likesCount: 0,
      createdAt: past,
    })
  );

  // Reply with 4 images (>3 limit) fails
  await assertFails(
    overlapDb.collection("posts").doc("post_train_a").collection("replies").doc("r_img_too_many").set({
      postId: "post_train_a",
      parentReplyId: "",
      authorId: TRAIN_A_OVERLAP_USER,
      authorName: "Meera",
      textContent: "Too many photos",
      imagePayloads: ["1", "2", "3", "4"],
      likesCount: 0,
      createdAt: past,
    })
  );
});

test("PublicProfile supports visitedDestinations and saved privacy without exposing email", async () => {
  await seedUsersAndPosts();
  const trainADb = testEnv.authenticatedContext(TRAIN_A_USER).firestore();
  const past = nowTs(-1000);

  await assertSucceeds(
    trainADb.collection("publicProfiles").doc(TRAIN_A_USER).update({
      savedPostsPrivate: false,
      publicSavedPostIds: ["post_train_a"],
      visitedDestinations: ["12951 Rajdhani · MMCT → NDLS"],
      updatedAt: past,
    })
  );

  // Reject any attempt to store PII email inside publicProfiles
  await assertFails(
    trainADb.collection("publicProfiles").doc(TRAIN_A_USER).update({
      email: "aarav@example.com",
      updatedAt: past,
    })
  );
});


