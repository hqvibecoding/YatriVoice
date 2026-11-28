const crypto = require("node:crypto");
const { performance } = require("node:perf_hooks");
const { createYatriServer } = require("../src/server");

const LOAD_SECRET = "yatri-load-secret";

function mintToken(uid) {
  const h = Buffer.from(JSON.stringify({ alg: "HS256", typ: "JWT" })).toString("base64url");
  const p = Buffer.from(
    JSON.stringify({ sub: uid, aud: "yatrivoice-load", exp: Math.floor(Date.now() / 1000) + 7200 })
  ).toString("base64url");
  const s = crypto.createHmac("sha256", LOAD_SECRET).update(`${h}.${p}`).digest("base64url");
  return `${h}.${p}.${s}`;
}

function percentile(sorted, p) {
  if (sorted.length === 0) return 0;
  const idx = Math.min(sorted.length - 1, Math.floor((p / 100) * sorted.length));
  return Number(sorted[idx].toFixed(2));
}

async function runStage({ label, simulatedRegisteredAccounts, virtualUsers, requestsPerVu, baseUrl, trainRuns, gatekeeper }) {
  // Pre-seed accounts & overlapping journey sessions cleanly for realistic hot-feed + live rail mix
  const tokens = [];
  for (let i = 0; i < virtualUsers; i++) {
    const uid = `vu_${label}_${i}`;
    tokens.push(mintToken(uid));
    gatekeeper.store.upsertUser(uid, {
      activeTrainKey: `TRAIN_12951_2026-11-17`,
      activeTrainRunId: `TRN_12951_2026-11-17_UP`,
      activeTrainId: "12951",
      activeServiceDate: "2026-11-17",
      activeBoardingSeq: 1,
      activeDestinationSeq: 5
    });
  }
  // Pre-seed 20 realistic posts in hot train feed
  const now = Date.now();
  for (let i = 0; i < 20; i++) {
    gatekeeper.store.savePost({
      id: `seed_post_${i}`,
      authorId: `vu_${label}_0`,
      audienceScope: "TRAIN_JOURNEY",
      audiencePartitionKey: "TRAIN_12951_2026-11-17",
      trainId: "12951",
      serviceDate: "2026-11-17",
      boardingSeq: 1,
      destinationSeq: 4,
      category: "Coach Condition",
      transcript: `Coach update #${i}`,
      textContent: "",
      mediaAssets: [],
      createdAtMs: now - i * 1000,
      expiresAtMs: now + 86_400_000,
      isRepost: false
    });
  }

  const latencies = [];
  let errors = 0;
  const totalRequests = virtualUsers * requestsPerVu;
  const tStart = performance.now();

  await Promise.all(
    tokens.map(async (tok, vuIdx) => {
      for (let reqIdx = 0; reqIdx < requestsPerVu; reqIdx++) {
        const reqStart = performance.now();
        try {
          let url;
          const headers = { Authorization: `Bearer ${tok}` };
          const mod = (vuIdx + reqIdx) % 4;
          if (mod === 0 || mod === 1) {
            const runId = trainRuns[reqIdx % trainRuns.length];
            url = `${baseUrl}/v1/railway/train-runs/${runId}/status`;
          } else if (mod === 2) {
            url = `${baseUrl}/v1/feeds/train?train_id=12951&service_date=2026-11-17&boarding_seq=1&destination_seq=5&limit=20`;
          } else {
            url = `${baseUrl}/v1/railway/stations/NDLS/board?service_date=2026-11-17`;
          }
          const res = await fetch(url, { headers });
          if (!res.ok) errors += 1;
          await res.arrayBuffer();
        } catch {
          errors += 1;
        } finally {
          latencies.push(performance.now() - reqStart);
        }
      }
    })
  );

  const elapsedMs = performance.now() - tStart;
  latencies.sort((a, b) => a - b);
  return {
    stage: label,
    registeredAccountScale: simulatedRegisteredAccounts,
    concurrentVirtualUsers: virtualUsers,
    totalRequests,
    elapsedMs: Number(elapsedMs.toFixed(1)),
    throughputRps: Number(((totalRequests / elapsedMs) * 1000).toFixed(1)),
    p50Ms: percentile(latencies, 50),
    p95Ms: percentile(latencies, 95),
    p99Ms: percentile(latencies, 99),
    errorRatePct: Number(((errors / totalRequests) * 100).toFixed(2))
  };
}

async function main() {
  let upstreamCount = 0;
  const mockAdapter = {
    providerName: "LoadTestPartner",
    async fetchTrainRunningStatus(trainRunId) {
      upstreamCount += 1;
      await new Promise((r) => setTimeout(r, 4));
      return {
        train_run_id: trainRunId,
        train_id: "12951",
        service_date: "2026-11-17",
        current_station_code: "BRC",
        delay_minutes: 0,
        summary: "On time",
        source: "LoadTestPartner",
        observed_at: new Date().toISOString(),
        last_updated_at: new Date().toISOString(),
        expires_at: new Date(Date.now() + 90_000).toISOString(),
        status: "LIVE",
        data_classification: "LIVE_ACTUAL"
      };
    },
    async fetchPlatformAssignment() {
      return { status: "UNCONFIRMED" };
    },
    async fetchStationBoard() {
      upstreamCount += 1;
      await new Promise((r) => setTimeout(r, 4));
      return [
        {
          station_code: "NDLS",
          train_id: "12951",
          train_name: "Rajdhani",
          expected_platform: "3",
          delay_minutes: 0,
          source: "LoadTestPartner",
          observed_at: new Date().toISOString(),
          last_updated_at: new Date().toISOString(),
          expires_at: new Date(Date.now() + 180_000).toISOString(),
          status: "LIVE"
        }
      ];
    },
    async fetchActiveRuns() {
      return [];
    }
  };

  const srv = createYatriServer({
    env: {
      FIREBASE_PROJECT_ID: "yatrivoice-load",
      YATRI_AUTH_TEST_SECRET: LOAD_SECRET,
      RATE_LIMIT_USER_RPM: "100000",
      RATE_LIMIT_IP_RPM: "1000000"
    },
    adapter: mockAdapter
  });

  await new Promise((resolve) => srv.server.listen(0, "127.0.0.1", resolve));
  const { port } = srv.server.address();
  const baseUrl = `http://127.0.0.1:${port}`;
  const trainRuns = [
    "TRN_12951_2026-11-17_UP",
    "TRN_12627_2026-11-17_UP",
    "TRN_12002_2026-11-17_DN",
    "TRN_12301_2026-11-17_UP"
  ];

  const stages = [
    { label: "20k_accounts", simulatedRegisteredAccounts: 20_000, virtualUsers: 50, requestsPerVu: 20 },
    { label: "200k_accounts", simulatedRegisteredAccounts: 200_000, virtualUsers: 150, requestsPerVu: 25 },
    { label: "2M_accounts", simulatedRegisteredAccounts: 2_000_000, virtualUsers: 300, requestsPerVu: 30 }
  ];

  const report = [];
  try {
    for (const s of stages) {
      const m = await runStage({ ...s, baseUrl, trainRuns, gatekeeper: srv.gatekeeper });
      const orch = srv.orchestrator.getMetrics();
      const totalCacheOps = orch.cacheHits + orch.coalescedHits + orch.cacheMisses;
      report.push({
        ...m,
        orchestratorMetrics: {
          ...orch,
          upstreamCalls: upstreamCount,
          effectiveCacheAndCoalesceHitRatePct:
            totalCacheOps > 0 ? Number((((orch.cacheHits + orch.coalescedHits) / totalCacheOps) * 100).toFixed(2)) : 0
        }
      });
    }
    console.log(JSON.stringify({ executedAt: new Date().toISOString(), stages: report }, null, 2));
  } finally {
    srv.server.close();
  }
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
