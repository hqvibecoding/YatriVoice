const crypto = require("node:crypto");

/**
 * Token-bucket rate limiter keyed by user ID / client IP to prevent scraping and abusive fan-out.
 */
class TokenBucketRateLimiter {
  constructor({ maxTokens = 120, refillPerMs = 120 / 60_000, clock = () => Date.now() }) {
    this.maxTokens = maxTokens;
    this.refillPerMs = refillPerMs;
    this.clock = clock;
    this.buckets = new Map();
  }

  consume(key, cost = 1) {
    const now = this.clock();
    let entry = this.buckets.get(key);
    if (!entry) {
      entry = { tokens: this.maxTokens, lastRefillMs: now };
      this.buckets.set(key, entry);
    } else {
      const elapsed = Math.max(0, now - entry.lastRefillMs);
      entry.tokens = Math.min(this.maxTokens, entry.tokens + elapsed * this.refillPerMs);
      entry.lastRefillMs = now;
    }
    if (entry.tokens < cost) {
      const retryAfterSec = Math.ceil((cost - entry.tokens) / (this.refillPerMs * 1000));
      return { allowed: false, remaining: 0, retryAfterSec };
    }
    entry.tokens -= cost;
    return { allowed: true, remaining: Math.floor(entry.tokens), retryAfterSec: 0 };
  }
}

/**
 * Verifies Firebase ID JWT tokens:
 * - Supports standard Google RS256 public X.509 cert lookup (cached by Cache-Control max-age)
 * - Supports HMAC-SHA256 verification when `testHmacSecret` is explicitly provided in test environments
 */
class FirebaseTokenVerifier {
  constructor({ projectId = "", testHmacSecret = "", fetchImpl = fetch, clock = () => Date.now() }) {
    this.projectId = projectId;
    this.testHmacSecret = testHmacSecret;
    this.fetch = fetchImpl;
    this.clock = clock;
    this.certs = null;
    this.certsExpiresAtMs = 0;
  }

  async _getGoogleCerts() {
    const now = this.clock();
    if (this.certs && now < this.certsExpiresAtMs) return this.certs;
    const res = await this.fetch(
      "https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com",
      { signal: AbortSignal.timeout(5000) }
    );
    if (!res.ok) throw new Error(`Failed to fetch Google JWKS certs: ${res.status}`);
    const cacheControl = res.headers.get("cache-control") || "";
    const maxAgeMatch = /max-age=(\d+)/i.exec(cacheControl);
    const maxAgeSec = maxAgeMatch ? Number(maxAgeMatch[1]) : 3600;
    this.certs = await res.json();
    this.certsExpiresAtMs = now + maxAgeSec * 1000;
    return this.certs;
  }

  _decodePart(part) {
    const normalized = part.replace(/-/g, "+").replace(/_/g, "/");
    return JSON.parse(Buffer.from(normalized, "base64").toString("utf8"));
  }

  async verifyBearerHeader(authHeader) {
    if (!authHeader || typeof authHeader !== "string" || !authHeader.startsWith("Bearer ")) {
      throw new AuthError(401, "Missing or malformed Authorization Bearer token");
    }
    const token = authHeader.slice(7).trim();
    const parts = token.split(".");
    if (parts.length !== 3) {
      throw new AuthError(401, "Invalid JWT structure");
    }
    const [headerB64, payloadB64, sigB64] = parts;
    let header;
    let payload;
    try {
      header = this._decodePart(headerB64);
      payload = this._decodePart(payloadB64);
    } catch {
      throw new AuthError(401, "Invalid base64 JWT encoding");
    }

    const nowSec = Math.floor(this.clock() / 1000);
    if (typeof payload.exp !== "number" || payload.exp <= nowSec) {
      throw new AuthError(401, "Auth token expired");
    }
    if (!payload.sub || typeof payload.sub !== "string") {
      throw new AuthError(401, "Auth token missing uid subject");
    }
    if (this.projectId && payload.aud !== this.projectId) {
      throw new AuthError(401, "Auth token audience mismatch");
    }

    const signingInput = `${headerB64}.${payloadB64}`;
    if (header.alg === "HS256" && this.testHmacSecret) {
      const expectedSig = crypto
        .createHmac("sha256", this.testHmacSecret)
        .update(signingInput)
        .digest("base64url");
      const a = Buffer.from(sigB64);
      const b = Buffer.from(expectedSig);
      if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) {
        throw new AuthError(401, "Invalid HMAC signature");
      }
      return { uid: payload.sub, email: payload.email || "", claims: payload };
    }

    if (header.alg !== "RS256" || !header.kid) {
      throw new AuthError(401, "Unsupported JWT algorithm or missing kid");
    }
    const certs = await this._getGoogleCerts();
    const certPem = certs[header.kid];
    if (!certPem) {
      throw new AuthError(401, "Unknown Google signing key ID");
    }
    const verifier = crypto.createVerify("RSA-SHA256");
    verifier.update(signingInput);
    const sigBuf = Buffer.from(sigB64.replace(/-/g, "+").replace(/_/g, "/"), "base64");
    if (!verifier.verify(certPem, sigBuf)) {
      throw new AuthError(401, "JWT signature verification failed");
    }
    return { uid: payload.sub, email: payload.email || "", claims: payload };
  }
}

class AuthError extends Error {
  constructor(statusCode, message) {
    super(message);
    this.name = "AuthError";
    this.statusCode = statusCode;
  }
}

/**
 * Pure server-side zero-trust authorization checks implementing YatriVoice policies:
 * - Strict segment overlap: post.boardingSeq < user.activeDestinationSeq && user.activeBoardingSeq < post.destinationSeq
 *   (A->B [1..2] vs B->C [2..4] MUST return false!)
 * - Station-wide feed isolated strictly by SW_<stationCode>
 * - Station platform feed isolated strictly by PF_<stationCode>_<platform> and non-expired platform membership
 * - Train-at-platform isolated by confirmed live assignment + non-expired expiry
 * - Reposts must preserve exact partition & zero media duplication
 */
function canUserAccessPost(post, user, nowMs = Date.now()) {
  if (!post || !user) return false;
  if (post.authorId === user.userId) return true;

  const scope = post.audienceScope;
  if (scope === "TRAIN_JOURNEY" || scope === "COACH") {
    if (!user.activeTrainKey || user.activeTrainKey !== post.audiencePartitionKey) return false;
    if (scope === "COACH" && (!user.activeCoach || user.activeCoach !== post.coach)) return false;
    const uBoard = Number(user.activeBoardingSeq || 0);
    const uDest = Number(user.activeDestinationSeq || 0);
    const pBoard = Number(post.boardingSeq || 0);
    const pDest = Number(post.destinationSeq || 0);
    if (uBoard < 1 || uDest <= uBoard || pBoard < 1 || pDest <= pBoard) return false;
    return pBoard < uDest && uBoard < pDest;
  }

  if (scope === "STATION_WIDE") {
    const userSw = user.activeStationWideKey || (user.activeStationCode ? `SW_${user.activeStationCode}` : "");
    return Boolean(userSw) && userSw === post.audiencePartitionKey;
  }

  if (scope === "STATION_PLATFORM") {
    const pfExp = Number(user.activePlatformExpiresAtMs || 0);
    return Boolean(user.activePlatformKey) && user.activePlatformKey === post.audiencePartitionKey && pfExp > nowMs;
  }

  if (scope === "TRAIN_AT_PLATFORM") {
    const postExp = Number(post.expiresAtMs || 0);
    if (post.platformConfirmed !== true || postExp <= nowMs) return false;
    const trainMatch =
      Boolean(user.activeTrainRunId) &&
      user.activeTrainRunId === post.trainRunId &&
      Number(post.boardingSeq || 0) <= Number(user.activeDestinationSeq || 0) &&
      Number(post.destinationSeq || 0) >= Number(user.activeBoardingSeq || 1);
    const pfMatch =
      Boolean(user.activePlatformKey) &&
      user.activePlatformKey === post.platformKey &&
      Number(user.activePlatformExpiresAtMs || 0) > nowMs;
    return trainMatch || pfMatch;
  }

  return false;
}

class InMemoryCommunityStore {
  constructor() {
    this.users = new Map();
    this.posts = new Map();
    this.reposts = new Map(); // `${originalPostId}:${userId}` -> repostId
  }

  upsertUser(userId, fields) {
    const prev = this.users.get(userId) || {
      userId,
      activeTrainKey: "",
      activeTrainRunId: "",
      activeTrainId: "",
      activeServiceDate: "",
      activeBoardingSeq: 0,
      activeDestinationSeq: 0,
      activeCoach: "",
      activePlatformKey: "",
      activeStationWideKey: "",
      activeStationCode: "",
      activePlatformNumber: "",
      activePlatformExpiresAtMs: 0,
      blockedUserIds: []
    };
    const next = { ...prev, ...fields, userId };
    this.users.set(userId, next);
    return next;
  }

  getUser(userId) {
    return this.users.get(userId) || null;
  }

  getPost(postId) {
    return this.posts.get(postId) || null;
  }

  savePost(post) {
    this.posts.set(post.id, post);
    return post;
  }
}

class CommunityGatekeeper {
  constructor({ store = new InMemoryCommunityStore(), clock = () => Date.now() }) {
    this.store = store;
    this.clock = clock;
  }

  checkInJourney(uid, body) {
    const bSeq = Number(body.boarding_sequence || 0);
    const dSeq = Number(body.destination_sequence || 0);
    if (!body.train_id || !body.service_date || bSeq < 1 || dSeq <= bSeq) {
      throw new AuthError(400, "Invalid journey segment: destination_sequence must exceed boarding_sequence");
    }
    const trainKey = `TRAIN_${String(body.train_id).trim()}_${String(body.service_date).trim()}`;
    const trainRunId = body.train_run_id || `TRN_${String(body.train_id).trim()}_${String(body.service_date).trim()}_UP`;
    const user = this.store.upsertUser(uid, {
      activeTrainKey: trainKey,
      activeTrainRunId: trainRunId,
      activeTrainId: String(body.train_id).trim(),
      activeServiceDate: String(body.service_date).trim(),
      activeBoardingSeq: bSeq,
      activeDestinationSeq: dSeq,
      activeCoach: String(body.coach || "").trim().toUpperCase()
    });
    return {
      id: body.id || crypto.randomUUID(),
      user_id: uid,
      train_id: user.activeTrainId,
      train_run_id: user.activeTrainRunId,
      service_date: user.activeServiceDate,
      boarding_sequence: user.activeBoardingSeq,
      destination_sequence: user.activeDestinationSeq,
      coach: user.activeCoach || null,
      status: "ACTIVE"
    };
  }

  checkInPlatform(uid, body) {
    const stCode = String(body.station_id || "").trim().toUpperCase();
    const pf = String(body.platform || "").trim().toUpperCase();
    if (!stCode || !pf) {
      throw new AuthError(400, "station_id and platform are required");
    }
    const now = this.clock();
    const expiresAtMs = now + 3 * 3600_000;
    const pfKey = `PF_${stCode}_${pf}`;
    const swKey = `SW_${stCode}`;
    this.store.upsertUser(uid, {
      activePlatformKey: pfKey,
      activeStationWideKey: swKey,
      activeStationCode: stCode,
      activePlatformNumber: pf,
      activePlatformExpiresAtMs: expiresAtMs
    });
    return {
      id: body.id || crypto.randomUUID(),
      user_id: uid,
      station_id: stCode,
      platform: pf,
      valid_from: new Date(now).toISOString(),
      valid_until: new Date(expiresAtMs).toISOString()
    };
  }

  checkInStationWide(uid, body) {
    const stCode = String(body.station_id || "").trim().toUpperCase();
    if (!stCode) throw new AuthError(400, "station_id is required");
    const swKey = `SW_${stCode}`;
    this.store.upsertUser(uid, {
      activeStationWideKey: swKey,
      activeStationCode: stCode
    });
    return { user_id: uid, station_id: stCode, active_station_wide_key: swKey };
  }

  createPost(uid, body) {
    const user = this.store.getUser(uid);
    if (!user) throw new AuthError(403, "Active check-in required before posting");
    const now = this.clock();
    const scope = body.audience_scope;
    const bSeq = Number(body.boarding_sequence || 0);
    const dSeq = Number(body.destination_sequence || 0);
    const stCode = String(body.station_id || "").trim().toUpperCase();
    const pf = String(body.platform || "").trim().toUpperCase();

    let partitionKey = "";
    if (scope === "TRAIN_JOURNEY" || scope === "COACH") {
      partitionKey = `TRAIN_${String(body.train_id || "").trim()}_${String(body.service_date || "").trim()}`;
    } else if (scope === "STATION_WIDE") {
      partitionKey = `SW_${stCode}`;
    } else if (scope === "STATION_PLATFORM") {
      partitionKey = `PF_${stCode}_${pf}`;
    } else if (scope === "TRAIN_AT_PLATFORM") {
      const pfKey = `PF_${stCode}_${pf}`;
      partitionKey = `TAP_${body.train_run_id}_${pfKey}`;
    } else {
      throw new AuthError(400, "Unsupported audience_scope");
    }

    const post = {
      id: body.id || crypto.randomUUID(),
      authorId: uid,
      audienceScope: scope,
      audiencePartitionKey: partitionKey,
      trainKey: scope === "TRAIN_JOURNEY" || scope === "COACH" || scope === "TRAIN_AT_PLATFORM" ? partitionKey : "",
      trainRunId: body.train_run_id || "",
      trainId: body.train_id || "",
      serviceDate: body.service_date || "",
      boardingSeq: bSeq,
      destinationSeq: dSeq,
      coach: String(body.coach || "").trim().toUpperCase(),
      stationCode: stCode,
      platformNumber: pf,
      platformKey: stCode && pf ? `PF_${stCode}_${pf}` : "",
      platformConfirmed: Boolean(body.platform_confirmed),
      category: body.category || "General Discussion",
      transcript: body.transcript || "",
      textContent: body.text_content || "",
      language: body.language || "en",
      audioBase64: body.audio_base64 || "",
      imagePayloads: Array.isArray(body.image_payloads) ? body.image_payloads.slice(0, 3) : [],
      mediaAssets: Array.isArray(body.media_assets) ? body.media_assets : [],
      createdAtMs: now,
      expiresAtMs: body.expires_at ? Date.parse(body.expires_at) : now + 24 * 3600_000,
      isRepost: false
    };

    if (!canUserAccessPost(post, { ...user, userId: "__CREATE_CHECK__" }, now)) {
      // Explicit publish membership verification
      if (scope === "TRAIN_JOURNEY" && (user.activeTrainKey !== partitionKey || bSeq >= user.activeDestinationSeq || dSeq <= user.activeBoardingSeq)) {
        throw new AuthError(403, "Cannot publish to non-overlapping train segment");
      }
      if (scope === "COACH" && (user.activeTrainKey !== partitionKey || user.activeCoach !== post.coach)) {
        throw new AuthError(403, "Coach mismatch");
      }
      if (scope === "STATION_WIDE" && (user.activeStationWideKey !== partitionKey && `SW_${user.activeStationCode}` !== partitionKey)) {
        throw new AuthError(403, "Station-wide check-in required");
      }
      if (scope === "STATION_PLATFORM" && (user.activePlatformKey !== partitionKey || Number(user.activePlatformExpiresAtMs || 0) <= now)) {
        throw new AuthError(403, "Active platform check-in required");
      }
      if (scope === "TRAIN_AT_PLATFORM" && (!post.platformConfirmed || post.expiresAtMs <= now)) {
        throw new AuthError(403, "Confirmed live platform assignment required for TRAIN_AT_PLATFORM");
      }
    }

    this.store.savePost(post);
    return this._toPgPostDto(post);
  }

  createRepost(uid, originalPostId, body) {
    const user = this.store.getUser(uid);
    const orig = this.store.getPost(originalPostId);
    if (!orig) throw new AuthError(404, "Original post not found");
    if (!canUserAccessPost(orig, user, this.clock())) {
      throw new AuthError(403, "Cannot repost outside authorized audience partition");
    }
    if (body.audio_base64 || (Array.isArray(body.image_payloads) && body.image_payloads.length > 0)) {
      throw new AuthError(400, "Reposts cannot duplicate audio or image media payloads");
    }
    if (body.audience_partition_key && body.audience_partition_key !== orig.audiencePartitionKey) {
      throw new AuthError(403, "Repost cannot expand audience partition key");
    }
    const now = this.clock();
    const repostId = body.repost_id || crypto.randomUUID();
    const repostPost = {
      ...orig,
      id: repostId,
      authorId: uid,
      audioBase64: "",
      imagePayloads: [],
      isRepost: true,
      repostedFromPostId: orig.id,
      mediaRefPostId: orig.mediaRefPostId || orig.id,
      repostCommentary: String(body.commentary || "").slice(0, 1000),
      createdAtMs: now
    };
    this.store.savePost(repostPost);
    return {
      repost_id: repostId,
      original_post_id: orig.id,
      user_id: uid,
      commentary: repostPost.repostCommentary,
      created_at: new Date(now).toISOString()
    };
  }

  getPostById(uid, postId) {
    const user = this.store.getUser(uid);
    const post = this.store.getPost(postId);
    if (!post) throw new AuthError(404, "Post not found");
    if (!canUserAccessPost(post, user, this.clock())) {
      throw new AuthError(403, "Post outside your active station, platform, or strict train segment");
    }
    return this._toPgPostDto(post);
  }

  getMediaAsset(uid, postId, assetId) {
    const user = this.store.getUser(uid);
    const post = this.store.getPost(postId);
    if (!post) throw new AuthError(404, "Post not found");
    if (!canUserAccessPost(post, user, this.clock())) {
      throw new AuthError(403, "Media asset access denied for unauthorized partition");
    }
    const asset = (post.mediaAssets || []).find((a) => a.id === assetId);
    if (!asset) throw new AuthError(404, "Media asset not found");
    return asset;
  }

  getTrainFeed(uid, { trainId, serviceDate, boardingSeq, destinationSeq, coach, cursor, limit = 20 }) {
    const user = this.store.getUser(uid);
    const targetKey = `TRAIN_${trainId}_${serviceDate}`;
    if (!user || user.activeTrainKey !== targetKey) {
      throw new AuthError(403, "User is not checked into requested train run");
    }
    const bSeq = Number(boardingSeq || user.activeBoardingSeq);
    const dSeq = Number(destinationSeq || user.activeDestinationSeq);
    if (bSeq !== user.activeBoardingSeq || dSeq !== user.activeDestinationSeq) {
      throw new AuthError(403, "Requested segment does not match verified active user check-in");
    }
    const now = this.clock();
    const items = [];
    for (const post of this.store.posts.values()) {
      if (post.audiencePartitionKey !== targetKey) continue;
      if (coach && (post.audienceScope !== "COACH" || post.coach !== String(coach).toUpperCase())) continue;
      if (!coach && post.audienceScope !== "TRAIN_JOURNEY" && post.audienceScope !== "TRAIN_AT_PLATFORM") continue;
      if (!canUserAccessPost(post, user, now)) continue;
      items.push(post);
    }
    items.sort((a, b) => b.createdAtMs - a.createdAtMs);
    const offset = cursor ? Number(cursor) : 0;
    const slice = items.slice(offset, offset + limit);
    return {
      items: slice.map((p) => this._toPgPostDto(p)),
      next_cursor: offset + slice.length < items.length ? String(offset + slice.length) : null,
      has_more: offset + slice.length < items.length
    };
  }

  getStationWideFeed(uid, { stationId, cursor, limit = 20 }) {
    const user = this.store.getUser(uid);
    const targetKey = `SW_${String(stationId || "").toUpperCase()}`;
    const userSw = user?.activeStationWideKey || (user?.activeStationCode ? `SW_${user.activeStationCode}` : "");
    if (!user || userSw !== targetKey) {
      throw new AuthError(403, "User is not checked into requested station");
    }
    const now = this.clock();
    const items = Array.from(this.store.posts.values())
      .filter((p) => p.audienceScope === "STATION_WIDE" && p.audiencePartitionKey === targetKey && canUserAccessPost(p, user, now))
      .sort((a, b) => b.createdAtMs - a.createdAtMs);
    const offset = cursor ? Number(cursor) : 0;
    const slice = items.slice(offset, offset + limit);
    return {
      items: slice.map((p) => this._toPgPostDto(p)),
      next_cursor: offset + slice.length < items.length ? String(offset + slice.length) : null,
      has_more: offset + slice.length < items.length
    };
  }

  getPlatformFeed(uid, { stationId, platform, cursor, limit = 20 }) {
    const user = this.store.getUser(uid);
    const pfKey = `PF_${String(stationId || "").toUpperCase()}_${String(platform || "").toUpperCase()}`;
    const now = this.clock();
    if (!user || user.activePlatformKey !== pfKey || Number(user.activePlatformExpiresAtMs || 0) <= now) {
      throw new AuthError(403, "Active platform check-in required for platform feed");
    }
    const items = Array.from(this.store.posts.values())
      .filter((p) => p.audienceScope === "STATION_PLATFORM" && p.audiencePartitionKey === pfKey && canUserAccessPost(p, user, now))
      .sort((a, b) => b.createdAtMs - a.createdAtMs);
    const offset = cursor ? Number(cursor) : 0;
    const slice = items.slice(offset, offset + limit);
    return {
      items: slice.map((p) => this._toPgPostDto(p)),
      next_cursor: offset + slice.length < items.length ? String(offset + slice.length) : null,
      has_more: offset + slice.length < items.length
    };
  }

  searchAccessiblePosts(uid, { q = "", category = "" }) {
    const user = this.store.getUser(uid);
    const now = this.clock();
    const query = String(q).trim().toLowerCase();
    const cat = String(category).trim();
    const items = Array.from(this.store.posts.values())
      .filter((p) => canUserAccessPost(p, user, now))
      .filter((p) => !cat || p.category === cat)
      .filter(
        (p) =>
          !query ||
          p.transcript.toLowerCase().includes(query) ||
          p.textContent.toLowerCase().includes(query) ||
          p.category.toLowerCase().includes(query)
      )
      .sort((a, b) => b.createdAtMs - a.createdAtMs)
      .slice(0, 50);
    return {
      items: items.map((p) => this._toPgPostDto(p)),
      next_cursor: null,
      has_more: false
    };
  }

  _toPgPostDto(p) {
    return {
      id: p.id,
      author_id: p.authorId,
      audience_scope: p.audienceScope,
      train_id: p.trainId || null,
      service_date: p.serviceDate || null,
      boarding_sequence: p.boardingSeq || null,
      destination_sequence: p.destinationSeq || null,
      station_id: p.stationCode || null,
      platform: p.platformNumber || null,
      category: p.category,
      transcript: p.transcript || null,
      text_content: p.textContent || null,
      language: p.language || "en",
      event_at: new Date(p.createdAtMs).toISOString(),
      created_at: new Date(p.createdAtMs).toISOString(),
      expires_at: new Date(p.expiresAtMs).toISOString(),
      moderation_status: "APPROVED",
      media_assets: p.mediaAssets || []
    };
  }
}

module.exports = {
  TokenBucketRateLimiter,
  FirebaseTokenVerifier,
  AuthError,
  canUserAccessPost,
  InMemoryCommunityStore,
  CommunityGatekeeper
};
