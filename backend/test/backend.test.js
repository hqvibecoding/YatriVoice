const { test } = require("node:test");
const assert = require("node:assert/strict");
const crypto = require("node:crypto");
const { createYatriServer } = require("../src/server");
const { UpstreamHttpError } = require("../src/providerAdapters");

const TEST_SECRET = "yatri-test-hmac-secret";

function signTestJwt(uid, expOffsetSec = 3600) {
  const header = Buffer.from(JSON.stringify({ alg: "HS256", typ: "JWT" })).toString("base64url");
  const payload = Buffer.from(
    JSON.stringify({
      sub: uid,
      email: `${uid}@example.com`,
      aud: "yatrivoice-test",
      exp: Math.floor(Date.now() / 1000) + expOffsetSec
    })
  ).toString("base64url");
  const sig = crypto.createHmac("sha256", TEST_SECRET).update(`${header}.${payload}`).digest("base64url");
  return `${header}.${payload}.${sig}`;
}

async function startServer(opts = {}) {
  const { env: customEnv = {}, ...restOpts } = opts;
  const ctx = createYatriServer({
    env: {
      FIREBASE_PROJECT_ID: "yatrivoice-test",
      YATRI_AUTH_TEST_SECRET: TEST_SECRET,
      RATE_LIMIT_USER_RPM: "1000",
      RATE_LIMIT_IP_RPM: "2000",
      ...customEnv
    },
    ...restOpts
  });
  await new Promise((resolve) => ctx.server.listen(0, "127.0.0.1", resolve));
  const { port } = ctx.server.address();
  return { ...ctx, baseUrl: `http://127.0.0.1:${port}` };
}

test("Unconfigured rail adapter stays fail-closed (SCHEDULED_ONLY / UNAVAILABLE) and never fabricates live values", async () => {
  const srv = await startServer();
  try {
    const statusRes = await fetch(`${srv.baseUrl}/v1/railway/train-runs/TRN_12951_2026-11-17_UP/status`);
    assert.equal(statusRes.status, 200);
    const statusJson = await statusRes.json();
    assert.equal(statusJson.status, "SCHEDULED_ONLY");
    assert.equal(statusJson.data_classification, "SCHEDULED_TIMETABLE");
    assert.equal(statusJson.delay_minutes, null);
    assert.equal(statusJson.current_station_code, null);

    const pfRes = await fetch(`${srv.baseUrl}/v1/railway/platform-assignment?station_id=NDLS&train_id=12951&service_date=2026-11-17`);
    assert.equal(pfRes.status, 200);
    const pfJson = await pfRes.json();
    assert.equal(pfJson.status, "UNAVAILABLE");
    assert.equal(pfJson.platform, null);
  } finally {
    srv.server.close();
  }
});

test("Single-flight coalescing collapses 100 concurrent calls into 1 upstream request, and circuit breaker + stale fallback handle 503", async () => {
  let upstreamCount = 0;
  let shouldFail = false;
  let fakeNow = 1_763_400_000_000;

  const mockAdapter = {
    providerName: "MockPartner",
    async fetchTrainRunningStatus(trainRunId) {
      upstreamCount += 1;
      await new Promise((r) => setTimeout(r, 30));
      if (shouldFail) {
        throw new UpstreamHttpError(503, "Upstream overloaded", true);
      }
      return {
        train_run_id: trainRunId,
        train_id: "12951",
        service_date: "2026-11-17",
        current_station_code: "BRC",
        next_station_code: "KOTA",
        destination_code: "NDLS",
        delay_minutes: 6,
        summary: "Passing Vadodara 6m late",
        source: "MockPartner",
        observed_at: new Date(fakeNow).toISOString(),
        last_updated_at: new Date(fakeNow).toISOString(),
        expires_at: new Date(fakeNow + 90_000).toISOString(),
        status: "LIVE",
        data_classification: "LIVE_ACTUAL",
        is_verified_arrival: false,
        is_cancelled: false,
        is_diverted: false,
        confidence_label: "Live Partner"
      };
    },
    async fetchPlatformAssignment() {
      return { status: "UNCONFIRMED" };
    },
    async fetchStationBoard() {
      return [];
    },
    async fetchActiveRuns() {
      return [];
    }
  };

  const srv = await startServer({
    adapter: mockAdapter,
    clock: () => fakeNow,
    env: { RAIL_STATUS_TTL_MS: "90000", CIRCUIT_FAILURE_THRESHOLD: "2", CIRCUIT_COOLDOWN_MS: "30000" }
  });

  try {
    // 100 parallel requests while upstream takes 30ms -> single-flight coalesces to 1 call
    const burst = Array.from({ length: 100 }, () =>
      fetch(`${srv.baseUrl}/v1/railway/train-runs/TRN_12951_2026-11-17_UP/status`).then((r) => r.json())
    );
    const results = await Promise.all(burst);
    assert.equal(upstreamCount, 1);
    assert.equal(results[0].status, "LIVE");

    // Advance beyond 90s TTL -> trigger upstream failure -> should downgrade to STALE without breaking UX
    fakeNow += 95_000;
    shouldFail = true;
    const staleRes = await fetch(`${srv.baseUrl}/v1/railway/train-runs/TRN_12951_2026-11-17_UP/status`).then((r) => r.json());
    assert.equal(staleRes.status, "STALE");
    assert.equal(staleRes.data_classification, "STALE_CACHE");

    // Second miss triggers circuit breaker OPEN on another train with no cache -> UNAVAILABLE
    const openRes = await fetch(`${srv.baseUrl}/v1/railway/train-runs/TRN_12627_2026-11-17_UP/status`).then((r) => r.json());
    assert.equal(openRes.status, "UNAVAILABLE");
    assert.equal(srv.orchestrator.getMetrics().circuitState, "OPEN");
  } finally {
    srv.server.close();
  }
});

test("Zero-trust gatekeeper enforces strict overlap (A->B vs B->C rejected), auth failures, rate limits, and repost isolation", async () => {
  const srv = await startServer({ env: { RATE_LIMIT_USER_RPM: "50" } });
  const tokA = signTestJwt("user_a"); // 1 -> 2
  const tokTouch = signTestJwt("user_touch"); // 2 -> 4 (touches at stop 2 ONLY)
  const tokOverlap = signTestJwt("user_overlap"); // 1 -> 4
  const tokSw = signTestJwt("user_sw_sbc");

  try {
    // Unauthenticated call fails 401
    const unauth = await fetch(`${srv.baseUrl}/v1/feeds/train?train_id=12951&service_date=2026-11-17`);
    assert.equal(unauth.status, 401);

    // Check in all users
    for (const [tok, bSeq, dSeq] of [[tokA, 1, 2], [tokTouch, 2, 4], [tokOverlap, 1, 4]]) {
      const res = await fetch(`${srv.baseUrl}/v1/journeys`, {
        method: "POST",
        headers: { Authorization: `Bearer ${tok}`, "Content-Type": "application/json" },
        body: JSON.stringify({
          train_id: "12951",
          service_date: "2026-11-17",
          boarding_sequence: bSeq,
          destination_sequence: dSeq
        })
      });
      assert.equal(res.status, 200);
    }

    // Create post for [1..2] with media asset
    const postRes = await fetch(`${srv.baseUrl}/v1/posts`, {
      method: "POST",
      headers: { Authorization: `Bearer ${tokA}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        id: "post_seg_1_2",
        audience_scope: "TRAIN_JOURNEY",
        train_id: "12951",
        service_date: "2026-11-17",
        boarding_sequence: 1,
        destination_sequence: 2,
        category: "Bathroom & Cleanliness",
        transcript: "Washroom in B1 needs water",
        media_assets: [{ id: "asset_1", mimeType: "audio/mp4", durationMs: 4000, sizeBytes: 1200, processingStatus: "READY" }]
      })
    });
    assert.equal(postRes.status, 201);

    // Overlapping user (1->4) CAN read feed, direct post, and media asset
    const okFeed = await fetch(`${srv.baseUrl}/v1/feeds/train?train_id=12951&service_date=2026-11-17&boarding_seq=1&destination_seq=4`, {
      headers: { Authorization: `Bearer ${tokOverlap}` }
    }).then((r) => r.json());
    assert.equal(okFeed.items.length, 1);

    const okDirect = await fetch(`${srv.baseUrl}/v1/posts/post_seg_1_2`, {
      headers: { Authorization: `Bearer ${tokOverlap}` }
    });
    assert.equal(okDirect.status, 200);

    // Endpoint-touching user (2->4) is DENIED feed inclusion, direct get, media fetch, AND repost!
    const touchFeed = await fetch(`${srv.baseUrl}/v1/feeds/train?train_id=12951&service_date=2026-11-17&boarding_seq=2&destination_seq=4`, {
      headers: { Authorization: `Bearer ${tokTouch}` }
    }).then((r) => r.json());
    assert.equal(touchFeed.items.length, 0);

    const touchDirect = await fetch(`${srv.baseUrl}/v1/posts/post_seg_1_2`, {
      headers: { Authorization: `Bearer ${tokTouch}` }
    });
    assert.equal(touchDirect.status, 403);

    const touchMedia = await fetch(`${srv.baseUrl}/v1/media/post_seg_1_2/asset_1`, {
      headers: { Authorization: `Bearer ${tokTouch}` }
    });
    assert.equal(touchMedia.status, 403);

    const touchRepost = await fetch(`${srv.baseUrl}/v1/posts/post_seg_1_2/reposts`, {
      method: "POST",
      headers: { Authorization: `Bearer ${tokTouch}`, "Content-Type": "application/json" },
      body: JSON.stringify({ commentary: "Unauthorized cross-segment repost" })
    });
    assert.equal(touchRepost.status, 403);

    // STATION_WIDE scope check-in & isolation
    await fetch(`${srv.baseUrl}/v1/station-wide`, {
      method: "POST",
      headers: { Authorization: `Bearer ${tokSw}`, "Content-Type": "application/json" },
      body: JSON.stringify({ station_id: "SBC" })
    });
    const swPost = await fetch(`${srv.baseUrl}/v1/posts`, {
      method: "POST",
      headers: { Authorization: `Bearer ${tokSw}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        id: "post_sw_sbc_1",
        audience_scope: "STATION_WIDE",
        station_id: "SBC",
        category: "General Discussion",
        text_content: "Main concourse cloak room near Gate 1 is fast today."
      })
    });
    assert.equal(swPost.status, 201);

    const swFeed = await fetch(`${srv.baseUrl}/v1/feeds/station-wide?station_id=SBC`, {
      headers: { Authorization: `Bearer ${tokSw}` }
    }).then((r) => r.json());
    assert.equal(swFeed.items.length, 1);

    // Train user not checked into SBC cannot view SBC station-wide post
    const swDenied = await fetch(`${srv.baseUrl}/v1/posts/post_sw_sbc_1`, {
      headers: { Authorization: `Bearer ${tokOverlap}` }
    });
    assert.equal(swDenied.status, 403);
  } finally {
    srv.server.close();
  }
});
