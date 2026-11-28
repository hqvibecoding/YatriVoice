const http = require("node:http");
const { URL } = require("node:url");
const { createRailProviderAdapter } = require("./providerAdapters");
const { RailwayOrchestrator } = require("./railwayOrchestrator");
const {
  TokenBucketRateLimiter,
  FirebaseTokenVerifier,
  AuthError,
  InMemoryCommunityStore,
  CommunityGatekeeper
} = require("./communityGatekeeper");

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let size = 0;
    req.on("data", (chunk) => {
      size += chunk.length;
      if (size > 1_048_576) {
        reject(new AuthError(413, "Request payload too large"));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      if (chunks.length === 0) return resolve({});
      try {
        resolve(JSON.parse(Buffer.concat(chunks).toString("utf8")));
      } catch {
        reject(new AuthError(400, "Invalid JSON request body"));
      }
    });
    req.on("error", reject);
  });
}

function sendJson(res, statusCode, payload, extraHeaders = {}) {
  const body = JSON.stringify(payload);
  res.writeHead(statusCode, {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    ...extraHeaders
  });
  res.end(body);
}

function createYatriServer({
  env = process.env,
  adapter = null,
  orchestrator = null,
  store = new InMemoryCommunityStore(),
  tokenVerifier = null,
  rateLimiter = null,
  clock = () => Date.now()
} = {}) {
  const activeAdapter = adapter || createRailProviderAdapter(env, fetch, clock);
  const activeOrchestrator =
    orchestrator ||
    new RailwayOrchestrator({
      adapter: activeAdapter,
      clock,
      statusTtlMs: Number(env.RAIL_STATUS_TTL_MS || 90_000),
      stationBoardTtlMs: Number(env.STATION_BOARD_TTL_MS || 180_000),
      timetableTtlMs: Number(env.TIMETABLE_TTL_MS || 86_400_000),
      circuitFailureThreshold: Number(env.CIRCUIT_FAILURE_THRESHOLD || 3),
      circuitCooldownMs: Number(env.CIRCUIT_COOLDOWN_MS || 30_000)
    });
  const activeVerifier =
    tokenVerifier ||
    new FirebaseTokenVerifier({
      projectId: env.FIREBASE_PROJECT_ID || "",
      testHmacSecret: env.YATRI_AUTH_TEST_SECRET || "",
      clock
    });
  const activeLimiter =
    rateLimiter ||
    new TokenBucketRateLimiter({
      maxTokens: Number(env.RATE_LIMIT_USER_RPM || 120),
      refillPerMs: Number(env.RATE_LIMIT_USER_RPM || 120) / 60_000,
      clock
    });
  const ipLimiter = new TokenBucketRateLimiter({
    maxTokens: Number(env.RATE_LIMIT_IP_RPM || 240),
    refillPerMs: Number(env.RATE_LIMIT_IP_RPM || 240) / 60_000,
    clock
  });
  const gatekeeper = new CommunityGatekeeper({ store, clock });

  const server = http.createServer(async (req, res) => {
    try {
      const url = new URL(req.url || "/", `http://${req.headers.host || "localhost"}`);
      const pathname = url.pathname;
      const clientIp = String(req.headers["x-forwarded-for"] || req.socket?.remoteAddress || "unknown");

      const ipCheck = ipLimiter.consume(`ip:${clientIp}`);
      if (!ipCheck.allowed) {
        return sendJson(res, 429, { error: "Rate limit exceeded (IP)" }, { "Retry-After": String(ipCheck.retryAfterSec) });
      }

      if (req.method === "GET" && pathname === "/health") {
        return sendJson(res, 200, {
          status: "ok",
          provider: activeAdapter.providerName || "Unconfigured",
          railApiConfigured: Boolean(env.RAIL_API_KEY && env.RAIL_PROVIDER_TYPE !== "NONE"),
          orchestrator: activeOrchestrator.getMetrics()
        });
      }

      if (req.method === "GET" && pathname === "/v1/metrics") {
        return sendJson(res, 200, activeOrchestrator.getMetrics());
      }

      // Public / authenticated rail endpoints (per-user rate-limited if Bearer present)
      const authHeader = req.headers.authorization;
      let userAuth = null;
      if (authHeader) {
        userAuth = await activeVerifier.verifyBearerHeader(authHeader);
        const uCheck = activeLimiter.consume(`uid:${userAuth.uid}`);
        if (!uCheck.allowed) {
          return sendJson(res, 429, { error: "Rate limit exceeded (user)" }, { "Retry-After": String(uCheck.retryAfterSec) });
        }
      }

      if (req.method === "GET" && pathname === "/v1/railway/stations") {
        return sendJson(res, 200, await activeOrchestrator.getStations(url.searchParams.get("q")));
      }

      const stopsMatch = /^\/v1\/railway\/trains\/([^/]+)\/stops$/.exec(pathname);
      if (req.method === "GET" && stopsMatch) {
        return sendJson(res, 200, await activeOrchestrator.getTrainStops(decodeURIComponent(stopsMatch[1])));
      }

      if (req.method === "GET" && pathname === "/v1/railway/runs") {
        return sendJson(res, 200, await activeOrchestrator.getActiveRuns(url.searchParams.get("train_id")));
      }

      if (req.method === "GET" && pathname === "/v1/railway/platform-assignment") {
        const stationId = url.searchParams.get("station_id") || "";
        const trainId = url.searchParams.get("train_id") || "";
        const serviceDate = url.searchParams.get("service_date") || "";
        return sendJson(res, 200, await activeOrchestrator.getPlatformAssignment(stationId, trainId, serviceDate));
      }

      const statusMatch = /^\/v1\/railway\/train-runs\/([^/]+)\/status$/.exec(pathname);
      if (req.method === "GET" && statusMatch) {
        return sendJson(res, 200, await activeOrchestrator.getTrainRunningStatus(decodeURIComponent(statusMatch[1])));
      }

      const boardMatch = /^\/v1\/railway\/stations\/([^/]+)\/board$/.exec(pathname);
      if (req.method === "GET" && boardMatch) {
        const stationCode = decodeURIComponent(boardMatch[1]);
        const serviceDate = url.searchParams.get("service_date") || new Date(clock()).toISOString().slice(0, 10);
        return sendJson(res, 200, await activeOrchestrator.getStationBoard(stationCode, serviceDate));
      }

      // Authenticated zero-trust community gatekeeper routes
      if (!userAuth) {
        throw new AuthError(401, "Authentication required for community endpoints");
      }
      const uid = userAuth.uid;

      if (req.method === "POST" && pathname === "/v1/auth/verify") {
        const user = store.upsertUser(uid, {});
        return sendJson(res, 200, {
          id: uid,
          name: user.displayName || "Rail Passenger",
          photo_url: null,
          language: user.preferredLanguage || "en",
          created_at: new Date(clock()).toISOString()
        });
      }

      if (req.method === "POST" && pathname === "/v1/journeys") {
        const body = await readJsonBody(req);
        return sendJson(res, 200, gatekeeper.checkInJourney(uid, body));
      }

      if (req.method === "POST" && pathname === "/v1/platform-memberships") {
        const body = await readJsonBody(req);
        return sendJson(res, 200, gatekeeper.checkInPlatform(uid, body));
      }

      if (req.method === "POST" && pathname === "/v1/station-wide") {
        const body = await readJsonBody(req);
        return sendJson(res, 200, gatekeeper.checkInStationWide(uid, body));
      }

      if (req.method === "GET" && pathname === "/v1/feeds/train") {
        return sendJson(
          res,
          200,
          gatekeeper.getTrainFeed(uid, {
            trainId: url.searchParams.get("train_id") || "",
            serviceDate: url.searchParams.get("service_date") || "",
            boardingSeq: url.searchParams.get("boarding_seq"),
            destinationSeq: url.searchParams.get("destination_seq"),
            coach: url.searchParams.get("coach"),
            cursor: url.searchParams.get("cursor"),
            limit: Number(url.searchParams.get("limit") || 20)
          })
        );
      }

      if (req.method === "GET" && pathname === "/v1/feeds/station-wide") {
        return sendJson(
          res,
          200,
          gatekeeper.getStationWideFeed(uid, {
            stationId: url.searchParams.get("station_id") || "",
            cursor: url.searchParams.get("cursor"),
            limit: Number(url.searchParams.get("limit") || 20)
          })
        );
      }

      if (req.method === "GET" && pathname === "/v1/feeds/platform") {
        return sendJson(
          res,
          200,
          gatekeeper.getPlatformFeed(uid, {
            stationId: url.searchParams.get("station_id") || "",
            platform: url.searchParams.get("platform") || "",
            cursor: url.searchParams.get("cursor"),
            limit: Number(url.searchParams.get("limit") || 20)
          })
        );
      }

      if (req.method === "GET" && pathname === "/v1/search") {
        return sendJson(
          res,
          200,
          gatekeeper.searchAccessiblePosts(uid, {
            q: url.searchParams.get("q") || "",
            category: url.searchParams.get("category") || ""
          })
        );
      }

      if (req.method === "POST" && pathname === "/v1/posts") {
        const body = await readJsonBody(req);
        return sendJson(res, 201, gatekeeper.createPost(uid, body));
      }

      const repostMatch = /^\/v1\/posts\/([^/]+)\/reposts$/.exec(pathname);
      if (req.method === "POST" && repostMatch) {
        const body = await readJsonBody(req);
        return sendJson(res, 201, gatekeeper.createRepost(uid, decodeURIComponent(repostMatch[1]), body));
      }

      const postGetMatch = /^\/v1\/posts\/([^/]+)$/.exec(pathname);
      if (req.method === "GET" && postGetMatch) {
        return sendJson(res, 200, gatekeeper.getPostById(uid, decodeURIComponent(postGetMatch[1])));
      }

      const mediaMatch = /^\/v1\/media\/([^/]+)\/([^/]+)$/.exec(pathname);
      if (req.method === "GET" && mediaMatch) {
        return sendJson(
          res,
          200,
          gatekeeper.getMediaAsset(uid, decodeURIComponent(mediaMatch[1]), decodeURIComponent(mediaMatch[2]))
        );
      }

      return sendJson(res, 404, { error: "Endpoint not found" });
    } catch (err) {
      const statusCode = err?.statusCode || 500;
      return sendJson(res, statusCode, { error: err?.message || "Internal server error" });
    }
  });

  return { server, orchestrator: activeOrchestrator, store, gatekeeper, activeAdapter };
}

if (require.main === module) {
  const port = Number(process.env.PORT || 8080);
  const host = process.env.HOST || "127.0.0.1";
  const { server } = createYatriServer({ env: process.env });
  server.listen(port, host, () => {
    console.log(`YatriVoice backend listening on http://${host}:${port}`);
  });
}

module.exports = { createYatriServer };
